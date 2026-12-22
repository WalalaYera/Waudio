package com.woicerec.app.ml

import android.content.Context
import com.woicerec.app.data.AsrModel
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

    private val root = File(context.filesDir, "models").also { r ->
        // La identificación de hablantes se quitó en 0.6.0: liberar sus 30 MB.
        OBSOLETE.forEach { File(r, it).deleteRecursively() }
    }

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
        private const val HF_PARAKEET =
            "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main"

        private const val HF_CANARY =
            "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-canary-180m-flash-en-es-de-fr-int8/resolve/main"

        /** Canary 180m flash de NVIDIA (español, inglés, alemán y francés), int8. 207 MB en total. */
        val CANARY_180M = DownloadableModel(
            id = "canary-180m-flash-int8",
            label = "Canary 180m (int8)",
            files = listOf(
                ModelFile("encoder.int8.onnx", "$HF_CANARY/encoder.int8.onnx", 132_678_643),
                ModelFile("decoder.int8.onnx", "$HF_CANARY/decoder.int8.onnx", 74_437_848),
                ModelFile("tokens.txt", "$HF_CANARY/tokens.txt", 53_555),
            ),
        )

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

        /** Parakeet TDT 0.6b v3 de NVIDIA (25 idiomas europeos), int8. 672 MB en total. */
        val PARAKEET_V3 = DownloadableModel(
            id = "parakeet-tdt-0.6b-v3-int8",
            label = "Parakeet v3 (int8)",
            files = listOf(
                ModelFile("encoder.int8.onnx", "$HF_PARAKEET/encoder.int8.onnx", 653_312_901),
                ModelFile("decoder.int8.onnx", "$HF_PARAKEET/decoder.int8.onnx", 11_845_274),
                ModelFile("joiner.int8.onnx", "$HF_PARAKEET/joiner.int8.onnx", 6_355_277),
                ModelFile("tokens.txt", "$HF_PARAKEET/tokens.txt", 93_939),
            ),
        )

        fun forAsr(model: AsrModel) = when (model) {
            AsrModel.CANARY_180M -> CANARY_180M
            AsrModel.WHISPER_SMALL -> WHISPER_SMALL
            AsrModel.PARAKEET_V3 -> PARAKEET_V3
        }

        /** Modelos que ya no se usan; sus archivos se borran al iniciar. */
        private val OBSOLETE = listOf("speaker-campplus")

        val ALL = listOf(CANARY_180M, PARAKEET_V3, WHISPER_SMALL)
    }
}
