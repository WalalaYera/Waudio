package com.woicerec.app.ml

import kotlinx.coroutines.delay

/**
 * Implementaciones falsas para probar la interfaz y el flujo de datos antes de
 * integrar los modelos reales. Reemplazar en [com.woicerec.app.AppContainer].
 */
object StubModels {

    /** Marca como voz los primeros dos tercios del audio. */
    val vad = object : VoiceActivityDetector {
        override suspend fun detect(pcm: FloatArray): List<TimeSpan> {
            val totalMs = pcm.size * 1000L / SAMPLE_RATE
            return listOf(TimeSpan(0, totalMs * 2 / 3))
        }
    }

    val transcriber = object : Transcriber {
        override suspend fun transcribe(
            pcm: FloatArray,
            offsetMs: Long,
            language: String,
        ): List<TranscribedPhrase> {
            delay(300)
            val totalMs = pcm.size * 1000L / SAMPLE_RATE
            val mid = offsetMs + totalMs / 2
            return listOf(
                TranscribedPhrase(TimeSpan(offsetMs, mid), "[Transcripción de prueba: aquí irá el texto real]", 0.5f),
                TranscribedPhrase(TimeSpan(mid, offsetMs + totalMs), "[Segunda frase de prueba]", 0.5f),
            )
        }
    }

    /** No etiqueta nada hasta integrar YAMNet o CED: mejor vacío que inventado. */
    val soundTagger = object : SoundTagger {
        override suspend fun tag(pcm: FloatArray): List<SoundTag> = emptyList()
    }

    /** No hace nada: deja el audio igual. */
    val noiseSuppressor = object : NoiseSuppressor {
        override val frameSize: Int = 480
        override fun process(frame: FloatArray, strength: Float) = Unit
    }
}
