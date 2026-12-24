package com.woicerec.app.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class M4aFileTest {
    private val rate = 16_000
    private val frames = List(200) { i -> Random(i).nextBytes(100 + i) }

    private fun temp(bytes: ByteArray) = File.createTempFile("aac", ".m4a").apply { writeBytes(bytes); deleteOnExit() }

    /** Lo que hay en el teléfono mientras se graba. */
    private fun recording(frames: List<ByteArray>) =
        frames.fold(M4aFile.start()) { all, f -> all + M4aFile.adts(rate, f.size) + f }

    /** Lee los trozos de audio siguiendo el índice, como un reproductor. */
    private fun play(file: File): List<ByteArray> {
        val b = ByteBuffer.wrap(file.readBytes())
        fun find(type: String, from: Int, to: Int): IntRange {
            var at = from
            while (at < to) {
                val size = b.getInt(at)
                if (String(b.array(), at + 4, 4) == type) return at + 8 until at + size
                at += size
            }
            error("Falta $type")
        }
        var r = 0 until b.capacity()
        for (type in listOf("moov", "trak", "mdia", "minf", "stbl")) r = find(type, r.first, r.last + 1)
        val sizes = find("stsz", r.first, r.last + 1).first
        val offsets = find("stco", r.first, r.last + 1).first
        return List(b.getInt(sizes + 8)) { i ->
            val at = b.getInt(offsets + 8 + 4 * i)
            b.array().copyOfRange(at, at + b.getInt(sizes + 12 + 4 * i))
        }
    }

    private fun assertFrames(expected: List<ByteArray>, file: File) {
        val actual = play(file)
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (e, a) -> assertArrayEquals(e, a) }
    }

    @Test
    fun `recupera todo lo que alcanzo a grabarse`() {
        val whole = recording(frames)
        for (cut in listOf(0, 1, 6, 50, 299)) {
            val f = temp(whole.copyOf(whole.size - cut))
            val complete = if (cut == 0) 200 else 199
            assertEquals(complete * 1024L * 1000 / rate, M4aFile.repair(f))
            assertFrames(frames.take(complete), f)
        }
    }

    @Test
    fun `no cambia una grabacion ya completa`() {
        val f = temp(recording(frames))
        M4aFile.repair(f)
        val before = f.readBytes()
        assertEquals(12_800L, M4aFile.repair(f))
        assertArrayEquals(before, f.readBytes())
    }

    @Test
    fun `se repara aunque se corte mientras se escribia el indice`() {
        val f = temp(recording(frames))
        M4aFile.repair(f)
        val done = f.readBytes()
        val audioEnd = recording(frames).size
        // El tamaño se escribe al final: con el índice a medias sigue en cero.
        val half = done.copyOf(audioEnd + 300).also { ByteBuffer.wrap(it).putInt(M4aFile.HEADER - 8, 0) }
        val g = temp(half)
        assertEquals(12_800L, M4aFile.repair(g))
        assertArrayEquals(done, g.readBytes())
    }

    @Test
    fun `al detener normalmente queda igual que reparada`() {
        val f = temp(recording(frames))
        RandomAccessFile(f, "rw").use { M4aFile.finish(it, rate, IntArray(300) { i -> 100 + i }, 200) }
        val g = temp(recording(frames)).also { M4aFile.repair(it) }
        assertArrayEquals(g.readBytes(), f.readBytes())
    }

    @Test
    fun `descarta lo que no grabo la app`() {
        assertNull(M4aFile.repair(temp(ByteArray(0))))
        assertNull(M4aFile.repair(temp(M4aFile.start())))
        assertNull(M4aFile.repair(temp(ByteArray(5000) { 7 })))
        assertNull(M4aFile.repair(temp(M4aFile.start() + ByteArray(5000) { 7 })))
    }
}
