package com.woicerec.app.bubble

import kotlinx.coroutines.flow.MutableStateFlow

/** Lo que decide si la burbuja se ve. Vive en la app; la dibuja [BubbleWindow] desde el servicio de grabación. */
class BubbleState {
    /** Se abrió con el botón de la pantalla Grabar: sigue ahí aunque no se esté grabando. */
    val open = MutableStateFlow(false)
    /** Se arrastró a la X durante una grabación. La grabación sigue. */
    val hidden = MutableStateFlow(false)
    /** Waudio está en pantalla. */
    val appVisible = MutableStateFlow(false)
    /** Acaba de guardarse una grabación y la burbuja lo está mostrando. */
    val saved = MutableStateFlow(false)

    /** Dónde quedó, para que la próxima vez aparezca ahí. */
    var onLeft = false
    /** Distancia al borde superior en píxeles; null si nunca se movió. */
    var top: Int? = null

    fun onAppVisible(visible: Boolean) {
        appVisible.value = visible
        // Volver a Waudio deshace el "esconder".
        if (visible) hidden.value = false
    }

    companion object {
        /**
         * Lista para grabar, se ve si se abrió con el botón. Grabando, solo con otra app en pantalla, porque
         * Waudio ya tiene esos controles; con el ajuste [onLeave] aparece aunque no se haya abierto.
         * [busy]: se está grabando o se acaba de guardar.
         */
        fun visible(open: Boolean, hidden: Boolean, appVisible: Boolean, busy: Boolean, onLeave: Boolean): Boolean =
            !hidden && if (busy) !appVisible && (open || onLeave) else open

        /** Si al soltarla queda pegada al borde izquierdo. */
        fun docksLeft(x: Int, width: Int, area: Int): Boolean = x + width / 2 < area / 2

        /** Posición de una punta de la burbuja, sin que se salga de un espacio de tamaño [area]. */
        fun inside(position: Int, size: Int, area: Int): Int = position.coerceIn(0, (area - size).coerceAtLeast(0))
    }
}
