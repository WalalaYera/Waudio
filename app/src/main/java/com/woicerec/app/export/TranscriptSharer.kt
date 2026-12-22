package com.woicerec.app.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Salida hacia otras apps: portapapeles, menú Compartir y archivos. */
object TranscriptSharer {

    /** Android limita a cerca de 1 MB lo que una app le pasa a otra; con más texto hay que usar un archivo. */
    private const val MAX_CHARS = 200_000

    /** Devuelve false si el texto es demasiado largo para el portapapeles. */
    fun copy(context: Context, text: String): Boolean {
        if (text.length > MAX_CHARS) return false
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Transcripción", text))
        return true
    }

    /** Devuelve false si el texto es demasiado largo para compartirlo sin archivo. */
    fun shareText(context: Context, title: String, text: String): Boolean {
        if (text.length > MAX_CHARS) return false
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, null))
        return true
    }

    suspend fun shareFile(context: Context, name: String, mimeType: String, content: String) {
        val uri = withContext(Dispatchers.IO) {
            // Copia temporal: se reemplaza en cada exportación.
            val dir = File(context.cacheDir, "exports")
            dir.deleteRecursively()
            if (!dir.mkdirs()) throw IOException("No se pudo crear $dir")
            val file = File(dir, name).apply { writeText(content) }
            FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        }
        shareUri(context, name, mimeType, uri)
    }

    /** Comparte el audio original con el título de la grabación como nombre. */
    fun shareAudio(context: Context, title: String, path: String) {
        val file = File(path)
        val name = TranscriptExport.fileName(title, file.extension)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file, name)
        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: "audio/*"
        shareUri(context, name, type, uri)
    }

    private fun shareUri(context: Context, name: String, mimeType: String, uri: Uri) {
        val send = Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(name, uri)
        context.startActivity(Intent.createChooser(send, null))
    }

    suspend fun save(context: Context, target: Uri, content: String) = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("No se pudo abrir $target")
        out.use { it.write(content.toByteArray()) }
    }
}
