package com.pristha.medreminder.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dose_events",
    foreignKeys = [
        ForeignKey(
            entity = Medicine::class,
            parentColumns = ["id"],
            childColumns = ["medicineId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("medicineId"), Index("scheduledAt"), Index("status")]
)
data class DoseEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Int,
    /** Exact planned dose datetime (epoch millis). */
    val scheduledAt: Long,
    /** When she tapped a button, null until then. */
    val respondedAt: Long? = null,
    val status: DoseStatus = DoseStatus.PENDING,
    /** Incremented on each "remind me later" tap AND each un-answered repeat,
     *  so a dose can't ring forever on a silent phone. */
    val snoozeCount: Int = 0
)
