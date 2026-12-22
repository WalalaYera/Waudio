package com.woicerec.app.ml

import com.woicerec.app.data.AsrModel

/**
 * Contratos de los modelos. Cada uno tendrá una implementación real
 * (sherpa-onnx / whisper.cpp / TFLite) y otra de prueba en [StubModels].
 *
 * Todo el audio de entrada es PCM float mono a 16 kHz, en rango -1..1.
 */
const val SAMPLE_RATE = 16_000

/** Tramo de tiempo en milisegundos. */
data class TimeSpan(val startMs: Long, val endMs: Long)

/** Detector de actividad de voz. Implementación prevista: Silero VAD. */
interface VoiceActivityDetector {
    /** Devuelve los tramos que contienen voz. */
    suspend fun detect(pcm: FloatArray): List<TimeSpan>
}

data class TranscribedPhrase(
    val span: TimeSpan,
    val text: String,
    val confidence: Float? = null,
)

/** Texto de un tramo. [words] trae tiempos por palabra, o queda vacía si el modelo no los da. */
data class Transcript(val text: String, val words: List<TimedWord> = emptyList())

/** Reconocimiento de voz. Implementación: [SherpaTranscriber]. */
interface Transcriber {
    /** [language] es "es", "en" o "auto"; Parakeet lo ignora porque detecta el idioma solo. */
    suspend fun transcribe(pcm: FloatArray, offsetMs: Long, language: String, model: AsrModel): Transcript
}

data class SoundTag(val label: String, val score: Float)

/** Clasificador de sonidos sin voz. Implementación prevista: CED-tiny o YAMNet. */
interface SoundTagger {
    suspend fun tag(pcm: FloatArray): List<SoundTag>
}

/**
 * Supresor de ruido por cuadros. Implementación prevista: RNNoise (rápido) o
 * DeepFilterNet3 (calidad). Se aplica al reproducir y no modifica el archivo.
 * Nunca se aplica antes del [SoundTagger], porque borraría lo que se quiere describir.
 */
interface NoiseSuppressor {
    /** Tamaño de cuadro que espera el modelo, en muestras. */
    val frameSize: Int

    /** Procesa un cuadro en el lugar. [strength] va de 0 (nada) a 1 (máximo). */
    fun process(frame: FloatArray, strength: Float)

    fun release() {}
}
