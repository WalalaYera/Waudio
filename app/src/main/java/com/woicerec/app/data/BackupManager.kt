package com.woicerec.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface BackupState {
    data object Idle : BackupState
    data class Working(val restoring: Boolean, val progress: Float) : BackupState
    data class Done(val message: String) : BackupState
    data class Failed(val message: String) : BackupState
}

/** Guarda y restaura la copia de seguridad ([BackupFile]). Sigue aunque se cambie de pantalla. */
class BackupManager(
    private val context: Context,
    private val recordings: RecordingRepository,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()
    private var job: Job? = null

    fun cancel() = job?.cancel()

    fun save(to: Uri) = run(restoring = false) { progress ->
        val (found, missing) = recordings.allForBackup().partition { File(it.recording.filePath).isFile }
        if (found.isEmpty()) {
            deleteDocument(to)
            return@run "No hay grabaciones para guardar."
        }
        try {
            // "wt": si se elige un archivo que ya existe, que no queden restos del anterior.
            val out = context.contentResolver.openOutputStream(to, "wt") ?: throw IOException("No se pudo abrir el destino")
            out.use { BackupFile.write(it, found, progress.of(found.sumOf { r -> File(r.recording.filePath).length() })) }
        } catch (e: Exception) {
            // Una copia a medias podría confundirse con una buena.
            deleteDocument(to)
            throw e
        }
        settings.update { it.copy(lastBackupAt = System.currentTimeMillis()) }
        "Copia guardada con ${count(found.size)}." +
            if (missing.isEmpty()) "" else " Faltó el audio de ${count(missing.size)}."
    }

    fun restore(from: Uri) = run(restoring = true) { progress ->
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        var added = 0
        var present = 0
        var total = 0
        var onBytes: (Long) -> Unit = {}
        val input = context.contentResolver.openInputStream(from) ?: throw IOException("No se pudo abrir la copia")
        try {
            BackupFile.read(
                input,
                onIndex = { items ->
                    total = items.size
                    val new = items.filter { recordings.find(it.content.recording.createdAt, it.content.recording.durationMs) == null }
                    if (new.sumOf { it.bytes } + SPACE_MARGIN > context.filesDir.usableSpace) throw NoSpace()
                    onBytes = progress.of(new.sumOf { it.bytes })
                },
                onAudio = { item, audio ->
                    val rec = item.content.recording
                    val existing = recordings.find(rec.createdAt, rec.durationMs)
                    if (existing != null) {
                        if (existing.deletedAt != null) {
                            recordings.restore(existing.id)
                            added++
                        } else {
                            present++
                        }
                    } else {
                        val file = File(dir, "imp_${UUID.randomUUID()}.${item.extension}")
                        try {
                            val copied = file.outputStream().use { BackupFile.copy(audio, it, onBytes) }
                            if (copied != item.bytes) throw IOException("Audio incompleto")
                            recordings.addComplete(item.content.copy(recording = rec.copy(filePath = file.absolutePath)))
                        } catch (e: Exception) {
                            file.delete()
                            throw e
                        }
                        added++
                    }
                },
            )
        } catch (e: BackupFile.NotABackup) {
            throw e
        } catch (e: BackupFile.TooNew) {
            throw e
        } catch (e: NoSpace) {
            throw e
        } catch (e: IOException) {
            if (added + present == 0) throw e
            Log.w("BackupManager", "La copia está incompleta", e)
        }
        val lost = total - added - present
        buildString {
            append(if (added == 0) "No había nada nuevo que restaurar." else "Se restauró: ${count(added)}.")
            if (present > 0) append(" Ya estaban en el teléfono: $present.")
            if (lost > 0) append(" La copia está dañada: no se ${if (lost == 1) "pudo" else "pudieron"} leer ${count(lost)}.")
        }
    }

    /** Recibe los bytes copiados y publica el avance, a lo más una vez por punto porcentual. */
    private inner class Progress(private val restoring: Boolean) {
        fun of(total: Long): (Long) -> Unit {
            var done = 0L
            var shown = -1
            return { bytes ->
                job?.ensureActive()
                done += bytes
                val percent = if (total <= 0) 0 else (done * 100 / total).toInt().coerceAtMost(100)
                if (percent != shown) {
                    shown = percent
                    _state.value = BackupState.Working(restoring, percent / 100f)
                }
            }
        }
    }

    private fun run(restoring: Boolean, work: suspend (Progress) -> String) {
        if (_state.value is BackupState.Working) return
        _state.value = BackupState.Working(restoring, 0f)
        job = scope.launch(Dispatchers.IO) {
            _state.value = try {
                BackupState.Done(work(Progress(restoring)))
            } catch (e: CancellationException) {
                _state.value = BackupState.Idle
                throw e
            } catch (e: Exception) {
                Log.w("BackupManager", "Falló la copia", e)
                BackupState.Failed(
                    when (e) {
                        is BackupFile.NotABackup -> "Ese archivo no es una copia de Waudio."
                        is BackupFile.TooNew -> "La copia es de una versión más nueva de Waudio. Actualiza la app y prueba de nuevo."
                        is NoSpace -> "No hay espacio suficiente en el teléfono para restaurar la copia."
                        else ->
                            if (restoring) "No se pudo leer la copia. Puede estar dañada."
                            else "No se pudo guardar la copia. Revisa que haya espacio en el lugar elegido."
                    },
                )
            }
        }
    }

    private fun deleteDocument(uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
    }

    private class NoSpace : IOException()

    private companion object {
        const val SPACE_MARGIN = 100_000_000L
        fun count(n: Int) = if (n == 1) "1 grabación" else "$n grabaciones"
    }
}
