package com.woicerec.app.ml

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Audio mono a 16 kHz guardado en disco como PCM de 16 bits. Una hora en memoria
 * serían 230 MB, más de lo que Android le da a la app; en disco se lee por partes.
 */
class PcmFile(file: File) : Closeable {
    private val raf = RandomAccessFile(file, "r")

    /** Cantidad de muestras. */
    val size: Long = raf.length() / 2

    /** Muestras de [from] (incluida) a [to] (excluida), en rango -1..1. Recorta lo que quede fuera. */
    fun read(from: Long, to: Long): FloatArray {
        val a = from.coerceIn(0, size)
        val b = to.coerceIn(a, size)
        val bytes = ByteArray(((b - a) * 2).toInt())
        raf.seek(a * 2)
        raf.readFully(bytes)
        val shorts = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(shorts.remaining()) { shorts.get(it) / 32768f }
    }

    override fun close() = raf.close()
}

/** Remuestrea de [from] Hz a [to] Hz (lineal) a medida que llegan las muestras y las escribe en [file]. */
class PcmWriter(file: File, from: Int, to: Int = SAMPLE_RATE) : Closeable {
    private val out = file.outputStream().buffered(1 shl 16)
    private val ratio = from.toDouble() / to
    private var inIndex = 0L
    private var outIndex = 0L
    private var prev = 0f

    fun add(x: Float) {
        // La muestra de salida cae entre la anterior (inIndex - 1) y esta.
        while (true) {
            val pos = outIndex * ratio
            if (pos > inIndex) break
            val frac = (pos - (inIndex - 1)).toFloat()
            write(if (inIndex == 0L) x else prev * (1 - frac) + x * frac)
            outIndex++
        }
        prev = x
        inIndex++
    }

    private fun write(v: Float) {
        val s = (v * 32768f).toInt().coerceIn(-32768, 32767)
        out.write(s and 0xff)
        out.write(s shr 8 and 0xff)
    }

    override fun close() = out.close()
}
