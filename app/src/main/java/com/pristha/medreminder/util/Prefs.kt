package com.pristha.medreminder.util

import android.content.Context

class Prefs(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences("medreminder_prefs", Context.MODE_PRIVATE)

    var setupComplete: Boolean
        get() = sp.getBoolean(KEY_SETUP_COMPLETE, false)
        set(value) = sp.edit().putBoolean(KEY_SETUP_COMPLETE, value).apply()

    /** "bn" (default — primary user is in Bangladesh) or "en". Plan §2. */
    var ttsLanguage: String
        get() = sp.getString(KEY_TTS_LANGUAGE, "bn") ?: "bn"
        set(value) = sp.edit().putString(KEY_TTS_LANGUAGE, value).apply()

    fun setPin(pin: String) {
        val salt = PinHasher.newSalt()
        sp.edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, PinHasher.hash(pin, salt))
            .apply()
    }

    fun checkPin(pin: String): Boolean {
        val salt = sp.getString(KEY_PIN_SALT, null) ?: return false
        val hash = sp.getString(KEY_PIN_HASH, null) ?: return false
        return PinHasher.hash(pin, salt) == hash
    }

    fun setRecoveryAnswer(answer: String) {
        val salt = PinHasher.newSalt()
        sp.edit()
            .putString(KEY_RECOVERY_SALT, salt)
            .putString(KEY_RECOVERY_HASH, PinHasher.hash(normalize(answer), salt))
            .apply()
    }

    fun checkRecoveryAnswer(answer: String): Boolean {
        val salt = sp.getString(KEY_RECOVERY_SALT, null) ?: return false
        val hash = sp.getString(KEY_RECOVERY_HASH, null) ?: return false
        return PinHasher.hash(normalize(answer), salt) == hash
    }

    private fun normalize(value: String) = value.trim().lowercase()

    private companion object {
        const val KEY_SETUP_COMPLETE = "setup_complete"
        const val KEY_TTS_LANGUAGE = "tts_language"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_RECOVERY_SALT = "recovery_salt"
        const val KEY_RECOVERY_HASH = "recovery_hash"
    }
}
