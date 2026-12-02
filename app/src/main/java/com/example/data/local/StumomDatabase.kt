package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        OfflineLessonEntity::class,
        OfflineReportEntity::class,
        PendingStudyLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class StumomDatabase : RoomDatabase() {
    abstract fun stumomDao(): StumomDao

    companion object {
        @Volatile
        private var INSTANCE: StumomDatabase? = null

        fun getInstance(context: Context): StumomDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StumomDatabase::class.java,
                    "stumom_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
