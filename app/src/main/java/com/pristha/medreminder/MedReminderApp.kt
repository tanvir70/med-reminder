package com.pristha.medreminder

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.pristha.medreminder.alarm.ScreenUnlockReceiver

class MedReminderApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()

        // ACTION_USER_PRESENT cannot be declared in the manifest (implicit
        // broadcast restrictions since API 26), so we register it at runtime.
        // It lives as long as the process does — the foreground ReminderService
        // keeps the process alive while a dose is pending, which is exactly
        // the window in which this receiver matters (plan §5.5).
        ContextCompat.registerReceiver(
            this,
            ScreenUnlockReceiver(),
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SERVICE,
                getString(R.string.channel_service),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERT,
                getString(R.string.channel_alert),
                NotificationManager.IMPORTANCE_HIGH
            )
        )
    }

    companion object {
        const val CHANNEL_SERVICE = "reminder_service"
        const val CHANNEL_ALERT = "reminder_alert"
    }
}
