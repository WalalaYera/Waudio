package com.woicerec.app.audio

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ImportedAudio(val file: File, val title: String, val durationMs: Long)

/** Copia un audio o video de otra app a la carpeta de grabaciones. El original no se toca. */
class AudioImporter(private val context: Context) {

    suspend fun import(uri: Uri): ImportedAudio = withContext(Dispatchers.IO) {
        if (uri.scheme != "content") throw IOException("Origen no admitido: ${uri.scheme}")
        val name = displayName(uri)
        val ext = name.substringAfterLast('.', "").lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(5)
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "imp_${UUID.randomUUID()}.${ext.ifEmpty { "audio" }}")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("No se pudo abrir $uri")
            input.use { i -> file.outputStream().use { i.copyTo(it) } }
            if (!hasAudio(file)) throw IOException("El archivo no tiene audio")
            ImportedAudio(file, title(name), duration(file))
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    private fun displayName(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }.orEmpty()

    private fun title(name: String) = name.substringBeforeLast('.').trim().take(120).ifEmpty { "Audio importado" }

    private fun hasAudio(file: File): Boolean {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(file.absolutePath)
            (0 until ex.trackCount).any {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
        } finally {
            ex.release()
        }
    }

    private fun duration(file: File): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            r.release()
        }
    }
}
