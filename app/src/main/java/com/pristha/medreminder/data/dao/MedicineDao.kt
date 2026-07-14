package com.pristha.medreminder.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.pristha.medreminder.data.entity.Medicine
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicineDao {

    @Insert
    suspend fun insert(medicine: Medicine): Long

    @Update
    suspend fun update(medicine: Medicine)

    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun byId(id: Int): Medicine?

    @Query("SELECT * FROM medicines WHERE active = 1 ORDER BY name")
    fun activeFlow(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines WHERE active = 1 ORDER BY name")
    suspend fun activeOnce(): List<Medicine>

    @Query("UPDATE medicines SET active = 0 WHERE id = :id")
    suspend fun softDelete(id: Int)
}
