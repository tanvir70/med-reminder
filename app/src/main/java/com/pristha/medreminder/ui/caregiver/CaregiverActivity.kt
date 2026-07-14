package com.pristha.medreminder.ui.caregiver

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.pristha.medreminder.databinding.ActivityCaregiverBinding

/** Caregiver hub: medicines, analytics, settings (plan §6.3). */
class CaregiverActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityCaregiverBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.medicinesButton.setOnClickListener {
            startActivity(Intent(this, MedicineListActivity::class.java))
        }
        binding.analyticsButton.setOnClickListener {
            startActivity(Intent(this, AnalyticsActivity::class.java))
        }
        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }
}
