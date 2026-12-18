package com.woicerec.app.ml

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** Un archivo de un modelo descargable, con su tamaño exacto para verificarlo. */
data class ModelFile(val name: String, val url: String, val bytes: Long)

data class DownloadableModel(
    val id: String,
    val label: String,
    val files: List<ModelFile>,
) {
    val totalBytes: Long get() = files.sumOf { it.bytes }
}

sealed interface ModelState {
    data object Missing : ModelState
    data class Downloading(val progress: Float) : ModelState
    data object Ready : ModelState
    data class Failed(val message: String) : ModelState
}

/**
 * Descarga y guarda los modelos grandes en el almacenamiento interno de la app.
 * No van dentro del APK porque pesan cientos de MB. La descarga se puede retomar:
 * los archivos a medias quedan como `.part` y se continúan con un encabezado Range.
 */
class ModelManager(context: Context) {

    private val root = File(context.filesDir, "models")

    private val states = ALL.associate { it.id to MutableStateFlow(stateOf(it)) }

    fun state(model: DownloadableModel): StateFlow<ModelState> = states.getValue(model.id).asStateFlow()

    fun dir(model: DownloadableModel) = File(root, model.id)

    fun file(model: DownloadableModel, name: String) = File(dir(model), name)

    fun isReady(model: DownloadableModel) =
        model.files.all { file(model, it.name).length() == it.bytes }

    private fun stateOf(model: DownloadableModel): ModelState =
        if (isReady(model)) ModelState.Ready else ModelState.Missing

    fun delete(model: DownloadableModel) {
        dir(model).deleteRecursively()
        states.getValue(model.id).value = ModelState.Missing
    }

    suspend fun download(model: DownloadableModel) =
        withContext(Dispatchers.IO) {
            val state = states.getValue(model.id)
            if (state.value is ModelState.Downloading) return@withContext
            dir(model).mkdirs()
            var done = model.files.sumOf { minOf(partialLength(model, it), it.bytes) }
            state.value = ModelState.Downloading(done.toFloat() / model.totalBytes)
            try {
                for (f in model.files) {
                    val target = file(model, f.name)
                    if (target.length() == f.bytes) continue
                    val part = File(target.path + ".part")
                    var have = part.length()
                    val conn = (URL(f.url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        if (have > 0) setRequestProperty("Range", "bytes=$have-")
                    }
                    // Si el servidor ignora el Range, empezar de cero.
                    if (have > 0 && conn.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                        done -= have
                        have = 0
                        part.delete()
                    }
                    if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode} en ${f.name}")
                    RandomAccessFile(part, "rw").use { out ->
                        out.seek(have)
                        conn.inputStream.use { input ->
                            val buf = ByteArray(1 shl 16)
                            var lastEmit = 0L
                            while (coroutineContext.isActive) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (done - lastEmit > 1_000_000) {
                                    lastEmit = done
                                    state.value = ModelState.Downloading(done.toFloat() / model.totalBytes)
                                }
                            }
                        }
                    }
                    conn.disconnect()
                    if (part.length() != f.bytes) error("Tamaño incorrecto en ${f.name}: ${part.length()} bytes")
                    part.renameTo(target)
                }
                state.value = ModelState.Ready
            } catch (e: Exception) {
                state.value = ModelState.Failed(e.message ?: "Error de descarga")
            }
        }

    private fun partialLength(model: DownloadableModel, f: ModelFile): Long {
        val target = file(model, f.name)
        return if (target.exists()) target.length() else File(target.path + ".part").length()
    }

    companion object {
        private const val HF = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main"

        /** Whisper-small multilingüe, cuantizado a int8 (sherpa-onnx). 358 MB en total. */
        val WHISPER_SMALL = DownloadableModel(
            id = "whisper-small-int8",
            label = "Whisper small (int8)",
            files = listOf(
                ModelFile("small-encoder.int8.onnx", "$HF/small-encoder.int8.onnx", 112_442_483),
                ModelFile("small-decoder.int8.onnx", "$HF/small-decoder.int8.onnx", 262_226_114),
                ModelFile("small-tokens.txt", "$HF/small-tokens.txt", 816_730),
            ),
        )

        const val SPEAKER_FILE = "campplus_sv_en_voxceleb_16k.onnx"

        /** CAM++ de 3D-Speaker (VoxCeleb, Apache-2.0) para distinguir hablantes. 30 MB. */
        val SPEAKER = DownloadableModel(
            id = "speaker-campplus",
            label = "Identificación de hablantes",
            files = listOf(
                ModelFile(
                    SPEAKER_FILE,
                    "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/" +
                        "3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx",
                    29_596_979,
                ),
            ),
        )

        val ALL = listOf(WHISPER_SMALL, SPEAKER)
    }
}
