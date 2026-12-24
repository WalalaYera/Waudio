package com.woicerec.app.data

import java.io.File
import kotlinx.coroutines.flow.Flow

class RecordingRepository(private val dao: RecordingDao) {

    fun observeAll(): Flow<List<Recording>> = dao.observeAll()

    fun observe(id: Long): Flow<RecordingWithSegments?> = dao.observeWithSegments(id)

    suspend fun get(id: Long): Recording? = dao.get(id)

    suspend fun add(recording: Recording): Long = dao.insert(recording)

    suspend fun setStatus(id: Long, status: AnalysisStatus, progress: Int = 0) = dao.setStatus(id, status, progress)

    suspend fun setProgress(id: Long, progress: Int) = dao.setProgress(id, progress)

    /**
     * Análisis que quedaron a medias porque el sistema cerró la app (por ejemplo,
     * por falta de memoria): vuelven a "sin transcribir" para poder reintentarlos.
     */
    suspend fun resetInterrupted() = dao.resetInterrupted()

    suspend fun filePaths(): List<String> = dao.filePaths()

    suspend fun rename(id: Long, title: String) = dao.setTitle(id, title)

    suspend fun setPosition(id: Long, positionMs: Long) = dao.setPosition(id, positionMs)

    suspend fun waitingForModel(): List<Long> = dao.waitingForModel()

    suspend fun toggleFavorite(id: Long) = dao.toggleFavorite(id)

    suspend fun addMarks(id: Long, positionsMs: List<Long>) =
        dao.insertMarks(positionsMs.map { Mark(recordingId = id, positionMs = it) })

    /** Todas las frases, para buscar en ellas. */
    fun observePhrases(): Flow<List<PhraseRow>> = dao.observePhrases()

    /** Corrige el texto de una frase y rehace el resumen, que sale de las primeras. */
    suspend fun editPhrase(recordingId: Long, segmentId: Long, text: String) {
        dao.updateText(segmentId, text)
        dao.setSummary(recordingId, summarize(dao.segments(recordingId)))
    }

    suspend fun saveAnalysis(id: Long, segments: List<Segment>) = dao.finishAnalysis(id, segments, summarize(segments))

    /** Vista previa para la biblioteca: el comienzo de la transcripción. */
    private fun summarize(segments: List<Segment>): String? =
        segments.filter { it.kind == SegmentKind.SPEECH }
            .joinToString(" ") { it.text }
            .take(140)
            .ifBlank { null }

    fun observeTrash(): Flow<List<Recording>> = dao.observeTrash()

    /** Manda a la papelera; se borra de verdad a los [TRASH_DAYS] días. */
    suspend fun moveToTrash(id: Long) = dao.setDeletedAt(id, System.currentTimeMillis())

    suspend fun restore(id: Long) = dao.setDeletedAt(id, null)

    /** Borra la fila y el archivo de audio. No se puede deshacer. */
    suspend fun deleteForever(id: Long) {
        dao.get(id)?.let { File(it.filePath).delete() }
        dao.delete(id)
    }

    suspend fun emptyTrash() = dao.trashedUntil(Long.MAX_VALUE).forEach { deleteForever(it.id) }

    /** Borra lo que ya cumplió su plazo en la papelera. */
    suspend fun purgeTrash(now: Long = System.currentTimeMillis()) =
        dao.trashedUntil(now - TRASH_DAYS * DAY_MS).forEach { deleteForever(it.id) }

    suspend fun allForBackup(): List<RecordingWithSegments> = dao.allWithSegments()

    /** La misma grabación, si ya está en este teléfono, aunque le hayan cambiado el nombre. */
    suspend fun find(createdAt: Long, durationMs: Long): Recording? = dao.find(createdAt, durationMs)

    suspend fun addComplete(rec: RecordingWithSegments): Long = dao.insertAll(rec.recording, rec.segments, rec.marks)

    companion object {
        const val TRASH_DAYS = 30
        private const val DAY_MS = 24 * 60 * 60 * 1000L

        /** Días que le quedan en la papelera a algo borrado en [deletedAt]. */
        fun daysLeft(deletedAt: Long, now: Long = System.currentTimeMillis()): Int =
            (TRASH_DAYS - (now - deletedAt) / DAY_MS).toInt().coerceIn(0, TRASH_DAYS)
    }
}
