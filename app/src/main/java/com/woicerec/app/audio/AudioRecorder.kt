package com.woicerec.app.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.woicerec.app.data.AudioQuality
import com.woicerec.app.data.RecordFormat
import java.io.File

/** Una grabación en curso, en el formato que sea. */
interface Capture {
    fun pause()
    fun resume()

    /** Amplitud máxima desde la última llamada (0..32767), para dibujar la onda. */
    fun maxAmplitude(): Int

    /** Devuelve false si no quedó audio válido. */
    fun stop(): Boolean
}

/** Graba el micrófono a M4A ([AacRecorder]) o WAV ([WavRecorder]). */
class AudioRecorder(private val context: Context) {

    private var capture: Capture? = null
    private var currentFile: File? = null

    /** [onError] avisa si la grabación se corta sola, por ejemplo por falta de espacio. */
    fun start(quality: AudioQuality, format: RecordFormat, onError: () -> Unit): File {
        check(capture == null) { "Ya hay una grabación en curso" }
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "rec_${System.currentTimeMillis()}.${format.extension}")
        try {
            capture = when (format) {
                RecordFormat.M4A -> AacRecorder(context, file, quality, onError)
                RecordFormat.WAV -> WavRecorder(file, quality.sampleRate, onError)
            }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        currentFile = file
        return file
    }

    fun pause() = capture?.pause()

    fun resume() = capture?.resume()

    fun maxAmplitude(): Int = capture?.maxAmplitude() ?: 0

    /** Detiene y devuelve el archivo, o null si no había grabación o no quedó audio válido. */
    fun stop(): File? {
        val ok = (capture ?: return null).stop()
        capture = null
        val file = currentFile
        currentFile = null
        if (!ok) file?.delete()
        return file.takeIf { ok }
    }
}

/** Graba a AAC/M4A con MediaRecorder. */
class AacRecorder(context: Context, file: File, quality: AudioQuality, onError: () -> Unit) : Capture {

    private val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
    } else {
        @Suppress("DEPRECATION") MediaRecorder()
    }

    init {
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(quality.sampleRate)
            recorder.setAudioEncodingBitRate(quality.aacBitRate)
            recorder.setOutputFile(file.absolutePath)
            recorder.setOnErrorListener { _, _, _ -> onError() }
            recorder.prepare()
            recorder.start()
        } catch (e: Exception) {
            recorder.release()
            throw e
        }
    }

    override fun pause() = recorder.pause()
    override fun resume() = recorder.resume()
    override fun maxAmplitude(): Int = recorder.maxAmplitude

    override fun stop(): Boolean {
        // stop() falla si no se alcanzó a grabar nada; el archivo queda inservible.
        val ok = runCatching { recorder.stop() }.isSuccess
        recorder.release()
        return ok
    }
}
