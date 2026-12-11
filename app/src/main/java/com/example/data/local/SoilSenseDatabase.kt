package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        SoilPlotEntity::class,
        Esp32DeviceEntity::class,
        SensorReadingEntity::class,
        FarmActivityLogEntity::class,
        FarmShareMemberEntity::class,
        PendingSyncOpEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SoilSenseDatabase : RoomDatabase() {
    abstract fun dao(): SoilSenseDao

    companion object {
        @Volatile
        private var INSTANCE: SoilSenseDatabase? = null

        fun getInstance(context: Context): SoilSenseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SoilSenseDatabase::class.java,
                    "soilsense_room.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
