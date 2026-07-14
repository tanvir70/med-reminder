package com.pristha.medreminder.reminder

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.pristha.medreminder.MedReminderApp
import com.pristha.medreminder.R
import com.pristha.medreminder.data.AppDatabase
import com.pristha.medreminder.data.entity.DoseEvent
import com.pristha.medreminder.data.entity.DoseStatus
import com.pristha.medreminder.data.entity.Medicine
import com.pristha.medreminder.ui.home.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service driving the dose lifecycle (plan §5.3, §7).
 *
 * It drains the DB rather than trusting in-memory state: every pass picks the
 * best next dose to surface — the oldest immediately-eligible PENDING dose,
 * or, failing that, the soonest-eligible SNOOZED one. That makes it
 * self-healing after process death (the unlock receiver / next alarm just
 * restarts it and it picks up where the DB says things stand), and it
 * naturally queues simultaneous medicines one at a time instead of stacking
 * overlays (plan §9).
 */
class ReminderService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var db: AppDatabase
    private lateinit var tts: TtsSpeaker
    private lateinit var sound: AlarmSoundPlayer
    private var windowManager: WindowManager? = null
    private var overlay: ReminderOverlayView? = null

    private var currentEventId: Long = -1
    private var currentEvent: DoseEvent? = null
    private var currentMedicine: Medicine? = null
    private var isAlerting = false

    /** Fires while the overlay is up and untouched — the repeat counts toward the snooze budget. */
    private val repeatTick = Runnable { checkAndAlert(countRepeat = true) }

    /** Fires when a snooze window elapses — re-shows without consuming budget. */
    private val reshowTick = Runnable { checkAndAlert(countRepeat = false) }

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.get(this)
        tts = TtsSpeaker(this)
        sound = AlarmSoundPlayer(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        // While actively alerting, new arrivals just wait their turn in the DB.
        // If idle or merely waiting out a snooze window, re-evaluate — a fresh
        // PENDING dose should preempt the wait.
        if (currentEventId <= 0 || !isAlerting) {
            showNext()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        cleanupCurrent()
        tts.shutdown()
        scope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ core

    private fun showNext() {
        cleanupCurrent()
        scope.launch {
            val candidate = withContext(Dispatchers.IO) { nextCandidate() }
            if (candidate == null) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@launch
            }
            val (event, medicine, delayMs) = candidate
            currentEventId = event.id
            currentEvent = event
            currentMedicine = medicine
            if (delayMs > 0) {
                // Snoozed dose restored mid-window (e.g. after process death):
                // wait out the remainder instead of alerting immediately.
                handler.postDelayed(reshowTick, delayMs)
            } else {
                alert()
            }
        }
    }

    /**
     * Best next dose: oldest PENDING/SNOOZED whose snooze window has elapsed,
     * else the one whose window elapses soonest (returned with its delay).
     */
    private suspend fun nextCandidate(): Triple<DoseEvent, Medicine, Long>? {
        val pendingAll = db.doseEventDao().pending() // oldest first
        if (pendingAll.isEmpty()) return null
        val now = System.currentTimeMillis()
        var best: Triple<DoseEvent, Medicine, Long>? = null
        for (event in pendingAll) {
            val medicine = db.medicineDao().byId(event.medicineId) ?: continue
            if (!medicine.active) continue
            val respondedAt = event.respondedAt
            val eligibleAt =
                if (event.status == DoseStatus.SNOOZED && respondedAt != null) {
                    respondedAt + medicine.snoozeMinutes * 60_000L
                } else {
                    now
                }
            val delay = (eligibleAt - now).coerceAtLeast(0L)
            val currentBest = best
            if (currentBest == null || delay < currentBest.third) {
                best = Triple(event, medicine, delay)
            }
            if (delay == 0L) break
        }
        return best
    }

    /** Overlay + alarm/voice cycle, and arm the repeat timer (plan §5.3). */
    private fun alert() {
        val medicine = currentMedicine ?: return
        isAlerting = true
        showOverlay(medicine)
        handler.removeCallbacks(repeatTick)
        handler.removeCallbacks(reshowTick)
        handler.postDelayed(repeatTick, medicine.snoozeMinutes * 60_000L)
        handler.removeCallbacks(alarmBurstDone)
        sound.stop()
        tts.stop()
        playAlarmBurst()
    }

    /** 3s of alarm tone, then the name/dose readout, looping until a button is pressed. */
    private fun playAlarmBurst() {
        sound.start()
        handler.postDelayed(alarmBurstDone, ALARM_BURST_MS)
    }

    private val alarmBurstDone = Runnable {
        sound.stop()
        val medicine = currentMedicine
        if (isAlerting && medicine != null) {
            tts.speakReminder(medicine.name, medicine.doseText) {
                if (isAlerting) playAlarmBurst()
            }
        }
    }

    private fun checkAndAlert(countRepeat: Boolean) {
        val medicine = currentMedicine ?: return
        scope.launch {
            val fresh = withContext(Dispatchers.IO) { db.doseEventDao().byId(currentEventId) }
            when {
                fresh == null ||
                    fresh.status == DoseStatus.TAKEN ||
                    fresh.status == DoseStatus.MISSED -> showNext()

                fresh.snoozeCount >= medicine.maxSnoozeCount -> {
                    // Snooze budget exhausted -> auto-mark MISSED, move on. She'll
                    // see it in analytics — no cross-device alert in current scope.
                    withContext(Dispatchers.IO) {
                        db.doseEventDao().update(fresh.copy(status = DoseStatus.MISSED))
                    }
                    showNext()
                }

                else -> {
                    val next = if (countRepeat) {
                        // Un-answered repeat consumes budget so a silent phone
                        // can't ring forever.
                        val bumped = fresh.copy(snoozeCount = fresh.snoozeCount + 1)
                        withContext(Dispatchers.IO) { db.doseEventDao().update(bumped) }
                        bumped
                    } else {
                        fresh
                    }
                    currentEvent = next
                    alert()
                }
            }
        }
    }

    // --------------------------------------------------------------- buttons

    /** "I took it ✅" */
    private fun onTaken() {
        val event = currentEvent ?: return
        scope.launch {
            withContext(Dispatchers.IO) {
                db.doseEventDao().update(
                    event.copy(
                        status = DoseStatus.TAKEN,
                        respondedAt = System.currentTimeMillis()
                    )
                )
            }
            showNext()
        }
    }

    /** "Remind me later ⏰" */
    private fun onSnooze() {
        val event = currentEvent ?: return
        scope.launch {
            withContext(Dispatchers.IO) {
                db.doseEventDao().update(
                    event.copy(
                        status = DoseStatus.SNOOZED,
                        respondedAt = System.currentTimeMillis(),
                        snoozeCount = event.snoozeCount + 1
                    )
                )
            }
            // Re-evaluate: another pending medicine can show right away; if this
            // was the only one, nextCandidate() returns it with the snooze delay.
            showNext()
        }
    }

    // --------------------------------------------------------------- overlay

    private fun showOverlay(medicine: Medicine) {
        removeOverlay()
        if (!Settings.canDrawOverlays(this)) {
            // Permission revoked after setup — degrade to full-screen notification.
            NotificationFallback.postPendingDoseNotification(this)
            return
        }
        val view = ReminderOverlayView(this).apply {
            bind(medicine, onTaken = { onTaken() }, onSnooze = { onSnooze() })
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        try {
            windowManager?.addView(view, params)
            overlay = view
        } catch (t: Throwable) {
            NotificationFallback.postPendingDoseNotification(this)
        }
    }

    private fun removeOverlay() {
        overlay?.let {
            try {
                windowManager?.removeView(it)
            } catch (ignored: Throwable) {
            }
        }
        overlay = null
    }

    private fun cleanupCurrent() {
        handler.removeCallbacks(repeatTick)
        handler.removeCallbacks(reshowTick)
        handler.removeCallbacks(alarmBurstDone)
        removeOverlay()
        sound.stop()
        tts.stop()
        isAlerting = false
        currentEventId = -1
        currentEvent = null
        currentMedicine = null
    }

    // ------------------------------------------------------------ foreground

    private fun startAsForeground() {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, MedReminderApp.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_pill)
            .setContentTitle(getString(R.string.notif_service_title))
            .setContentText(getString(R.string.notif_service_text))
            .setOngoing(true)
            .setContentIntent(contentIntent)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 1
        private const val ALARM_BURST_MS = 3000L
        const val EXTRA_DOSE_EVENT_ID = "dose_event_id"

        fun start(context: Context, doseEventId: Long) {
            val intent = Intent(context, ReminderService::class.java)
                .putExtra(EXTRA_DOSE_EVENT_ID, doseEventId)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
