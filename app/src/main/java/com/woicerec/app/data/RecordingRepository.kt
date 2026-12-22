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

    suspend fun rename(id: Long, title: String) {
        val r = dao.get(id) ?: return
        dao.update(r.copy(title = title))
    }

    suspend fun toggleFavorite(id: Long) {
        val r = dao.get(id) ?: return
        dao.update(r.copy(favorite = !r.favorite))
    }

    suspend fun saveAnalysis(id: Long, segments: List<Segment>, summary: String?) {
        dao.replaceSegments(id, segments)
        val r = dao.get(id) ?: return
        dao.update(r.copy(status = AnalysisStatus.DONE, progress = 100, summary = summary))
    }

    /** Borra la fila y el archivo de audio. */
    suspend fun delete(id: Long) {
        dao.get(id)?.let { File(it.filePath).delete() }
        dao.delete(id)
    }
}
