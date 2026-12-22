package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ExclusionEntity::class,
        CleanHistoryEntity::class,
        CustomFilterEntity::class,
        PhotoSwipeSessionEntity::class,
        PhotoSwipeDecisionEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class SweepMaidDatabase : RoomDatabase() {
    abstract fun exclusionDao(): ExclusionDao
    abstract fun cleanHistoryDao(): CleanHistoryDao
    abstract fun customFilterDao(): CustomFilterDao
    abstract fun photoSwipeDao(): PhotoSwipeDao

    companion object {
        @Volatile
        private var instance: SweepMaidDatabase? = null

        fun getInstance(context: Context): SweepMaidDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SweepMaidDatabase::class.java,
                    "sweepmaid.db",
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

