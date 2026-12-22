package com.woicerec.app.ml

import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmTest {
    private fun roundTrip(samples: FloatArray, rate: Int, check: (PcmFile) -> Unit) {
        val f = File.createTempFile("pcm", null)
        try {
            PcmWriter(f, rate).use { w -> samples.forEach(w::add) }
            PcmFile(f).use(check)
        } finally {
            f.delete()
        }
    }

    @Test
    fun `misma frecuencia conserva las muestras`() {
        val src = floatArrayOf(0f, 0.5f, -0.5f, -1f, 0.25f)
        roundTrip(src, 16_000) { p ->
            assertEquals(5L, p.size)
            src.zip(p.read(0, 5).toList()).forEach { (a, b) -> assertEquals(a, b, 1e-4f) }
        }
    }

    @Test
    fun `remuestrea un tono sin deformarlo ni cambiar la duracion`() {
        for (rate in listOf(8_000, 44_100, 48_000)) {
            val src = FloatArray(rate) { (0.5 * sin(2 * PI * 200 * it / rate)).toFloat() }
            roundTrip(src, rate) { p ->
                assertTrue("$rate: ${p.size}", p.size in 15_998..16_000)
                p.read(0, p.size).forEachIndexed { i, v ->
                    assertEquals((0.5 * sin(2 * PI * 200 * i / 16_000)).toFloat(), v, 0.005f)
                }
            }
        }
    }

    @Test
    fun `leer fuera de rango se recorta`() {
        roundTrip(FloatArray(10), 16_000) { p ->
            assertEquals(10, p.read(-5, 100).size)
            assertEquals(0, p.read(20, 30).size)
        }
    }
}
