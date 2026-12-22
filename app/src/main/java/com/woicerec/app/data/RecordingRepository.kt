package com.woicerec.app.data

import java.io.File
import kotlinx.coroutines.flow.Flow

class RecordingRepository(private val dao: RecordingDao) {

    fun observeAll(): Flow<List<Recording>> = dao.observeAll()

    fun observe(id: Long): Flow<RecordingWithSegments?> = dao.observeWithSegments(id)

    suspend fun get(id: Long): Recording? = dao.get(id)

    suspend fun add(recording: Recording): Long = dao.insert(recording)

    suspend fun update(recording: Recording) = dao.update(recording)

    /**
     * Análisis que quedaron a medias porque el sistema cerró la app (por ejemplo,
     * por falta de memoria): vuelven a "sin transcribir" para poder reintentarlos.
     */
    suspend fun resetInterrupted() = dao.resetInterrupted()

    suspend fun filePaths(): List<String> = dao.filePaths()

    suspend fun rename(id: Long, title: String) {
        val r = dao.get(id) ?: return
        dao.update(r.copy(title = title))
    }

    suspend fun toggleFavorite(id: Long) {
        val r = dao.get(id) ?: return
        dao.update(r.copy(favorite = !r.favorite))
    }

    suspend fun addMarks(id: Long, positionsMs: List<Long>) =
        dao.insertMarks(positionsMs.map { Mark(recordingId = id, positionMs = it) })

    /** Todas las frases, para buscar en ellas. */
    fun observePhrases(): Flow<List<PhraseRow>> = dao.observePhrases()

    /** Corrige el texto de una frase y rehace el resumen, que sale de las primeras. */
    suspend fun editPhrase(recordingId: Long, segmentId: Long, text: String) {
        dao.updateText(segmentId, text)
        val r = dao.get(recordingId) ?: return
        dao.update(r.copy(summary = summarize(dao.segments(recordingId))))
    }

    suspend fun saveAnalysis(id: Long, segments: List<Segment>) {
        dao.replaceSegments(id, segments)
        val r = dao.get(id) ?: return
        dao.update(r.copy(status = AnalysisStatus.DONE, progress = 100, summary = summarize(segments)))
    }

    /** Vista previa para la biblioteca: el comienzo de la transcripción. */
    private fun summarize(segments: List<Segment>): String? =
        segments.filter { it.kind == SegmentKind.SPEECH }
            .joinToString(" ") { it.text }
            .take(140)
            .ifBlank { null }

    /** Borra la fila y el archivo de audio. */
    suspend fun delete(id: Long) {
        dao.get(id)?.let { File(it.filePath).delete() }
        dao.delete(id)
    }
}
