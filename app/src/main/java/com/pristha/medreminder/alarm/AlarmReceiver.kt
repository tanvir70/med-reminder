package com.pristha.medreminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pristha.medreminder.data.AppDatabase
import com.pristha.medreminder.data.entity.DoseEvent
import com.pristha.medreminder.reminder.ReminderService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Fires at each exact dose time (plan §5.2):
 *  1. inserts a PENDING DoseEvent,
 *  2. re-arms the same alarm for tomorrow (exact alarms are one-shot),
 *  3. starts the foreground ReminderService.
 * Starting a FGS from an exact-alarm callback is an allowed
 * background-start exemption on Android 12+.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val medicineId = intent.getIntExtra(AlarmScheduler.EXTRA_MEDICINE_ID, -1)
        val timeIndex = intent.getIntExtra(AlarmScheduler.EXTRA_TIME_INDEX, 0)
        val time = intent.getStringExtra(AlarmScheduler.EXTRA_TIME)
        if (medicineId == -1 || time == null) return
        val scheduledAt = intent.getLongExtra(
            AlarmScheduler.EXTRA_SCHEDULED_AT, System.currentTimeMillis()
        )

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.get(context)
                val medicine = db.medicineDao().byId(medicineId)
                if (medicine == null || !medicine.active) return@launch

                val doseEventId = db.doseEventDao().insert(
                    DoseEvent(
                        medicineId = medicineId,
                        scheduledAt = if (scheduledAt > 0) scheduledAt else System.currentTimeMillis()
                    )
                )
                AlarmScheduler(context).scheduleNext(medicineId, timeIndex, time)
                ReminderService.start(context, doseEventId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
