package com.woicerec.app.ml

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

/**
 * Silero VAD sobre sherpa-onnx. El modelo (630 KB) va en assets.
 * Cada tramo se amplía [PAD_MS] por lado: sin eso Whisper corta la primera palabra.
 */
class SileroVad(private val assets: AssetManager) : VoiceActivityDetector {

    override suspend fun detect(pcm: FloatArray): List<TimeSpan> {
        val config = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = "silero_vad.onnx",
                threshold = 0.5f,
                minSilenceDuration = 0.5f,
                minSpeechDuration = 0.25f,
                windowSize = WINDOW,
                // Whisper procesa como máximo 30 s por vez.
                maxSpeechDuration = 20f,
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
            var i = 0
            while (i + WINDOW <= pcm.size) {
                vad.acceptWaveform(pcm.copyOfRange(i, i + WINDOW))
                drain()
                i += WINDOW
            }
            vad.flush()
            drain()
        } finally {
            vad.release()
        }
        val totalMs = pcm.size * 1000L / SAMPLE_RATE
        return pad(spans, totalMs)
    }

    /** Amplía cada tramo y une los que quedan superpuestos. */
    private fun pad(spans: List<TimeSpan>, totalMs: Long): List<TimeSpan> {
        val out = mutableListOf<TimeSpan>()
        for (s in spans) {
            val p = TimeSpan((s.startMs - PAD_MS).coerceAtLeast(0), (s.endMs + PAD_MS).coerceAtMost(totalMs))
            val last = out.lastOrNull()
            if (last != null && p.startMs <= last.endMs) {
                out[out.lastIndex] = TimeSpan(last.startMs, maxOf(last.endMs, p.endMs))
            } else {
                out += p
            }
        }
        return out
    }

    companion object {
        const val WINDOW = 512
        const val PAD_MS = 250L
    }
}

/**
 * Whisper-small int8 sobre sherpa-onnx. El modelo se carga la primera vez que se
 * usa (unos segundos, ~400 MB de RAM) y se mantiene en memoria hasta [release].
 */
class WhisperTranscriber(private val models: ModelManager) : Transcriber {

    private val lock = Mutex()
    private var recognizer: OfflineRecognizer? = null
    private var loadedLanguage: String? = null

    override suspend fun transcribe(pcm: FloatArray, offsetMs: Long, language: String): List<TranscribedPhrase> =
        lock.withLock {
            check(models.isReady(ModelManager.WHISPER_SMALL)) { "El modelo Whisper no está descargado" }
            val rec = recognizerFor(language)
            val stream = rec.createStream()
            try {
                stream.acceptWaveform(pcm, SAMPLE_RATE)
                rec.decode(stream)
                val text = rec.getResult(stream).text.trim()
                if (text.isEmpty()) {
                    emptyList()
                } else {
                    val endMs = offsetMs + pcm.size * 1000L / SAMPLE_RATE
                    listOf(TranscribedPhrase(TimeSpan(offsetMs, endMs), text))
                }
            } finally {
                stream.release()
            }
        }

    private fun recognizerFor(language: String): OfflineRecognizer {
        // "auto" = Whisper detecta el idioma (cadena vacía en sherpa-onnx).
        val lang = if (language == "auto") "" else language
        recognizer?.let { if (loadedLanguage == lang) return it }
        recognizer?.release()
        val m = ModelManager.WHISPER_SMALL
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = models.file(m, "small-encoder.int8.onnx").absolutePath,
                    decoder = models.file(m, "small-decoder.int8.onnx").absolutePath,
                    language = lang,
                    task = "transcribe",
                ),
                tokens = models.file(m, "small-tokens.txt").absolutePath,
                modelType = "whisper",
                numThreads = threads,
            ),
        )
        return OfflineRecognizer(null, config).also {
            recognizer = it
            loadedLanguage = lang
        }
    }

    suspend fun release() = lock.withLock {
        recognizer?.release()
        recognizer = null
        loadedLanguage = null
    }
}
