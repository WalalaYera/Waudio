package com.woicerec.app.audio

import android.content.Context
import com.woicerec.app.data.AudioQuality
import com.woicerec.app.data.RecordFormat
import java.io.File

/** Graba el micrófono a M4A ([AacSink]) o WAV ([WavSink]), en la carpeta de grabaciones. */
class AudioRecorder(private val context: Context) {

    private var mic: MicRecorder? = null
    private var currentFile: File? = null

    /** Android está entregando silencio en vez del micrófono. */
    val silenced: Boolean get() = mic?.silenced ?: false

    /** [onError] avisa si la grabación se corta sola, por ejemplo por falta de espacio. */
    fun start(quality: AudioQuality, format: RecordFormat, onError: () -> Unit): File {
        check(mic == null) { "Ya hay una grabación en curso" }
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "rec_${System.currentTimeMillis()}.${format.extension}")
        try {
            val sink = {
                when (format) {
                    RecordFormat.M4A -> AacSink(file, quality.sampleRate, quality.aacBitRate)
                    RecordFormat.WAV -> WavSink(file, quality.sampleRate)
                }
            }
            mic = MicRecorder(quality.sampleRate, sink, onError)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        currentFile = file
        return file
    }

    fun pause() = mic?.pause()

    fun resume() = mic?.resume()

    fun maxAmplitude(): Int = mic?.maxAmplitude() ?: 0

    /**
     * Detiene y devuelve el archivo, o null si no había grabación o no quedó audio. Falla si no se
     * pudo completar; entonces el archivo se conserva y se repara al volver a abrir la app.
     */
    fun stop(): File? {
        val m = mic ?: return null
        val file = currentFile
        mic = null
        currentFile = null
        val ok = m.stop()
        if (!ok) file?.delete()
        return file.takeIf { ok }
    }
}
