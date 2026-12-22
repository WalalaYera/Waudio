package com.woicerec.app.ml

/** Une los tokens de un modelo con tiempos (Parakeet) en palabras. */
object TokenWords {

    /**
     * Un token que empieza con espacio abre una palabra; el resto la continúa. La
     * puntuación se pega a la palabra anterior sin alargarla, para que la pausa que
     * sigue se mida desde el final de la voz.
     *
     * @param startsS inicio de cada token en segundos, relativo al tramo.
     * @param durationsS duración de cada token en segundos (puede venir vacía).
     * @return lista vacía si los tiempos no calzan con los tokens.
     */
    fun join(tokens: List<String>, startsS: FloatArray, durationsS: FloatArray, offsetMs: Long): List<TimedWord> {
        if (startsS.size != tokens.size) return emptyList()
        val out = mutableListOf<TimedWord>()
        tokens.forEachIndexed { i, token ->
            val text = token.trim()
            if (text.isEmpty()) return@forEachIndexed
            val start = offsetMs + (startsS[i] * 1000).toLong()
            val end = start + ((durationsS.getOrNull(i) ?: 0f) * 1000).toLong()
            val last = out.lastOrNull()
            val opensWord = token.first().isWhitespace() && text.any { it !in CLOSING } &&
                last?.text?.all { it in OPENING } != true
            if (last == null || opensWord) {
                out += TimedWord(text, start, end)
            } else {
                val voiced = text.any { it.isLetterOrDigit() }
                out[out.lastIndex] = last.copy(
                    text = last.text + text,
                    endMs = if (voiced) maxOf(last.endMs, end) else last.endMs,
                )
            }
        }
        return out
    }

    private val OPENING = setOf('¿', '¡')
    private val CLOSING = setOf('.', ',', ';', ':', '?', '!', '…', '%')
}
