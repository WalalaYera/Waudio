package com.woicerec.app.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * Los M4A que graba la app: AAC-LC mono.
 *
 * Un M4A normal no se puede leer hasta que se escribe su índice, al detener. Si la app muere antes,
 * se pierde. Por eso aquí cada trozo de audio va precedido de un encabezado ADTS, que dice cuánto
 * mide: con eso el índice se puede rehacer después. El índice apunta solo al audio, así que los
 * reproductores no ven esos encabezados.
 */
object M4aFile {
    /** Muestras de audio en cada trozo. */
    const val FRAME_SAMPLES = 1024
    const val ADTS = 7
    private val RATES = listOf(96_000, 88_200, 64_000, 48_000, 44_100, 32_000, 24_000, 22_050, 16_000, 12_000, 11_025, 8_000)

    private val FTYP = box("ftyp") { ascii("M4A "); int(0); ascii("M4A "); ascii("mp42"); ascii("isom") }
    /** Dónde va el tamaño del bloque de audio. Cero significa "hasta el final": la grabación no se completó. */
    private val SIZE_AT = FTYP.size
    val HEADER = FTYP.size + 8

    fun start(): ByteArray = FTYP + ByteArray(4) + "mdat".toByteArray()

    /** Encabezado de un trozo de [size] bytes. */
    fun adts(rate: Int, size: Int): ByteArray {
        val total = size + ADTS
        require(total < 1 shl 13) { "Trozo de audio demasiado grande" }
        return byteArrayOf(
            0xFF.toByte(),
            0xF1.toByte(),
            // AAC-LC, frecuencia y un canal.
            (0x40 or (rateIndex(rate) shl 2)).toByte(),
            (0x40 or (total shr 11)).toByte(),
            (total shr 3).toByte(),
            ((total and 7 shl 5) or 0x1F).toByte(),
            0xFC.toByte(),
        )
    }

    /** Escribe el índice. [sizes] son los tamaños de los [count] trozos, sin su encabezado. */
    fun finish(file: RandomAccessFile, rate: Int, sizes: IntArray, count: Int) {
        var end = HEADER.toLong()
        for (i in 0 until count) end += ADTS + sizes[i]
        // Lo que sobra es un trozo que quedó a medias.
        file.setLength(end)
        file.seek(end)
        file.write(index(rate, sizes, count))
        // Al final: hasta aquí, el archivo sigue marcado como incompleto y se puede reparar.
        file.seek(SIZE_AT.toLong())
        file.writeInt((end - SIZE_AT).toInt())
    }

    /**
     * Completa una grabación que se cortó de golpe. Devuelve su duración en milisegundos, o null si
     * no tiene audio o no la grabó esta clase. Si ya estaba completa, no la toca.
     */
    fun repair(file: File): Long? {
        if (file.length() <= HEADER) return null
        val head = ByteArray(HEADER)
        val sizes = Sizes()
        var rate = 0
        file.inputStream().buffered(1 shl 16).use { input ->
            if (input.readFully(head) < HEADER) return null
            if (!head.copyOf(SIZE_AT).contentEquals(FTYP) || String(head, SIZE_AT + 4, 4) != "mdat") return null
            val frame = ByteArray(1 shl 13)
            while (true) {
                if (input.readFully(frame, ADTS) < ADTS) break
                val b = IntArray(ADTS) { frame[it].toInt() and 0xFF }
                if (b[0] != 0xFF || b[1] != 0xF1) break
                val r = RATES.getOrNull(b[2] shr 2 and 0xF) ?: break
                val size = ((b[3] and 3 shl 11) or (b[4] shl 3) or (b[5] shr 5)) - ADTS
                if (size <= 0 || rate != 0 && r != rate) break
                if (input.readFully(frame, size) < size) break
                rate = r
                sizes.add(size)
            }
        }
        if (sizes.count == 0) return null
        if (ByteBuffer.wrap(head).getInt(SIZE_AT) == 0) {
            RandomAccessFile(file, "rw").use { finish(it, rate, sizes.values, sizes.count) }
        }
        return sizes.count.toLong() * FRAME_SAMPLES * 1000 / rate
    }

    /** Lista de enteros que crece sin objetos intermedios: son 155 000 por hora. */
    class Sizes {
        var values = IntArray(4096)
            private set
        var count = 0
            private set

        fun add(size: Int) {
            if (count == values.size) values = values.copyOf(count * 2)
            values[count++] = size
        }
    }

