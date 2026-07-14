package com.pristha.medreminder.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.pristha.medreminder.data.dao.DoseEventDao
import com.pristha.medreminder.data.dao.MedicineDao
import com.pristha.medreminder.data.entity.DoseEvent
import com.pristha.medreminder.data.entity.DoseStatus
import com.pristha.medreminder.data.entity.Medicine

@Database(entities = [Medicine::class, DoseEvent::class], version = 2, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun medicineDao(): MedicineDao
    abstract fun doseEventDao(): DoseEventDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Single photoUri -> comma-separated photoUris (plan: multi-photo support).
         * SQLite on API 26 can't DROP COLUMN, so the old column is copied into a
         * freshly-shaped table rather than altered in place.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE medicines_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        doseText TEXT NOT NULL,
                        photoUris TEXT NOT NULL DEFAULT '',
                        times TEXT NOT NULL,
                        snoozeMinutes INTEGER NOT NULL,
                        maxSnoozeCount INTEGER NOT NULL,
                        active INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO medicines_new
                        (id, name, doseText, photoUris, times, snoozeMinutes, maxSnoozeCount, active)
                    SELECT id, name, doseText, COALESCE(photoUri, ''), times, snoozeMinutes, maxSnoozeCount, active
                    FROM medicines
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE medicines")
                db.execSQL("ALTER TABLE medicines_new RENAME TO medicines")
            }
        }

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "medreminder.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
    }
}

class Converters {
    @TypeConverter
    fun fromStatus(value: DoseStatus): String = value.name

    @TypeConverter
    fun toStatus(value: String): DoseStatus = DoseStatus.valueOf(value)
}
