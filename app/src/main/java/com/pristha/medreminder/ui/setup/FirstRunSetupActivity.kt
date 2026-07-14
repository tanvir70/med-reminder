package com.pristha.medreminder.ui.setup

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.pristha.medreminder.R
import com.pristha.medreminder.databinding.ActivityFirstRunBinding
import com.pristha.medreminder.ui.home.MainActivity
import com.pristha.medreminder.util.Prefs

/**
 * One-time caregiver setup (plan §3, §6.3): set the PIN + recovery word and
 * grant every permission up front, so nothing is ever requested mid-use in
 * front of the mother.
 */
class FirstRunSetupActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFirstRunBinding

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshStatuses()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFirstRunBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.overlayButton.setOnClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }

        binding.notifButton.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        binding.alarmButton.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:$packageName")
                        )
                    )
                } catch (t: Throwable) {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                }
            }
        }

        binding.batteryButton.setOnClickListener {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (t: Throwable) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }

        binding.finishButton.setOnClickListener { finishSetup() }
    }

    override fun onResume() {
        super.onResume()
        refreshStatuses()
    }

    private fun refreshStatuses() {
        setStatus(binding.overlayStatus, Settings.canDrawOverlays(this))
        setStatus(binding.notifStatus, notificationsGranted())
        setStatus(binding.alarmStatus, exactAlarmsGranted())
        setStatus(binding.batteryStatus, batteryExempt())
    }

    private fun notificationsGranted(): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

    private fun exactAlarmsGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    private fun batteryExempt(): Boolean {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(packageName)
    }

    private fun setStatus(view: TextView, granted: Boolean) {
        view.setText(if (granted) R.string.granted else R.string.not_granted)
        view.setTextColor(
            ContextCompat.getColor(
                this,
                if (granted) R.color.green_taken else R.color.red_missed
            )
        )
    }

    private fun finishSetup() {
        val pin = binding.pinInput.text.toString()
        val recovery = binding.recoveryInput.text.toString()
        if (!pin.matches(Regex("\\d{4}"))) {
            Toast.makeText(this, R.string.pin_format_error, Toast.LENGTH_LONG).show()
            return
        }
        if (recovery.isBlank()) {
            Toast.makeText(this, R.string.recovery_required, Toast.LENGTH_LONG).show()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            // The overlay IS the product — hard requirement.
            Toast.makeText(this, R.string.setup_incomplete, Toast.LENGTH_LONG).show()
            return
        }
        val prefs = Prefs(this)
        prefs.setPin(pin)
        prefs.setRecoveryAnswer(recovery)
        prefs.setupComplete = true
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
