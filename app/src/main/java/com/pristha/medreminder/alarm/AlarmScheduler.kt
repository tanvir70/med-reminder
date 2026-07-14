package com.pristha.medreminder.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pristha.medreminder.data.AppDatabase
import com.pristha.medreminder.data.entity.Medicine
import com.pristha.medreminder.util.TimeUtils

/**
 * Arms one exact alarm per (medicine, time-of-day). setExactAndAllowWhileIdle
 * is one-shot, so AlarmReceiver re-arms each alarm for +24h after firing
 * (plan §5.1). WorkManager is deliberately not used — dose timing must be
 * precise and must survive the app being killed.
 */
class AlarmScheduler(private val context: Context) {

    private val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleAll(medicine: Medicine) {
        medicine.timeList().forEachIndexed { index, time ->
            scheduleNext(medicine.id, index, time)
        }
    }

    fun cancelAll(medicine: Medicine) {
        medicine.timeList().forEachIndexed { index, time ->
            alarmManager.cancel(pendingIntent(medicine.id, index, time, 0L))
        }
    }

    fun scheduleNext(medicineId: Int, timeIndex: Int, time: String) {
        val triggerAt = TimeUtils.nextOccurrence(time).timeInMillis
        val pi = pendingIntent(medicineId, timeIndex, time, triggerAt)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !alarmManager.canScheduleExactAlarms()
        ) {
            // Exact-alarm permission revoked — degrade to a windowed alarm
            // rather than silently scheduling nothing.
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, 10 * 60_000L, pi)
        } else {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    private fun pendingIntent(
        medicineId: Int,
        timeIndex: Int,
        time: String,
        triggerAt: Long
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_MEDICINE_ID, medicineId)
            putExtra(EXTRA_TIME_INDEX, timeIndex)
            putExtra(EXTRA_TIME, time)
            putExtra(EXTRA_SCHEDULED_AT, triggerAt)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(medicineId, timeIndex),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Stable per-(medicine, time slot) request code. Supports up to 100 times/medicine. */
    private fun requestCode(medicineId: Int, timeIndex: Int) = medicineId * 100 + timeIndex

    companion object {
        const val EXTRA_MEDICINE_ID = "medicine_id"
        const val EXTRA_TIME_INDEX = "time_index"
        const val EXTRA_TIME = "time"
        const val EXTRA_SCHEDULED_AT = "scheduled_at"

        /** Re-arm everything — used by BootReceiver (plan §5.6). */
        suspend fun rescheduleAll(context: Context) {
            val scheduler = AlarmScheduler(context)
            AppDatabase.get(context).medicineDao().activeOnce()
                .forEach { scheduler.scheduleAll(it) }
        }
    }
}
