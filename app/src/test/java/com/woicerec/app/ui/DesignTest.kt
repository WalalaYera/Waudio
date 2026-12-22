package com.woicerec.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.woicerec.app.data.AppPalette
import com.woicerec.app.ui.recorder.loudness
import com.woicerec.app.ui.recorder.waveShape
import com.woicerec.app.ui.theme.oklch
import com.woicerec.app.ui.theme.paletteScheme
import com.woicerec.app.ui.theme.toAmoled
import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignTest {

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test
    fun `el texto se lee en todas las paletas`() {
        for (p in AppPalette.entries) {
            val light = paletteScheme(p, dark = false)
            val dark = paletteScheme(p, dark = true)
            for ((name, s) in listOf("claro" to light, "oscuro" to dark, "amoled" to dark.toAmoled())) {
                val pairs = mapOf(
                    "fondo" to (s.onSurface to s.surface),
                    "tarjeta" to (s.onSurfaceVariant to s.surfaceContainer),
                    "botón" to (s.onSurface to s.surfaceContainerHigh),
                    "elegido" to (s.onPrimary to s.primary),
                    "contenedor" to (s.onSecondaryContainer to s.secondaryContainer),
                    "error" to (s.error to s.surfaceContainer),
                )
                for ((where, c) in pairs) {
                    val r = contrast(c.first, c.second)
                    assertTrue("$p $name $where: $r", r >= 4.5f)
                }
            }
        }
    }

    @Test
    fun `oklch coincide con valores conocidos`() {
        val red = oklch(0.62796, 0.25768, 29.234)
        assertEquals(1f, red.red, 0.01f)
        assertEquals(0f, red.green, 0.03f)
        assertEquals(1f, oklch(1.0, 0.0, 0.0).blue, 0.01f)
    }

    @Test
    fun `la onda cierra sin saltos y no se dispara`() {
        for (star in listOf(0f, 0.5f, 1f)) {
            assertEquals(waveShape(0f, star), waveShape((2 * PI).toFloat(), star), 0.01f)
            for (i in 0..720) {
                assertTrue(waveShape((i * PI / 360).toFloat(), star) in -1.3f..1.3f)
            }
        }
    }

    @Test
    fun `el volumen va de silencio a maximo`() {
        assertEquals(0f, loudness(0f), 0f)
        assertEquals(0f, loudness(0.002f), 0f)
        assertTrue(loudness(0.05f) in 0.4f..0.6f)
        assertEquals(1f, loudness(1f), 0f)
    }
}
