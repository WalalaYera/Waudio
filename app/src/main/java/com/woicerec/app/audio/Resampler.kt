package com.woicerec.app.audio

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cambia la frecuencia de muestreo por partes, con un filtro sinc que evita ruidos
 * metálicos. La muestra n de salida corresponde al mismo instante que en la entrada,
 * sin retraso; las últimas esperan a que lleguen las muestras siguientes.
 */
class Resampler(from: Int, to: Int) {
    private val gcd = gcd(from, to)
    private val up = to / gcd
    private val down = from / gcd
    private val cutoff = minOf(1.0, to.toDouble() / from) * 0.95
    private val half = ceil(LOBES / cutoff).toInt()

    /** Un filtro por cada posición posible entre dos muestras de entrada. */
    private val table = Array(up) { phase ->
        val f = DoubleArray(2 * half) { i ->
            val t = i - half + 1 - phase.toDouble() / up
            val x = PI * t * cutoff
            val sinc = if (t == 0.0) 1.0 else sin(x) / x
            sinc * (0.5 + 0.5 * cos(PI * t / half))
        }
        val sum = f.sum()
        FloatArray(f.size) { (f[it] / sum).toFloat() }
    }

    private var buf = FloatArray(0)
    /** Índice de entrada de buf[0]. Empieza antes de cero: silencio previo. */
    private var base = 0L
    private var outIndex = 0L

    init { reset() }

    fun reset() {
        buf = FloatArray(half)
        base = -half.toLong()
        outIndex = 0
    }

    fun process(x: FloatArray): FloatArray {
        if (up == down) return x
        buf += x
        val end = base + buf.size
        val out = FloatArray(((x.size + 2L * half) * up / down + 2).toInt())
        var n = 0
        while (true) {
            val pos = outIndex * down
            val i = pos / up
            if (i + half >= end) break
            val f = table[(pos % up).toInt()]
            val start = (i - half + 1 - base).toInt()
            var sum = 0f
            for (k in f.indices) sum += f[k] * buf[start + k]
            out[n++] = sum
            outIndex++
        }
        val keepFrom = (outIndex * down / up - half + 1 - base).toInt().coerceIn(0, buf.size)
        buf = buf.copyOfRange(keepFrom, buf.size)
        base += keepFrom
        return out.copyOf(n)
    }

    private companion object {
        const val LOBES = 16
        tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    }
}
