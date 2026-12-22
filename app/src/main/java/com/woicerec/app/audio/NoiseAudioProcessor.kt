package com.woicerec.app.audio

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.woicerec.app.data.NoiseModel
import com.woicerec.app.ml.NoiseSuppressor
import java.nio.ByteBuffer

/**
 * Conecta [NoiseReducer] a la reproducción de Media3. Corre en el hilo de audio, antes
 * del cambio de velocidad. [strength] y [model] se cambian desde la pantalla.
 */
@OptIn(UnstableApi::class)
class NoiseAudioProcessor(private val create: (NoiseModel) -> NoiseSuppressor) : BaseAudioProcessor() {

    @Volatile var strength = 0f
    @Volatile var model = NoiseModel.FAST

    /** Tiempo de cálculo sobre duración del audio. Con 1 o más, el teléfono no alcanza. */
    @Volatile var load = 0f
        private set

    /** El modelo no se pudo cargar; el audio suena sin procesar. */
    @Volatile var failed = false
        private set

    private var reducer: NoiseReducer? = null
    private var reducerFormat = AudioProcessor.AudioFormat.NOT_SET
    private var suppressor: NoiseSuppressor? = null
    private var loaded: NoiseModel? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val r = reducer ?: return
        val x = ShortArray(inputBuffer.remaining() / 2)
        if (x.isEmpty()) return
        inputBuffer.asShortBuffer().get(x)
        inputBuffer.position(inputBuffer.limit())
        val s = strength
        val m = if (s > 0f) suppressorFor(model) else suppressor
        val t0 = System.nanoTime()
        emit(r.process(x, s, m))
        if (s > 0f && m != null) {
            val audioNs = x.size.toFloat() / inputAudioFormat.channelCount / inputAudioFormat.sampleRate * 1e9f
            // Promedio de más o menos el último segundo.
            val weight = (audioNs / 1e9f).coerceAtMost(1f)
            load += weight * ((System.nanoTime() - t0) / audioNs - load)
        }
    }

    override fun onQueueEndOfStream() {
        reducer?.let { emit(it.finish(strength)) }
    }

    override fun onFlush() {
        // Al cerrar también se llama, ya sin formato.
        if (inputAudioFormat == AudioProcessor.AudioFormat.NOT_SET) return
        if (reducer == null || inputAudioFormat != reducerFormat) {
            reducer = NoiseReducer(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
            reducerFormat = inputAudioFormat
        }
        reducer?.reset()
    }

    override fun onReset() {
        reducer = null
        suppressor?.release()
        suppressor = null
        loaded = null
    }

    private fun emit(out: ShortArray) {
        if (out.isEmpty()) return
        val buffer = replaceOutputBuffer(out.size * 2)
        buffer.asShortBuffer().put(out)
        buffer.position(out.size * 2)
        buffer.flip()
    }

    private fun suppressorFor(wanted: NoiseModel): NoiseSuppressor? {
        if (loaded == wanted) return suppressor
        val old = suppressor
        loaded = wanted
        load = 0f
        suppressor = try {
            create(wanted).also { failed = false }
        } catch (e: Throwable) {
            Log.e("NoiseAudioProcessor", "No se pudo cargar $wanted", e)
            failed = true
            null
        }
        old?.release()
        return suppressor
    }
}
