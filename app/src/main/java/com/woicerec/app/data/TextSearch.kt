package com.woicerec.app.data

import java.text.Normalizer

/** Frase guardada, con lo justo para buscar en ella. */
data class PhraseRow(val recordingId: Long, val startMs: Long, val text: String)

/** Frase lista para buscar: [normalized] no lleva mayúsculas ni tildes. */
class SearchablePhrase(val row: PhraseRow) {
    val normalized = TextSearch.normalize(row.text)
}

/** Una aparición de lo buscado: frase número [phrase], letras [start] hasta [end] (sin incluir). */
data class TextMatch(val phrase: Int, val start: Int, val end: Int)

/** Texto sin mayúsculas ni tildes que recuerda de qué letra del original viene cada una. */
class IndexedText(private val original: String) {
    private val plain = StringBuilder()
    private val source = ArrayList<Int>()

    init {
        original.forEachIndexed { i, ch ->
            // Las letras simples, que son casi todas, no necesitan el normalizador.
            val letters = if (ch.code < 128) ch.lowercase() else TextSearch.normalize(ch.toString(), trim = false)
            letters.forEach { plain.append(it); source.add(i) }
        }
    }

    /** Apariciones de [query], ya normalizada, como letras del original. */
    fun find(query: String): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val out = ArrayList<IntRange>()
        var at = plain.indexOf(query)
        while (at >= 0) {
            var last = source[at + query.length - 1]
            // Una tilde escrita como signo aparte pertenece a la letra anterior.
            while (last + 1 < original.length && original[last + 1].category == CharCategory.NON_SPACING_MARK) last++
            out += source[at]..last
            at = plain.indexOf(query, at + query.length)
        }
        return out
    }
}

object TextSearch {
    private val marks = Regex("\\p{Mn}+")

    /** "Reunión" y "reunion" deben coincidir. */
    fun normalize(text: String, trim: Boolean = true): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase().let { if (trim) it.trim() else it }

    /** Todas las apariciones de [query], en orden. */
    fun allMatches(phrases: List<IndexedText>, query: String): List<TextMatch> {
        val q = normalize(query)
        return phrases.flatMapIndexed { i, p -> p.find(q).map { TextMatch(i, it.first, it.last + 1) } }
    }

    /** Primera frase de cada grabación que contiene [query]. [phrases] viene ordenada por tiempo. */
    fun firstMatches(phrases: List<SearchablePhrase>, query: String): Map<Long, PhraseRow> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyMap()
        val out = LinkedHashMap<Long, PhraseRow>()
        for (p in phrases) {
            if (p.row.recordingId !in out && q in p.normalized) out[p.row.recordingId] = p.row
        }
        return out
    }
}
