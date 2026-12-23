package com.woicerec.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.woicerec.app.data.AppPalette
import com.woicerec.app.data.BackdropStrength
import com.woicerec.app.ui.recorder.loudness
import com.woicerec.app.ui.recorder.markRows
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
    fun `los titulos se leen sobre cualquier fondo decorativo`() {
        fun over(top: Color, alpha: Float, under: Color) = Color(
            top.red * alpha + under.red * (1 - alpha),
            top.green * alpha + under.green * (1 - alpha),
            top.blue * alpha + under.blue * (1 - alpha),
        )
        for (p in AppPalette.entries) {
            val dark = paletteScheme(p, dark = true)
            for (s in listOf(paletteScheme(p, dark = false), dark, dark.toAmoled())) {
                for (strength in BackdropStrength.entries) {
                    // Los peores casos: una foto toda blanca, una toda negra y el trazo de un patrón.
                    val backs = listOf(Color.White, Color.Black).map { over(s.surface, strength.photoVeil, it) } +
                        over(s.primary, strength.patternAlpha, s.surface)
                    for (back in backs) {
                        val r = contrast(s.onSurface, back)
                        assertTrue("$p $strength: $r", r >= 4.5f)
                    }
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
    fun `la onda no tiene puntas`() {
        val step = (2 * PI / 1440).toFloat()
        for (star in listOf(0f, 1f)) {
            for (i in 0..1440) {
                val a = i * step
                // Cambio de pendiente entre dos tramos: en un quiebre sería cercano a 16.
                val bend = (waveShape(a + step, star) - 2 * waveShape(a, star) + waveShape(a - step, star)) / step
                assertTrue("$star en $i: $bend", bend in -2f..2f)
            }
        }
    }

    @Test
    fun `los tiempos relativos de las marcas suman el absoluto`() {
        val rows = markRows(listOf(4_900, 5_100, 65_300))
        assertEquals(listOf(3, 2, 1), rows.map { it.number })
        assertEquals(listOf(60_000L, 1_000L, 4_000L), rows.map { it.sinceLastMs })
        assertEquals(rows.first().atMs, rows.sumOf { it.sinceLastMs })
    }

    @Test
    fun `el volumen va de silencio a maximo`() {
        assertEquals(0f, loudness(0f), 0f)
        assertEquals(0f, loudness(0.002f), 0f)
        assertTrue(loudness(0.05f) in 0.4f..0.6f)
        assertEquals(1f, loudness(1f), 0f)
    }
}
