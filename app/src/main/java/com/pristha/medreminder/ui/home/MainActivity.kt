package com.pristha.medreminder.ui.home

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.pristha.medreminder.data.AppDatabase
import com.pristha.medreminder.databinding.ActivityMainBinding
import com.pristha.medreminder.reminder.ReminderService
import com.pristha.medreminder.reminder.TtsSpeaker
import com.pristha.medreminder.ui.caregiver.CaregiverActivity
import com.pristha.medreminder.ui.caregiver.PinGateDialog
import com.pristha.medreminder.ui.setup.FirstRunSetupActivity
import com.pristha.medreminder.util.Prefs
import com.pristha.medreminder.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * The mother's read-only home screen (plan §6.1): today's medicines with
 * status icons. No visible settings — Caregiver Mode is behind a hidden
 * 3-second press on the app title (plan §6.3).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: TodayAdapter
    private var tts: TtsSpeaker? = null
    private val holdHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Prefs(this).setupComplete) {
            // All permissions are requested once, in Caregiver Setup —
            // never mid-use in front of the mother (plan §3).
            startActivity(Intent(this, FirstRunSetupActivity::class.java))
            finish()
            return
        }
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = TodayAdapter { item ->
            tts?.speakReminder(item.medicine.name, item.medicine.doseText)
        }
        binding.todayList.layoutManager = LinearLayoutManager(this)
        binding.todayList.adapter = adapter

        setupHiddenCaregiverEntry()
    }

    override fun onResume() {
        super.onResume()
        if (!::binding.isInitialized) return
        if (tts == null) tts = TtsSpeaker(this)
        binding.dateText.text = TimeUtils.formatDate(System.currentTimeMillis())

        lifecycleScope.launch {
            loadToday()
            // Safety net (plan §9): if anything is still unanswered, re-surface
            // the reminder. Starting a FGS from the foreground is always allowed,
            // so this also rescues the notification-fallback path.
            val pending = withContext(Dispatchers.IO) {
                AppDatabase.get(this@MainActivity).doseEventDao().pending()
            }
            if (pending.isNotEmpty()) {
                ReminderService.start(this@MainActivity, pending.first().id)
            }
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        tts = null
        holdHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private suspend fun loadToday() {
        val db = AppDatabase.get(this)
        val medicines = withContext(Dispatchers.IO) { db.medicineDao().activeOnce() }
        val events = withContext(Dispatchers.IO) {
            db.doseEventDao().between(TimeUtils.startOfDay(), TimeUtils.endOfDay())
        }
        val items = buildList {
            for (medicine in medicines) {
                for (time in medicine.timeList()) {
                    val target = TimeUtils.todayAt(time)
                    // Match the recorded event closest to this slot (±30 min).
                    val event = events
                        .filter { it.medicineId == medicine.id }
                        .minByOrNull { abs(it.scheduledAt - target) }
                        ?.takeIf { abs(it.scheduledAt - target) < 30 * 60_000L }
                    add(TodayDoseItem(medicine, time, event))
                }
            }
        }.sortedBy { it.time }
        adapter.submit(items)
        binding.emptyText.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    /** Long-press the title for 3 seconds -> PIN -> Caregiver Mode (plan §6.3). */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupHiddenCaregiverEntry() {
        val openCaregiver = Runnable {
            PinGateDialog.show(this) {
                startActivity(Intent(this, CaregiverActivity::class.java))
            }
        }
        binding.appTitle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    holdHandler.postDelayed(openCaregiver, 3_000L)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    holdHandler.removeCallbacks(openCaregiver)
            }
            true
        }
    }
}
