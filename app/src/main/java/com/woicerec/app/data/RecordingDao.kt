package com.woicerec.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Recording>>

    @Transaction
    @Query("SELECT * FROM recordings WHERE id = :id")
    fun observeWithSegments(id: Long): Flow<RecordingWithSegments?>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun get(id: Long): Recording?

    @Insert
    suspend fun insert(recording: Recording): Long

    @Update
    suspend fun update(recording: Recording)

    @Query("UPDATE recordings SET status = 'PENDING', progress = 0 WHERE status = 'PROCESSING'")
    suspend fun resetInterrupted()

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
}
