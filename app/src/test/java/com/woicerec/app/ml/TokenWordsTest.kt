package com.woicerec.app.ml

import org.junit.Assert.assertEquals
import org.junit.Test

class TokenWordsTest {

    private fun join(vararg t: Triple<String, Float, Float>, offsetMs: Long = 0) = TokenWords.join(
        t.map { it.first },
        t.map { it.second }.toFloatArray(),
        t.map { it.third }.toFloatArray(),
        offsetMs,
    )

    @Test
    fun joinsPiecesAndAddsOffset() {
        // Salida real de Parakeet: "Milenios atrás, un".
        val words = join(
            Triple(" Mil", 1.25f, 0.25f), Triple("eni", 1.75f, 0.25f), Triple("os", 2f, 0.25f),
            Triple(" atrás", 2.25f, 0.25f), Triple(",", 2.5f, 0.5f), Triple(" un", 3f, 0.25f),
            offsetMs = 10_000,
        )
        assertEquals(
            listOf(
                TimedWord("Milenios", 11_250, 12_250),
                // La coma no alarga la palabra.
                TimedWord("atrás,", 12_250, 12_500),
                TimedWord("un", 13_000, 13_250),
            ),
            words,
        )
    }

    @Test
    fun openingSignsStartTheWordAndClosingOnesEndIt() {
        val words = join(
            Triple(" Sí", 0f, 0.5f), Triple(" .", 0.5f, 0.5f), Triple(" ¿", 1f, 0.25f),
            Triple(" Vamos", 1.25f, 0.5f), Triple("?", 1.75f, 0.25f),
        )
        assertEquals(listOf("Sí.", "¿Vamos?"), words.map { it.text })
        assertEquals(1_000L, words[1].startMs)
    }

    @Test
    fun mismatchedTimesFallBackToEmpty() {
        assertEquals(emptyList<TimedWord>(), TokenWords.join(listOf(" a", "b"), floatArrayOf(0f), floatArrayOf(), 0))
    }

    @Test
    fun phrasesUseRealTimes() {
        val words = join(
            Triple(" Hola", 0f, 0.5f), Triple(".", 0.5f, 0.25f), Triple(" Vamos", 2f, 0.5f), Triple(".", 2.5f, 0.25f),
        )
        val phrases = PhraseSplitter.split(words)
        assertEquals(listOf("Hola.", "Vamos."), phrases.map { it.text })
        assertEquals(2_000L, phrases[1].span.startMs)
    }
}
