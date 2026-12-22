package com.woicerec.app.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.woicerec.app.data.AudioQuality
import java.io.File

/**
 * Graba a AAC/M4A con MediaRecorder.
 *
 * Pendiente: para transcripción en vivo hará falta un segundo camino con
 * AudioRecord (PCM 16 kHz mono) que alimente al VAD y al ASR en streaming.
 */
class AudioRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    var currentFile: File? = null
        private set

    val isRecording: Boolean get() = recorder != null

    /** [onError] avisa si la grabación se corta sola, por ejemplo por falta de espacio. */
    fun start(quality: AudioQuality, onError: () -> Unit): File {
        check(recorder == null) { "Ya hay una grabación en curso" }
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "rec_${System.currentTimeMillis()}.m4a")
        val (sampleRate, bitRate) = when (quality) {
            AudioQuality.LOW -> 16_000 to 32_000
            AudioQuality.STANDARD -> 44_100 to 96_000
            AudioQuality.HIGH -> 48_000 to 192_000
        }
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION") MediaRecorder()
        }
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(sampleRate)
            r.setAudioEncodingBitRate(bitRate)
            r.setOutputFile(file.absolutePath)
            r.setOnErrorListener { _, _, _ -> onError() }
            r.prepare()
            r.start()
        } catch (e: Exception) {
            r.release()
            file.delete()
            throw e
        }
        recorder = r
        currentFile = file
        return file
    }

    fun pause() = recorder?.pause()

    fun resume() = recorder?.resume()

    /** Amplitud máxima desde la última llamada (0..32767), para dibujar la onda. */
    fun maxAmplitude(): Int = recorder?.maxAmplitude ?: 0

    /** Detiene y devuelve el archivo, o null si no había grabación o no quedó audio válido. */
    fun stop(): File? {
        val r = recorder ?: return null
        // stop() falla si no se alcanzó a grabar nada; el archivo queda inservible.
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        recorder = null
        val file = currentFile
        currentFile = null
        if (!ok) file?.delete()
        return file.takeIf { ok }
    }
}
