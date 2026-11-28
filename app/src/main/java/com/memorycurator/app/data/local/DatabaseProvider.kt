package com.memorycurator.app.data.local

import android.content.Context
import androidx.room.Room

object DatabaseProvider {

    @Volatile
    private var database: AppDatabase? = null

    fun getDatabase(
        context: Context
    ): AppDatabase {
        return database ?: synchronized(this) {
            database ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "memory_curator_db"
            )
                // DO NOT add fallbackToDestructiveMigration() — it destroys all user AI metadata.
                // Add explicit Migration objects to AppDatabase.ALL_MIGRATIONS instead.
                .addMigrations(*AppDatabase.ALL_MIGRATIONS)
                .build()
                .also { database = it }
        }
    }
}
