package com.memorycurator.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MediaEntity::class],
    version = 10
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun mediaDao(): MediaDao

    companion object {
        /**
         * Add new migrations here whenever the DB version is bumped.
         * NEVER use fallbackToDestructiveMigration — it silently wipes all user AI metadata.
         *
         * Example:
         *   val MIGRATION_10_11 = object : Migration(10, 11) {
         *       override fun migrate(db: SupportSQLiteDatabase) {
         *           db.execSQL("ALTER TABLE media ADD COLUMN newField TEXT")
         *       }
         *   }
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            // No schema changes up to v10 — placeholder for future migrations.
        )
    }
}
