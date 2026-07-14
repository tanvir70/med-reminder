package com.pristha.medreminder.ui.caregiver

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import com.pristha.medreminder.databinding.ActivitySettingsBinding
import com.pristha.medreminder.util.Prefs

/** Caregiver settings: TTS language, PIN change, battery exemption (plan §6.7). */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val prefs = Prefs(this)

        if (prefs.ttsLanguage == "bn") {
            binding.radioBengali.isChecked = true
        } else {
            binding.radioEnglish.isChecked = true
        }
        binding.languageGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.ttsLanguage =
                if (checkedId == binding.radioBengali.id) "bn" else "en"
        }

        binding.changePinButton.setOnClickListener { PinGateDialog.changePin(this) }

        binding.batteryButton.setOnClickListener {
            // Battery optimization exemption is requested via a Settings
            // intent, not a manifest-only permission (plan §3).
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
    }
}
