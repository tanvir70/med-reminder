package com.pristha.medreminder.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.pristha.medreminder.data.entity.DoseEvent

@Dao
interface DoseEventDao {

    @Insert
    suspend fun insert(event: DoseEvent): Long

    @Update
    suspend fun update(event: DoseEvent)

    @Query("SELECT * FROM dose_events WHERE id = :id")
    suspend fun byId(id: Long): DoseEvent?

    /** Anything still awaiting a response — used by the unlock safety net (plan §5.5). */
    @Query("SELECT * FROM dose_events WHERE status IN ('PENDING','SNOOZED') ORDER BY scheduledAt ASC")
    suspend fun pending(): List<DoseEvent>

    @Query("SELECT * FROM dose_events WHERE scheduledAt BETWEEN :from AND :to ORDER BY scheduledAt DESC")
    suspend fun between(from: Long, to: Long): List<DoseEvent>

    @Query(
        "SELECT * FROM dose_events WHERE medicineId = :medicineId " +
            "AND scheduledAt BETWEEN :from AND :to ORDER BY scheduledAt DESC"
    )
    suspend fun forMedicineBetween(medicineId: Int, from: Long, to: Long): List<DoseEvent>
}
