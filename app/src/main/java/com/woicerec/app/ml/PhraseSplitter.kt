package com.woicerec.app.ml

/** Una palabra con su tiempo, en milisegundos absolutos dentro de la grabación. */
data class TimedWord(val text: String, val startMs: Long, val endMs: Long)

/**
 * Divide una secuencia de palabras en frases navegables.
 *
 * 1. Corta donde termina una oración (. ? ! …).
 * 2. Corta en una pausa larga entre palabras, aunque no haya puntuación.
 * 3. Si una frase sigue siendo muy larga, la corta en el mejor punto intermedio:
 *    primero una coma o punto y coma, después la pausa más larga entre palabras.
 */
object PhraseSplitter {

    const val MAX_PHRASE_MS = 12_000L
    const val MAX_WORDS = 30
    const val PAUSE_MS = 800L

    /** No cortar dejando trozos de menos de esto, salvo fin de oración. */
    private const val MIN_WORDS = 3

    fun split(words: List<TimedWord>): List<TranscribedPhrase> {
        val out = mutableListOf<List<TimedWord>>()
        var current = mutableListOf<TimedWord>()
        for ((i, w) in words.withIndex()) {
            current += w
            val next = words.getOrNull(i + 1)
            val sentenceEnd = w.text.trimEnd().lastOrNull() in SENTENCE_END
            val longPause = next != null && next.startMs - w.endMs >= PAUSE_MS
            if (sentenceEnd || longPause || next == null) {
                out += breakLong(current)
                current = mutableListOf()
            }
        }
        return out.map { phrase ->
            TranscribedPhrase(
                span = TimeSpan(phrase.first().startMs, phrase.last().endMs),
                text = join(phrase),
            )
        }
    }

    /**
     * Reparte el tramo [span] entre las palabras de [text] según su largo, para
     * cuando el modelo entrega solo el texto. Probado en PC: error medio de ~0,4 s
     * en el inicio de cada oración dentro de tramos de hasta 12 s.
     */
    fun estimateWords(text: String, span: TimeSpan): List<TimedWord> {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        // Letras + 1, y +3 si termina en puntuación (ahí suele haber una pausa).
        val weights = words.map { w ->
            w.count { it.isLetterOrDigit() } + 1 + if (w.last() in SENTENCE_END || w.last() in CLAUSE_END) 3 else 0
        }
        val total = weights.sum().toDouble()
        val dur = span.endMs - span.startMs
        var acc = 0
        return words.mapIndexed { i, w ->
            val start = span.startMs + (dur * acc / total).toLong()
            acc += weights[i]
            TimedWord(w, start, span.startMs + (dur * acc / total).toLong())
        }
    }

    /** Une palabras respetando que los tokens de Whisper ya traen su espacio inicial. */
    fun join(words: List<TimedWord>): String = words.joinToString(" ") { it.text.trim() }

    private fun breakLong(phrase: List<TimedWord>): List<List<TimedWord>> {
        if (!tooLong(phrase)) return listOf(phrase)
        val cut = bestCut(phrase)
        return breakLong(phrase.subList(0, cut)) + breakLong(phrase.subList(cut, phrase.size))
    }

    private fun tooLong(p: List<TimedWord>) =
        p.size > MIN_WORDS * 2 && (p.size > MAX_WORDS || p.last().endMs - p.first().startMs > MAX_PHRASE_MS)

    /** Índice de la primera palabra del segundo trozo. Busca cerca del medio. */
    private fun bestCut(p: List<TimedWord>): Int {
        val range = MIN_WORDS..(p.size - MIN_WORDS)
        val mid = p.size / 2
        // Coma, punto y coma o dos puntos más cercanos al medio.
        val comma = range
            .filter { p[it - 1].text.trimEnd().lastOrNull() in CLAUSE_END }
            .minByOrNull { kotlin.math.abs(it - mid) }
        if (comma != null) return comma
        // Si no, la pausa más larga entre dos palabras (empate: la más cercana al medio).
        return range.maxWith(
            compareBy<Int> { p[it].startMs - p[it - 1].endMs }.thenBy { -kotlin.math.abs(it - mid) },
        )
    }

    private val SENTENCE_END = setOf('.', '?', '!', '…')
    private val CLAUSE_END = setOf(',', ';', ':')
}
