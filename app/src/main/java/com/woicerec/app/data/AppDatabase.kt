package com.woicerec.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Versión 2: `recordings.speakerCount` (cuántas personas hablan, null = automático)
 * y `segments.embedding` (vector de voz por frase, para reagrupar sin recalcular).
 */
@Database(
    entities = [Recording::class, Segment::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "woicerec.db").build()
    }
}