    private fun java.io.InputStream.readFully(into: ByteArray, length: Int = into.size): Int {
        var n = 0
        while (n < length) {
            val r = read(into, n, length - n)
            if (r < 0) break
            n += r
        }
        return n
    }

    private fun rateIndex(rate: Int) = RATES.indexOf(rate).also { require(it >= 0) { "AAC no admite $rate Hz" } }

    private fun index(rate: Int, sizes: IntArray, count: Int): ByteArray {
        val samples = count.toLong() * FRAME_SAMPLES
        val ms = (samples * 1000 / rate).toInt()
        var bytes = 0L
        var largest = 0
        for (i in 0 until count) {
            bytes += sizes[i]
            largest = maxOf(largest, sizes[i])
        }
        val bitRate = (bytes * 8 * rate / samples).toInt()

        val sizeTable = ByteBuffer.allocate(20 + 4 * count)
            .putInt(20 + 4 * count).put("stsz".toByteArray()).putInt(0).putInt(0).putInt(count)
        val offsetTable = ByteBuffer.allocate(16 + 4 * count)
            .putInt(16 + 4 * count).put("stco".toByteArray()).putInt(0).putInt(count)
        var at = HEADER
        for (i in 0 until count) {
            sizeTable.putInt(sizes[i])
            offsetTable.putInt(at + ADTS)
            at += ADTS + sizes[i]
        }
        return box("moov") {
            raw(box("mvhd") {
                int(0); int(0); int(0); int(1000); int(ms); int(0x10000); short(0x100); short(0); int(0); int(0)
                matrix()
                repeat(6) { int(0) }
                int(2)
            })
            raw(box("trak") {
                raw(box("tkhd") {
                    // Pista activada y usada en la reproducción.
                    int(3); int(0); int(0); int(1); int(0); int(ms); int(0); int(0); short(0); short(0); short(0x100); short(0)
                    matrix()
                    int(0); int(0)
                })
                raw(box("mdia") {
                    // Idioma "und", sin definir.
                    raw(box("mdhd") { int(0); int(0); int(0); int(rate); int(samples.toInt()); short(0x55C4); short(0) })
                    raw(box("hdlr") { int(0); int(0); ascii("soun"); int(0); int(0); int(0); ascii("Waudio\u0000") })
                    raw(box("minf") {
                        raw(box("smhd") { int(0); int(0) })
                        raw(box("dinf") { raw(box("dref") { int(0); int(1); raw(box("url ") { int(1) }) }) })
                        raw(box("stbl") {
                            raw(box("stsd") { int(0); int(1); raw(description(rate, largest, bitRate)) })
                            raw(box("stts") { int(0); int(1); int(count); int(FRAME_SAMPLES) })
                            raw(box("stsc") { int(0); int(1); int(1); int(1); int(1) })
                            raw(sizeTable.array())
                            raw(offsetTable.array())
                        })
                    })
                })
            })
        }
    }

    private fun description(rate: Int, largest: Int, bitRate: Int) = box("mp4a") {
        int(0); short(0); short(1)
        int(0); int(0); short(1); short(16); int(0); short(rate); short(0)
        raw(box("esds") {
            int(0)
            byte(3); byte(25); short(0); byte(0)
            byte(4); byte(17); byte(0x40); byte(0x15); byte(largest shr 16); short(largest); int(bitRate); int(bitRate)
            // Objeto 2 (AAC-LC), frecuencia y un canal.
            byte(5); byte(2); short((2 shl 11) or (rateIndex(rate) shl 7) or (1 shl 3))
            byte(6); byte(1); byte(2)
        })
    }

    private class Out {
        val bytes = ByteArrayOutputStream()
        fun byte(v: Int) = bytes.write(v)
        fun short(v: Int) { byte(v shr 8); byte(v) }
        fun int(v: Int) { short(v shr 16); short(v) }
        fun ascii(s: String) = raw(s.toByteArray(Charsets.US_ASCII))
        fun raw(b: ByteArray) = bytes.write(b, 0, b.size)
        fun matrix() { int(0x10000); repeat(3) { int(0) }; int(0x10000); repeat(3) { int(0) }; int(0x40000000) }
    }

    private fun box(type: String, body: Out.() -> Unit): ByteArray {
        val content = Out().apply(body).bytes.toByteArray()
        return ByteBuffer.allocate(content.size + 8).putInt(content.size + 8).put(type.toByteArray()).put(content).array()
    }
}
