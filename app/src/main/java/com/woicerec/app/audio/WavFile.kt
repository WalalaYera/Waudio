package com.woicerec.app.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Encabezado de los WAV que graba la app: PCM de 16 bits, mono. */
object WavFile {
    const val HEADER = 44
    /** El tamaño va en 32 bits. Se deja margen: son unas 12 horas a 48 kHz. */
    const val MAX_DATA = 4_290_000_000L

    fun header(rate: Int, dataBytes: Long): ByteArray =
        ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()).putInt((dataBytes + HEADER - 8).toInt()).put("WAVE".toByteArray())
            put("fmt ".toByteArray()).putInt(16)
            putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            put("data".toByteArray()).putInt(dataBytes.toInt())
        }.array()

    /**
     * Corrige el encabezado de una grabación que se cortó de golpe, para que incluya todo
     * lo que alcanzó a escribirse. Devuelve su duración en milisegundos, o null si no sirve.
     */
    fun repair(file: File): Long? {
        if (file.length() <= HEADER) return null
        RandomAccessFile(file, "rw").use { f ->
            val head = ByteArray(HEADER).also { f.readFully(it) }
            if (String(head, 0, 4) != "RIFF" || String(head, 36, 4) != "data") return null
            val rate = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN).getInt(24)
            if (rate <= 0) return null
            val data = (f.length() - HEADER) / 2 * 2
            f.seek(0)
            f.write(header(rate, data))
            return data / 2 * 1000 / rate
        }
    }
}
