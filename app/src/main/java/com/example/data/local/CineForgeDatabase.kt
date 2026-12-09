package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [VideoProjectEntity::class], version = 1, exportSchema = false)
abstract class CineForgeDatabase : RoomDatabase() {
    abstract fun videoProjectDao(): VideoProjectDao

    companion object {
        @Volatile
        private var INSTANCE: CineForgeDatabase? = null

        fun getInstance(context: Context): CineForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CineForgeDatabase::class.java,
                    "cineforge_vault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
