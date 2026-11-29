package com.bondhunet.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        Chat::class,
        Message::class,
        Group::class,
        Member::class,
        AlertHistory::class,
        SosEvent::class,
        LocationPoint::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao
    abstract fun groupDao(): GroupDao
    abstract fun memberDao(): MemberDao
    abstract fun alertDao(): AlertDao
    abstract fun sosDao(): SosDao
    abstract fun locationDao(): LocationDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bondhunet.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}
