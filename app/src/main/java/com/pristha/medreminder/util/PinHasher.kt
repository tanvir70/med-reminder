package com.pristha.medreminder.util

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/** Salted SHA-256 for the caregiver PIN and recovery word (plan §6.3). */
object PinHasher {

    fun newSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun hash(value: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(Base64.decode(salt, Base64.NO_WRAP))
        md.update(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(md.digest(), Base64.NO_WRAP)
    }
}
