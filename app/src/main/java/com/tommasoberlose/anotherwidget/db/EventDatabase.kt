package com.tommasoberlose.anotherwidget.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [EventEntity::class, EventSyncStateEntity::class],
    version = 1,
    exportSchema = true
)
abstract class EventDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao

    companion object {
        private const val DATABASE_NAME = "another_widget_events.db"

        @Volatile
        private var instance: EventDatabase? = null

        fun getInstance(context: Context): EventDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    EventDatabase::class.java,
                    DATABASE_NAME
                )
                    // Synchronous widget/receiver callers still read on main thread until Milestone 2 async migration.
                    .allowMainThreadQueries()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
