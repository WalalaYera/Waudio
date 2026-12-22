package com.woicerec.app.audio

import com.woicerec.app.ml.NoiseSuppressor
import com.woicerec.app.ml.SAMPLE_RATE

/**
 * Reduce el ruido de un audio que llega por partes, sin cambiar su duración.
 *
 * El modelo limpia una copia mono a 16 kHz. La diferencia con el original es el
 * ruido estimado, y se le resta a cada canal según la intensidad. El original espera
 * en una cola hasta que está lista su parte limpia, así ambos quedan alineados.
 */
class NoiseReducer(private val rate: Int, private val channels: Int) {
    private val down = Resampler(rate, SAMPLE_RATE)
    private val up = Resampler(SAMPLE_RATE, rate)

    private var suppressor: NoiseSuppressor? = null
    /** Original en espera, con los canales intercalados. */
    private var queue = ShortArray(0)
    private var pending = FloatArray(0)
    private var clean = FloatArray(0)
    /** Muestras de salida del modelo que faltan por descartar: su retraso. */
    private var toDrop = 0
    private var active = false
    /** Intensidad actual. Se acerca de a poco a la pedida para no hacer clics. */
    private var gain = 0f
    private val step = 1f / (rate * RAMP_S)

    /** Descarta lo pendiente, por ejemplo al saltar a otro momento. */
    fun reset() {
        queue = ShortArray(0)
        active = false
        gain = -1f
    }

    /**
     * Procesa [input] y devuelve lo que ya está listo. [strength] va de 0 a 1; con 0, o
     * sin [model], el audio pasa intacto.
     */
    fun process(input: ShortArray, strength: Float, model: NoiseSuppressor?): ShortArray {
        val target = if (model == null) 0f else strength
        var head = ShortArray(0)
        if (active && model !== suppressor) head = stop()
        if (!active) {
            if (target == 0f) {
                gain = 0f
                return head + input
            }
            start(model!!)
            // Tras un salto entra con la intensidad completa; al encenderla, de a poco.
            if (gain < 0f) gain = target
        }
        queue += input
        feed(mono(input))
        val out = head + emit(target)
        return if (target == 0f && gain == 0f) out + stop() else out
    }

    /** Fin del audio: devuelve todo lo que quedaba en la cola. */
    fun finish(strength: Float): ShortArray {
        if (!active) return ShortArray(0)
        val target = if (suppressor == null) 0f else strength
        // Con silencio al final, el modelo entrega lo que tenía retenido.
        var tries = 0
        while (clean.size < queue.size / channels && tries++ < MAX_TAIL_BLOCKS) feed(FloatArray(rate / 10))
        return emit(target) + stop()
    }

    private fun start(model: NoiseSuppressor) {
        suppressor = model
        model.reset()
        down.reset()
        up.reset()
        pending = FloatArray(0)
        clean = FloatArray(0)
        toDrop = model.delay
        active = true
    }

    /** Deja de usar el modelo y devuelve sin procesar lo que quedaba en espera. */
    private fun stop(): ShortArray {
        active = false
        suppressor = null
        gain = 0f
        return queue.also { queue = ShortArray(0) }
    }

    private fun mono(x: ShortArray) = FloatArray(x.size / channels) { i ->
        var sum = 0f
        for (c in 0 until channels) sum += x[i * channels + c]
        sum / channels / SCALE
    }

    private fun feed(mono: FloatArray) {
        pending += down.process(mono)
        if (pending.size < BLOCK) return
        var y = suppressor!!.process(pending)
        pending = FloatArray(0)
        if (toDrop > 0) {
            val n = minOf(toDrop, y.size)
            toDrop -= n
            y = y.copyOfRange(n, y.size)
        }
        clean += up.process(y)
    }

    private fun emit(target: Float): ShortArray {
        val frames = minOf(queue.size / channels, clean.size)
        val out = ShortArray(frames * channels)
        for (i in 0 until frames) {
            gain = if (gain < target) minOf(target, gain + step) else maxOf(target, gain - step)
            var sum = 0f
            for (c in 0 until channels) sum += queue[i * channels + c]
            val noise = sum / channels - clean[i] * SCALE
            for (c in 0 until channels) {
                val v = queue[i * channels + c] - gain * noise
                out[i * channels + c] = Math.round(v).coerceIn(-32768, 32767).toShort()
            }
        }
        queue = queue.copyOfRange(frames * channels, queue.size)
        clean = clean.copyOfRange(frames, clean.size)
        return out
    }

    private companion object {
        const val SCALE = 32768f
        const val RAMP_S = 0.03f
        /** Muestras a 16 kHz que se juntan antes de llamar al modelo. */
        const val BLOCK = 1024
        const val MAX_TAIL_BLOCKS = 10
    }
}
