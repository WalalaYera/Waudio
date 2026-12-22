package com.woicerec.app.data

import java.text.Normalizer

/** Frase guardada, con lo justo para buscar en ella. */
data class PhraseRow(val recordingId: Long, val startMs: Long, val text: String)

/** Frase lista para buscar: [normalized] no lleva mayúsculas ni tildes. */
class SearchablePhrase(val row: PhraseRow) {
    val normalized = TextSearch.normalize(row.text)
}

object TextSearch {
    private val marks = Regex("\\p{Mn}+")

    /** "Reunión" y "reunion" deben coincidir. */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase().trim()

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
