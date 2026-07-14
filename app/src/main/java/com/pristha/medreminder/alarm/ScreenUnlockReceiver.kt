package com.pristha.medreminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pristha.medreminder.data.AppDatabase
import com.pristha.medreminder.reminder.NotificationFallback
import com.pristha.medreminder.reminder.ReminderService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The critical safety net (plan §5.5 / §9): TYPE_APPLICATION_OVERLAY cannot
 * draw above the keyguard, and the OS may kill the service while the phone
 * is locked. On every unlock, if any dose is still PENDING/SNOOZED, restart
 * the reminder service so the overlay blocks the screen again.
 *
 * Registered at runtime in MedReminderApp (USER_PRESENT is not deliverable
 * to manifest receivers since API 26).
 */
class ScreenUnlockReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_USER_PRESENT) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val pending = AppDatabase.get(context).doseEventDao().pending()
                if (pending.isNotEmpty()) {
                    try {
                        ReminderService.start(context, pending.first().id)
                    } catch (t: Throwable) {
                        // FGS start from the background can still be denied on
                        // some OS versions/OEMs — fall back to a full-screen,
                        // max-priority notification that reopens the app.
                        NotificationFallback.postPendingDoseNotification(context)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
