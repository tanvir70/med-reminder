package com.pristha.medreminder.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "medicines")
data class Medicine(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val doseText: String,
    /** Comma-separated file:// URIs inside app-internal storage (copied there on add). */
    val photoUris: String = "",
    /** Comma-separated 24h times, e.g. "08:00,14:00,21:00". */
    val times: String,
    val snoozeMinutes: Int = 10,
    val maxSnoozeCount: Int = 3,
    /** Soft-delete flag. */
    val active: Boolean = true
) {
    fun timeList(): List<String> =
        times.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun photoUriList(): List<String> =
        photoUris.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}
