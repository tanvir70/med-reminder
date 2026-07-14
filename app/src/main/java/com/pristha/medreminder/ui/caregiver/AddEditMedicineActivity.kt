package com.pristha.medreminder.ui.caregiver

import android.app.TimePickerDialog
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.pristha.medreminder.R
import com.pristha.medreminder.alarm.AlarmScheduler
import com.pristha.medreminder.data.AppDatabase
import com.pristha.medreminder.data.entity.Medicine
import com.pristha.medreminder.databinding.ActivityAddEditMedicineBinding
import com.pristha.medreminder.databinding.ItemPhotoThumbBinding
import com.pristha.medreminder.databinding.ItemTimeRowBinding
import com.pristha.medreminder.util.PhotoStore
import com.pristha.medreminder.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

/**
 * Caregiver: add/edit a medicine (plan §6.5). Saving (re)arms the exact
 * alarms; the picked photo is copied into internal storage so it can't
 * disappear from under us.
 */
class AddEditMedicineActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddEditMedicineBinding
    private val times = mutableListOf<String>()
    private var existing: Medicine? = null

    /** Mix of already-saved internal file:// URIs and freshly picked content:// ones. */
    private val photos = mutableListOf<Uri>()

    private val photoPicker =
        registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
            if (uris.isNotEmpty()) {
                photos.addAll(uris)
                renderPhotos()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddEditMedicineBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.snoozePicker.minValue = 1
        binding.snoozePicker.maxValue = 120
        binding.snoozePicker.value = 10
        binding.maxSnoozePicker.minValue = 1
        binding.maxSnoozePicker.maxValue = 10
        binding.maxSnoozePicker.value = 3

        binding.addPhotoButton.setOnClickListener {
            photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        binding.addTimeButton.setOnClickListener { pickTime() }
        binding.saveButton.setOnClickListener { save() }
        binding.deleteButton.setOnClickListener { confirmDelete() }

        val medicineId = intent.getIntExtra(EXTRA_MEDICINE_ID, -1)
        if (medicineId > 0) {
            binding.headerTitle.setText(R.string.edit_medicine)
            loadExisting(medicineId)
        } else {
            binding.headerTitle.setText(R.string.add_medicine)
        }
    }

    private fun loadExisting(medicineId: Int) {
        lifecycleScope.launch {
            val medicine = withContext(Dispatchers.IO) {
                AppDatabase.get(this@AddEditMedicineActivity).medicineDao().byId(medicineId)
            } ?: return@launch
            existing = medicine
            binding.nameInput.setText(medicine.name)
            binding.doseInput.setText(medicine.doseText)
            binding.snoozePicker.value = medicine.snoozeMinutes.coerceIn(1, 120)
            binding.maxSnoozePicker.value = medicine.maxSnoozeCount.coerceIn(1, 10)
            times.clear()
            times.addAll(medicine.timeList())
            renderTimes()
            photos.clear()
            photos.addAll(medicine.photoUriList().map { Uri.parse(it) })
            renderPhotos()
            binding.deleteButton.visibility = View.VISIBLE
        }
    }

    private fun pickTime() {
        val now = Calendar.getInstance()
        TimePickerDialog(
            this,
            { _, hour, minute ->
                val time = String.format(Locale.US, "%02d:%02d", hour, minute)
                if (!times.contains(time)) {
                    times.add(time)
                    times.sort()
                    renderTimes()
                }
            },
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
            false
        ).show()
    }

    private fun renderTimes() {
        binding.timesContainer.removeAllViews()
        for (time in times) {
            val row = ItemTimeRowBinding.inflate(
                LayoutInflater.from(this), binding.timesContainer, false
            )
            row.timeText.text = TimeUtils.formatClock(time)
            row.removeTimeButton.setOnClickListener {
                times.remove(time)
                renderTimes()
            }
            binding.timesContainer.addView(row.root)
        }
    }

    private fun renderPhotos() {
        binding.photosContainer.removeAllViews()
        for (uri in photos.toList()) {
            val thumb = ItemPhotoThumbBinding.inflate(
                LayoutInflater.from(this), binding.photosContainer, false
            )
            thumb.thumbImage.setImageURI(uri)
            thumb.removePhotoButton.setOnClickListener {
                photos.remove(uri)
                renderPhotos()
            }
            binding.photosContainer.addView(thumb.root)
        }
    }

    private fun save() {
        val name = binding.nameInput.text.toString().trim()
        val doseText = binding.doseInput.text.toString().trim()
        val snoozeMinutes = binding.snoozePicker.value
        val maxSnoozeCount = binding.maxSnoozePicker.value
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.name_required, Toast.LENGTH_SHORT).show()
            return
        }
        if (times.isEmpty()) {
            Toast.makeText(this, R.string.time_required, Toast.LENGTH_SHORT).show()
            return
        }
        binding.saveButton.isEnabled = false

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val db = AppDatabase.get(this@AddEditMedicineActivity)
                val scheduler = AlarmScheduler(this@AddEditMedicineActivity)
                val photoUris = photos.mapNotNull { uri ->
                    if (uri.scheme == "file") {
                        uri.toString()
                    } else {
                        PhotoStore.copyToInternal(this@AddEditMedicineActivity, uri)
                    }
                }

                val medicine = Medicine(
                    id = existing?.id ?: 0,
                    name = name,
                    doseText = doseText,
                    photoUris = photoUris.joinToString(","),
                    times = times.sorted().joinToString(","),
                    snoozeMinutes = snoozeMinutes,
                    maxSnoozeCount = maxSnoozeCount,
                    active = true
                )

                // Clear stale time slots before re-arming (plan §6.5).
                existing?.let { scheduler.cancelAll(it) }

                val saved = if (medicine.id == 0) {
                    medicine.copy(id = db.medicineDao().insert(medicine).toInt())
                } else {
                    db.medicineDao().update(medicine)
                    medicine
                }
                scheduler.scheduleAll(saved)
            }
            finish()
        }
    }

    private fun confirmDelete() {
        val medicine = existing ?: return
        AlertDialog.Builder(this)
            .setTitle(R.string.confirm_delete_title)
            .setMessage(getString(R.string.confirm_delete_msg, medicine.name))
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        AlarmScheduler(this@AddEditMedicineActivity).cancelAll(medicine)
                        AppDatabase.get(this@AddEditMedicineActivity)
                            .medicineDao().softDelete(medicine.id)
                    }
                    finish()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        const val EXTRA_MEDICINE_ID = "medicine_id"
    }
}
