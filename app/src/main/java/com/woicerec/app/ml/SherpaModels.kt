package com.woicerec.app.ml

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineCanaryModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.woicerec.app.data.AsrModel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

/**
 * Silero VAD sobre sherpa-onnx. El modelo (630 KB) va en assets.
 *
 * Corta en cada pausa de al menos [MIN_SILENCE_S]: así cada tramo es más o menos
 * una frase y casi siempre de un solo hablante. Los tramos largos sin pausa se
 * cortan a los [MAX_SPEECH_S]. Probado en PC: con tramos largos (15 s o más) y
 * dos voces, Whisper omite frases enteras; con tramos cortos no.
 */
class SileroVad(private val assets: AssetManager) : VoiceActivityDetector {

    override suspend fun detect(pcm: PcmFile): List<TimeSpan> {
        val config = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = "silero_vad.onnx",
                threshold = 0.5f,
                minSilenceDuration = MIN_SILENCE_S,
                minSpeechDuration = 0.25f,
                windowSize = WINDOW,
                maxSpeechDuration = MAX_SPEECH_S,
            ),
            sampleRate = SAMPLE_RATE,
            numThreads = 1,
        )
        val vad = Vad(assets, config)
        val spans = mutableListOf<TimeSpan>()
        fun drain() {
            while (!vad.empty()) {
                val seg = vad.front()
                val start = seg.start.toLong() * 1000 / SAMPLE_RATE
                spans += TimeSpan(start, start + seg.samples.size * 1000L / SAMPLE_RATE)
                vad.pop()
            }
        }
        try {
            var from = 0L
            while (from + WINDOW <= pcm.size) {
                val block = pcm.read(from, from + WINDOW * BLOCK)
                var i = 0
                while (i + WINDOW <= block.size) {
                    vad.acceptWaveform(block.copyOfRange(i, i + WINDOW))
                    drain()
                    i += WINDOW
                }
                from += i
            }
            vad.flush()
            drain()
        } finally {
            vad.release()
        }
        return spans
    }

    companion object {
        const val WINDOW = 512
        /** Ventanas que se leen del disco de una vez. */
        const val BLOCK = 64
        const val MIN_SILENCE_S = 0.4f
        const val MAX_SPEECH_S = 12f
    }
}

/**
 * Transcripción con Canary, Parakeet v3 o Whisper-small (int8) sobre sherpa-onnx. El modelo
 * se carga la primera vez que se usa y se mantiene en memoria hasta [release]. Solo
 * hay uno cargado a la vez: Parakeet usa cerca de 1,6 GB de RAM medido en PC.
 */
class SherpaTranscriber(private val models: ModelManager) : Transcriber {

    private data class Key(val model: AsrModel, val language: String)

    private val lock = Mutex()
    private var recognizer: OfflineRecognizer? = null
    private var loaded: Key? = null

    override suspend fun transcribe(
        pcm: FloatArray,
        offsetMs: Long,
        language: String,
        model: AsrModel,
    ): Transcript = lock.withLock {
        val files = ModelManager.forAsr(model)
        check(models.isReady(files)) { "El modelo ${files.label} no está descargado" }
        val rec = recognizerFor(model, language)
        val stream = rec.createStream()
        try {
            stream.acceptWaveform(pcm, SAMPLE_RATE)
            rec.decode(stream)
            val result = rec.getResult(stream)
            val words = when (model) {
                AsrModel.CANARY_180M, AsrModel.WHISPER_SMALL -> emptyList()
                AsrModel.PARAKEET_V3 ->
                    TokenWords.join(result.tokens.toList(), result.timestamps, result.durations, offsetMs)
            }
            Transcript(result.text.trim(), words)
        } finally {
            stream.release()
        }
    }

    private fun recognizerFor(model: AsrModel, language: String): OfflineRecognizer {
        val lang = when (model) {
            // Canary no detecta el idioma: hay que decírselo.
            AsrModel.CANARY_180M -> if (language == "auto") "es" else language
            AsrModel.PARAKEET_V3 -> ""
            // "auto" = Whisper lo detecta (cadena vacía en sherpa-onnx).
            AsrModel.WHISPER_SMALL -> if (language == "auto") "" else language
        }
        val key = Key(model, lang)
        recognizer?.let { if (loaded == key) return it }
        // Liberar antes de cargar el otro, para no tener los dos en memoria.
        recognizer?.release()
        recognizer = null
        loaded = null
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = when (model) {
                AsrModel.CANARY_180M -> canaryConfig(lang)
                AsrModel.WHISPER_SMALL -> whisperConfig(lang)
                AsrModel.PARAKEET_V3 -> parakeetConfig()
            },
        )
        return OfflineRecognizer(null, config).also {
            recognizer = it
            loaded = key
        }
    }

    private fun canaryConfig(lang: String): OfflineModelConfig {
        val m = ModelManager.CANARY_180M
        return OfflineModelConfig(
            canary = OfflineCanaryModelConfig(
                encoder = models.file(m, "encoder.int8.onnx").absolutePath,
                decoder = models.file(m, "decoder.int8.onnx").absolutePath,
                // Mismo idioma de entrada y salida: transcribe, no traduce.
                srcLang = lang,
                tgtLang = lang,
                usePnc = true,
            ),
            tokens = models.file(m, "tokens.txt").absolutePath,
            numThreads = threads,
        )
    }

    private fun whisperConfig(lang: String): OfflineModelConfig {
        val m = ModelManager.WHISPER_SMALL
        return OfflineModelConfig(
            whisper = OfflineWhisperModelConfig(
                encoder = models.file(m, "small-encoder.int8.onnx").absolutePath,
                decoder = models.file(m, "small-decoder.int8.onnx").absolutePath,
                language = lang,
                task = "transcribe",
            ),
            tokens = models.file(m, "small-tokens.txt").absolutePath,
            modelType = "whisper",
            numThreads = threads,
        )
    }

    private fun parakeetConfig(): OfflineModelConfig {
        val m = ModelManager.PARAKEET_V3
        return OfflineModelConfig(
            transducer = OfflineTransducerModelConfig(
                encoder = models.file(m, "encoder.int8.onnx").absolutePath,
                decoder = models.file(m, "decoder.int8.onnx").absolutePath,
                joiner = models.file(m, "joiner.int8.onnx").absolutePath,
            ),
            tokens = models.file(m, "tokens.txt").absolutePath,
            modelType = "nemo_transducer",
            numThreads = threads,
        )
    }

    suspend fun release() = lock.withLock {
        recognizer?.release()
        recognizer = null
        loaded = null
    }
}
