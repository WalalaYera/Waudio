package com.woicerec.app.audio

import com.woicerec.app.ml.NoiseSuppressor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoiseReducerTest {

    /** Modelo falso: atrasa la señal [delay] muestras y la multiplica por [gain]. Retiene bloques incompletos. */
    private class Fake(override val delay: Int, val gain: Float) : NoiseSuppressor {
        var line = FloatArray(delay)
        override fun process(pcm: FloatArray): FloatArray {
            line += FloatArray(pcm.size) { pcm[it] * gain }
            val n = line.size / 256 * 256
            return line.copyOf(n).also { line = line.copyOfRange(n, line.size) }
        }
        override fun reset() { line = FloatArray(delay) }
    }

    private fun tone(rate: Int, channels: Int) = ShortArray(rate * channels) { i ->
        val a = if (i % channels == 0) 9000 else 5000
        (a * sin(2 * PI * 300 * (i / channels) / rate)).toInt().toShort()
    }

    private fun run(x: ShortArray, rate: Int, ch: Int, model: NoiseSuppressor?, strength: (Int) -> Float): ShortArray {
        val r = NoiseReducer(rate, ch).apply { reset() }
        var out = ShortArray(0)
        val size = 777 * ch
        for ((k, i) in (x.indices step size).withIndex()) {
            out += r.process(x.copyOfRange(i, minOf(i + size, x.size)), strength(k), model)
        }
        return out + r.finish(strength(Int.MAX_VALUE))
    }

    @Test
    fun `un modelo que no cambia nada deja el audio igual y alineado`() {
        for (rate in listOf(8_000, 16_000, 22_050, 44_100, 48_000)) for (ch in 1..2) for (delay in listOf(0, 640)) {
            val x = tone(rate, ch)
            val y = run(x, rate, ch, Fake(delay, 1f)) { 1f }
            assertEquals(x.size, y.size)
            // Los bordes se omiten: ahí el filtro mezcla con silencio.
            val worst = (rate / 50 * ch until x.size - rate / 50 * ch).maxOf { abs(x[it] - y[it]) }
            assertTrue("$rate Hz, $ch canales, retraso $delay: $worst", worst < 60)
        }
    }

    @Test
    fun `la intensidad decide cuanto ruido queda`() {
        val x = tone(48_000, 1)
        val y = run(x, 48_000, 1, Fake(640, 0f)) { 0.7f }
        assertEquals(x.size, y.size)
        for (i in x.indices) assertEquals(x[i] * 0.3f, y[i].toFloat(), 1f)
    }

    @Test
    fun `apagada pasa intacta`() {
        val x = tone(44_100, 2)
        assertArrayEquals(x, run(x, 44_100, 2, null) { 0f })
        assertArrayEquals(x, run(x, 44_100, 2, Fake(0, 0f)) { 0f })
    }

    @Test
    fun `encender y apagar mientras suena no pierde audio ni hace clics`() {
        val x = tone(48_000, 1)
        val y = run(x, 48_000, 1, Fake(640, 0f)) { if (it in 15..35) 1f else 0f }
        assertEquals(x.size, y.size)
        assertArrayEquals(x.copyOf(777 * 15), y.copyOf(777 * 15))
        assertArrayEquals(x.copyOfRange(40_000, 48_000), y.copyOfRange(40_000, 48_000))
        assertTrue(y.slice(18_000..24_000).all { it.toInt() == 0 })
        assertTrue((1 until y.size).maxOf { abs(y[it] - y[it - 1]) } < 500)
    }
}
