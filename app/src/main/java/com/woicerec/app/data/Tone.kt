package com.woicerec.app.data

/** Color elegido por el usuario: tono de 0 a 360, viveza y claridad de 0 a 1 (ver Palette.kt). */
data class Tone(val hue: Float, val vivid: Float, val light: Float = 0.7f) {

    fun encode() = "$hue;$vivid;$light"

    companion object {
        /** null si el texto no se entiende. */
        fun decode(text: String?): Tone? {
            val v = text?.split(';')?.map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null }
            if (v?.size != 3) return null
            return Tone(v[0].coerceIn(0f, 360f), v[1].coerceIn(0f, 1f), v[2].coerceIn(0f, 1f))
        }
    }
}
