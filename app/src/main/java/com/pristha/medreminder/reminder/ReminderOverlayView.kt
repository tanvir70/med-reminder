package com.pristha.medreminder.reminder

import android.content.Context
import android.net.Uri
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.widget.FrameLayout
import com.pristha.medreminder.R
import com.pristha.medreminder.data.entity.Medicine
import com.pristha.medreminder.databinding.ViewReminderOverlayBinding

/**
 * The mother's reminder screen (plan §5.4). Added straight through
 * WindowManager — not an Activity — so it draws over whatever app is open.
 * Full screen, and the back key is swallowed: the only exits are the two
 * big buttons.
 */
class ReminderOverlayView(context: Context) : FrameLayout(context) {

    // The service context has no UI theme; wrap it so Material widgets inflate.
    private val binding = ViewReminderOverlayBinding.inflate(
        LayoutInflater.from(ContextThemeWrapper(context, R.style.Theme_MedReminder)),
        this,
        true
    )

    fun bind(medicine: Medicine, onTaken: () -> Unit, onSnooze: () -> Unit) {
        binding.medicineName.text = medicine.name
        binding.doseText.text = medicine.doseText

        val photo = medicine.photoUriList().firstOrNull()
        if (photo != null) {
            binding.medicinePhoto.setImageURI(Uri.parse(photo))
        }
        if (photo == null || binding.medicinePhoto.drawable == null) {
            // No photo set (or the file failed to decode) -> default pill icon (plan §9)
            binding.medicinePhoto.setImageResource(R.drawable.ic_pill)
        }

        binding.takenButton.setOnClickListener { onTaken() }
        binding.snoozeButton.setOnClickListener { onSnooze() }

        isFocusableInTouchMode = true
        requestFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Intentionally non-dismissible: swallow BACK entirely.
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return true
        return super.dispatchKeyEvent(event)
    }
}
