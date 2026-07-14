package com.pristha.medreminder.util

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Copies a caregiver-picked photo into app-internal storage so it keeps
 * working even if the original is deleted from the gallery (plan §4).
 */
object PhotoStore {

    fun copyToInternal(context: Context, source: Uri): String? = try {
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        val dest = File(dir, "med_${UUID.randomUUID()}.jpg")
        val copied = context.contentResolver.openInputStream(source)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
            true
        } ?: false
        if (copied) Uri.fromFile(dest).toString() else null
    } catch (t: Throwable) {
        null
    }
}
