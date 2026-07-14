package com.pristha.medreminder.ui.caregiver

import android.app.Activity
import android.text.InputType
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.pristha.medreminder.R
import com.pristha.medreminder.databinding.DialogPinBinding
import com.pristha.medreminder.util.Prefs

/**
 * 4-digit PIN gate in front of Caregiver Mode (plan §6.3), plus the offline
 * PIN-recovery path via the fixed recovery word set during first-run setup
 * (plan §9 — no email/SMS reset is possible on an offline device).
 */
object PinGateDialog {

    fun show(activity: Activity, onSuccess: () -> Unit) {
        val prefs = Prefs(activity)
        val binding = DialogPinBinding.inflate(activity.layoutInflater)
        binding.promptLabel.setText(R.string.enter_pin)

        val dialog = AlertDialog.Builder(activity)
            .setView(binding.root)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.forgot_pin, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (prefs.checkPin(binding.pinInput.text.toString())) {
                    dialog.dismiss()
                    onSuccess()
                } else {
                    binding.errorText.setText(R.string.pin_error)
                    binding.errorText.visibility = View.VISIBLE
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                dialog.dismiss()
                showRecovery(activity, onSuccess)
            }
        }
        dialog.show()
    }

    /** Verify current PIN, then set a new one (used from Caregiver Settings). */
    fun changePin(activity: Activity) {
        val prefs = Prefs(activity)
        prompt(activity, R.string.current_pin_prompt, numeric = true) { current, showError ->
            if (!prefs.checkPin(current)) {
                showError(R.string.pin_error)
                false
            } else {
                promptNewPin(activity) {}
                true
            }
        }
    }

    private fun showRecovery(activity: Activity, onSuccess: () -> Unit) {
        val prefs = Prefs(activity)
        prompt(activity, R.string.recovery_prompt, numeric = false) { answer, showError ->
            if (!prefs.checkRecoveryAnswer(answer)) {
                showError(R.string.recovery_error)
                false
            } else {
                promptNewPin(activity, onSuccess)
                true
            }
        }
    }

    private fun promptNewPin(activity: Activity, onDone: () -> Unit) {
        val prefs = Prefs(activity)
        prompt(activity, R.string.new_pin_prompt, numeric = true) { pin, showError ->
            if (!pin.matches(Regex("\\d{4}"))) {
                showError(R.string.pin_format_error)
                false
            } else {
                prefs.setPin(pin)
                Toast.makeText(activity, R.string.pin_set, Toast.LENGTH_SHORT).show()
                onDone()
                true
            }
        }
    }

    /** Shared single-field dialog. Callback returns true to dismiss. */
    private fun prompt(
        activity: Activity,
        labelRes: Int,
        numeric: Boolean,
        onSubmit: (String, (Int) -> Unit) -> Boolean
    ) {
        val binding = DialogPinBinding.inflate(activity.layoutInflater)
        binding.promptLabel.setText(labelRes)
        if (!numeric) {
            binding.pinInput.inputType = InputType.TYPE_CLASS_TEXT
        }
        val dialog = AlertDialog.Builder(activity)
            .setView(binding.root)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val dismiss = onSubmit(binding.pinInput.text.toString()) { errorRes ->
                    binding.errorText.setText(errorRes)
                    binding.errorText.visibility = View.VISIBLE
                }
                if (dismiss) dialog.dismiss()
            }
        }
        dialog.show()
    }
}
