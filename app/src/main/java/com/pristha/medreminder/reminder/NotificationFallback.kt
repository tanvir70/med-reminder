package com.pristha.medreminder.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pristha.medreminder.MedReminderApp
import com.pristha.medreminder.R
import com.pristha.medreminder.ui.home.MainActivity

/**
 * Last-resort path when the overlay can't be shown or the foreground service
 * can't be started from the background: a full-screen, max-priority
 * notification that reopens the app (MainActivity's onResume then restarts
 * the ReminderService from the foreground, which is always allowed).
 */
object NotificationFallback {

    private const val NOTIFICATION_ID = 2

    fun postPendingDoseNotification(context: Context) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, MedReminderApp.CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_pill)
            .setContentTitle(context.getString(R.string.notif_alert_title))
            .setContentText(context.getString(R.string.notif_alert_text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
