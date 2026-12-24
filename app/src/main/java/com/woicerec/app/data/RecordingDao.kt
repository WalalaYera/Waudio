package com.woicerec.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Recording>>

    @Query("SELECT * FROM recordings WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<Recording>>

    @Query("SELECT * FROM recordings WHERE deletedAt <= :limit")
    suspend fun trashedUntil(limit: Long): List<Recording>

    @Query("UPDATE recordings SET deletedAt = :at WHERE id = :id")
    suspend fun setDeletedAt(id: Long, at: Long?)

    /** Con frases y marcas, sin la papelera: lo que va a la copia de seguridad. */
    @Transaction
    @Query("SELECT * FROM recordings WHERE deletedAt IS NULL ORDER BY createdAt")
    suspend fun allWithSegments(): List<RecordingWithSegments>

    @Query("SELECT * FROM recordings WHERE createdAt = :createdAt AND durationMs = :durationMs LIMIT 1")
    suspend fun find(createdAt: Long, durationMs: Long): Recording?

    @Transaction
    @Query("SELECT * FROM recordings WHERE id = :id")
    fun observeWithSegments(id: Long): Flow<RecordingWithSegments?>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun get(id: Long): Recording?

    @Insert
    suspend fun insert(recording: Recording): Long

    // Cada cambio toca solo su columna: guardar la fila entera mientras avanza la
    // transcripción podía deshacer un cambio de nombre hecho en ese momento.
    @Query("UPDATE recordings SET title = :title WHERE id = :id")
    suspend fun setTitle(id: Long, title: String)

    @Query("UPDATE recordings SET favorite = NOT favorite WHERE id = :id")
    suspend fun toggleFavorite(id: Long)

    @Query("UPDATE recordings SET status = :status, progress = :progress WHERE id = :id")
    suspend fun setStatus(id: Long, status: AnalysisStatus, progress: Int)

    @Query("UPDATE recordings SET progress = :progress WHERE id = :id")
    suspend fun setProgress(id: Long, progress: Int)

    @Query("UPDATE recordings SET summary = :summary WHERE id = :id")
    suspend fun setSummary(id: Long, summary: String?)

    @Query("UPDATE recordings SET status = 'PENDING', progress = 0 WHERE status = 'PROCESSING'")
    suspend fun resetInterrupted()

    @Query("UPDATE recordings SET positionMs = :positionMs WHERE id = :id")
    suspend fun setPosition(id: Long, positionMs: Long)

    /** Las que se quiso transcribir cuando faltaba el modelo. */
    @Query("SELECT id FROM recordings WHERE status = 'NEEDS_MODEL' AND summary IS NULL AND deletedAt IS NULL ORDER BY createdAt DESC")
    suspend fun waitingForModel(): List<Long>

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertSegments(segments: List<Segment>)

    @Query("SELECT filePath FROM recordings")
    suspend fun filePaths(): List<String>

    @Insert
    suspend fun insertMarks(marks: List<Mark>)

    @Query("UPDATE segments SET text = :text, edited = 1 WHERE id = :id")
    suspend fun updateText(id: Long, text: String)

    @Query("SELECT * FROM segments WHERE recordingId = :recordingId ORDER BY startMs")
    suspend fun segments(recordingId: Long): List<Segment>

    @Query("SELECT recordingId, startMs, text FROM segments WHERE kind = 'SPEECH' ORDER BY recordingId, startMs")
    fun observePhrases(): Flow<List<PhraseRow>>

    @Query("DELETE FROM segments WHERE recordingId = :recordingId")
    suspend fun deleteSegments(recordingId: Long)

    @Transaction
    suspend fun replaceSegments(recordingId: Long, segments: List<Segment>) {
        deleteSegments(recordingId)
        insertSegments(segments)
    }

    /** Agrega una grabación completa, con ids nuevos. */
    @Transaction
    suspend fun insertAll(recording: Recording, segments: List<Segment>, marks: List<Mark>): Long {
        val id = insert(recording)
        insertSegments(segments.map { it.copy(id = 0, recordingId = id) })
        insertMarks(marks.map { it.copy(id = 0, recordingId = id) })
        return id
    }

    /** Todo o nada: así nunca quedan frases nuevas con el estado anterior. */
    @Transaction
    suspend fun finishAnalysis(id: Long, segments: List<Segment>, summary: String?) {
        replaceSegments(id, segments)
        setSummary(id, summary)
        setStatus(id, AnalysisStatus.DONE, 100)
    }
}
