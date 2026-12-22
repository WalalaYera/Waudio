package com.woicerec.app.ml

/**
 * Implementaciones falsas para probar la interfaz y el flujo de datos antes de
 * integrar los modelos reales. Reemplazar en [com.woicerec.app.AppContainer].
 */
object StubModels {

    /** No etiqueta nada hasta integrar YAMNet o CED: mejor vacío que inventado. */
    val soundTagger = object : SoundTagger {
        override suspend fun tag(pcm: FloatArray): List<SoundTag> = emptyList()
    }
}
