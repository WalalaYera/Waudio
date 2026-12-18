package com.woicerec.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhraseSplitterTest {

    /** Palabras de 300 ms separadas por 100 ms; [gaps] agrega pausa extra antes del índice dado. */
    private fun words(text: String, gaps: Map<Int, Long> = emptyMap()): List<TimedWord> {
        var t = 0L
        return text.split(" ").mapIndexed { i, w ->
            t += gaps[i] ?: 0L
            TimedWord(w, t, t + 300).also { t += 400 }
        }
    }

    @Test
    fun splitsAtSentenceEnd() {
        val p = PhraseSplitter.split(words("Hola a todos. ¿Cómo están? Muy bien."))
        assertEquals(listOf("Hola a todos.", "¿Cómo están?", "Muy bien."), p.map { it.text })
        assertEquals(0L, p[0].span.startMs)
        assertEquals(p[1].span.startMs, 1200L)
    }

    @Test
    fun splitsAtLongPauseWithoutPunctuation() {
        val p = PhraseSplitter.split(words("primero esto segundo aquello", gaps = mapOf(2 to 1000L)))
        assertEquals(listOf("primero esto", "segundo aquello"), p.map { it.text })
    }

    @Test
    fun longSentencePrefersComma() {
        val text = (1..20).joinToString(" ") { "a$it" } + "," + " " + (21..40).joinToString(" ") { "b$it" } + "."
        val p = PhraseSplitter.split(words(text))
        assertEquals(2, p.size)
        assertTrue(p[0].text.endsWith("a20,"))
        assertTrue(p[1].text.startsWith("b21"))
    }

    @Test
    fun longSentenceWithoutCommaCutsAtLargestGap() {
        val text = (1..40).joinToString(" ") { "w$it" }
        val p = PhraseSplitter.split(words(text, gaps = mapOf(25 to 500L)))
        assertEquals("w26", p[1].text.split(" ").first())
        p.forEach { assertTrue(it.span.endMs - it.span.startMs <= PhraseSplitter.MAX_PHRASE_MS) }
    }

    @Test
    fun estimatedTimesSplitMultiSentenceChunk() {
        // Tramo VAD de 8 s con dos oraciones: la segunda debe empezar cerca de la mitad.
        val text = "Hoy revisamos el presupuesto del proyecto. Después vemos las fechas de entrega."
        val words = PhraseSplitter.estimateWords(text, TimeSpan(10_000, 18_000))
        assertEquals(10_000L, words.first().startMs)
        assertEquals(18_000L, words.last().endMs)
        val p = PhraseSplitter.split(words)
        assertEquals(2, p.size)
        assertEquals("Después vemos las fechas de entrega.", p[1].text)
        assertTrue(p[1].span.startMs in 13_500L..14_800L)
        assertEquals(p[0].span.endMs, p[1].span.startMs)
    }

    @Test
    fun everyPieceStaysUnderLimits() {
        val text = (1..200).joinToString(" ") { "x$it" }
        val p = PhraseSplitter.split(words(text))
        assertTrue(p.size >= 7)
        p.forEach {
            assertTrue(it.text.split(" ").size <= PhraseSplitter.MAX_WORDS)
            assertTrue(it.span.endMs - it.span.startMs <= PhraseSplitter.MAX_PHRASE_MS)
        }
        assertEquals(200, p.sumOf { it.text.split(" ").size })
    }
}
