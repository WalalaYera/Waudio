package com.woicerec.app.ml

import com.woicerec.app.data.AsrModel

/**
 * Contratos de los modelos. Cada uno tendrá una implementación real
 * (sherpa-onnx) y otra de prueba en [StubModels].
 *
 * Todo el audio de entrada es PCM float mono a 16 kHz, en rango -1..1.
 */
const val SAMPLE_RATE = 16_000

/** Tramo de tiempo en milisegundos. */
data class TimeSpan(val startMs: Long, val endMs: Long)

/** Detector de actividad de voz. Implementación prevista: Silero VAD. */
interface VoiceActivityDetector {
    /** Devuelve los tramos que contienen voz. */
    suspend fun detect(pcm: PcmFile): List<TimeSpan>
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
    /** [language] es "es" o "en"; Parakeet lo ignora porque detecta el idioma solo. */
    suspend fun transcribe(pcm: FloatArray, offsetMs: Long, language: String, model: AsrModel): Transcript

    /** Libera la memoria del modelo. Se vuelve a cargar solo al transcribir otra vez. */
    suspend fun release() {}
}

data class SoundTag(val label: String, val score: Float)

/** Clasificador de sonidos sin voz. Implementación prevista: CED-tiny o YAMNet. */
interface SoundTagger {
    suspend fun tag(pcm: FloatArray): List<SoundTag>
}

/**
 * Supresor de ruido por partes, para usar al reproducir sin modificar el archivo.
 * Implementación: [SherpaNoiseSuppressor]. Nunca se aplica antes del [SoundTagger],
 * porque borraría lo que se quiere describir.
 */
interface NoiseSuppressor {
    /** Muestras que la salida va atrasada respecto de la entrada. */
    val delay: Int

    /** Recibe PCM a 16 kHz y devuelve lo que ya esté limpio, que puede ser menos de lo recibido. */
    fun process(pcm: FloatArray): FloatArray

    /** Olvida el audio anterior, por ejemplo al saltar a otro momento. */
    fun reset()

    fun release() {}
}
