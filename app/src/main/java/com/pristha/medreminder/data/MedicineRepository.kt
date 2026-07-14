package com.pristha.medreminder.data

import android.content.Context
import com.pristha.medreminder.data.dao.DoseEventDao
import com.pristha.medreminder.data.dao.MedicineDao

/** Thin facade so callers don't reach into the database class directly. */
class MedicineRepository(context: Context) {
    private val db = AppDatabase.get(context)
    val medicines: MedicineDao = db.medicineDao()
    val doses: DoseEventDao = db.doseEventDao()
}
