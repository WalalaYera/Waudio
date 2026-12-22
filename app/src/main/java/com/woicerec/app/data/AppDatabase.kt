package com.woicerec.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Versión 2: `recordings.speakerCount` (cuántas personas hablan, null = automático)
 * y `segments.embedding` (vector de voz por frase, para reagrupar sin recalcular).
 * Versión 3: tabla `marks` y `segments.edited`.
 */
@Database(
    entities = [Recording::class, Segment::class, Mark::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "woicerec.db").build()
    }
}
