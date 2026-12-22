package com.woicerec.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSearchTest {
    private val phrases = listOf(
        PhraseRow(1, 0, "Hola a todos."),
        PhraseRow(1, 2_000, "La reunión es mañana."),
        PhraseRow(1, 5_000, "Otra reunión."),
        PhraseRow(2, 0, "Nada que ver."),
    ).map(::SearchablePhrase)

    @Test
    fun `ignora tildes y mayusculas y devuelve la primera frase`() {
        assertEquals(mapOf(1L to phrases[1].row), TextSearch.firstMatches(phrases, " REUNION "))
        assertEquals(mapOf(1L to phrases[1].row), TextSearch.firstMatches(phrases, "manana"))
    }

    @Test
    fun `busqueda vacia o sin resultados`() {
        assertEquals(emptyMap<Long, PhraseRow>(), TextSearch.firstMatches(phrases, "  "))
        assertEquals(emptyMap<Long, PhraseRow>(), TextSearch.firstMatches(phrases, "xyz"))
    }
}
