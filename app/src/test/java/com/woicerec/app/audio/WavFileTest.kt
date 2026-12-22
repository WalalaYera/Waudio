package com.woicerec.app.audio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WavFileTest {
    private fun temp(bytes: ByteArray) = File.createTempFile("wav", ".wav").apply { writeBytes(bytes); deleteOnExit() }

    /** Lector de WAV del propio Java. Va por reflexión porque Android no lo incluye al compilar. */
    private fun read(f: File): Pair<String, Long> {
        val stream = Class.forName("javax.sound.sampled.AudioSystem")
            .getMethod("getAudioInputStream", File::class.java).invoke(null, f) as java.io.InputStream
        return stream.use {
            val c = Class.forName("javax.sound.sampled.AudioInputStream")
            c.getMethod("getFormat").invoke(it).toString() to c.getMethod("getFrameLength").invoke(it) as Long
        }
    }

    @Test
    fun `el encabezado lo entiende un lector estandar`() {
        val f = temp(WavFile.header(44_100, 88_200) + ByteArray(88_200))
        val (format, frames) = read(f)
        assertTrue(format, "44100.0 Hz, 16 bit, mono" in format)
        assertEquals(44_100L, frames)
    }

    @Test
    fun `recupera una grabacion cortada de golpe`() {
        // El encabezado dice cero, y el corte dejó una muestra a medias.
        val f = temp(WavFile.header(16_000, 0) + ByteArray(64_001))
        assertEquals(2_000L, WavFile.repair(f))
        assertEquals(32_000L, read(f).second)
    }

    @Test
    fun `descarta lo que no sirve`() {
        assertNull(WavFile.repair(temp(ByteArray(10))))
        assertNull(WavFile.repair(temp(WavFile.header(16_000, 0))))
        assertNull(WavFile.repair(temp(ByteArray(100))))
    }
}
