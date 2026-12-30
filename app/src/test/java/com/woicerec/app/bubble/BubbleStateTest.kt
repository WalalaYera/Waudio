package com.woicerec.app.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleStateTest {
    private fun visible(
        open: Boolean = false, hidden: Boolean = false, appVisible: Boolean = false, busy: Boolean = false, onLeave: Boolean = false,
    ) = BubbleState.visible(open, hidden, appVisible, busy, onLeave)

    @Test
    fun `abierta con el boton se ve con y sin grabacion`() {
        assertTrue(visible(open = true))
        assertTrue(visible(open = true, busy = true))
        assertTrue(visible(open = true, appVisible = true))
        // Al grabar, la app ya muestra los mismos controles.
        assertFalse(visible(open = true, appVisible = true, busy = true))
    }

    @Test
    fun `sola aparece unicamente al grabar con otra app y el ajuste activado`() {
        assertTrue(visible(busy = true, onLeave = true))
        assertFalse(visible(busy = true, onLeave = false))
        assertFalse(visible(busy = true, onLeave = true, appVisible = true))
        assertFalse(visible(busy = false, onLeave = true))
    }

    @Test
    fun `al esconderla no se ve hasta volver a la app`() {
        assertFalse(visible(open = true, hidden = true, busy = true))
        val state = BubbleState()
        state.hidden.value = true
        state.onAppVisible(false)
        assertTrue(state.hidden.value)
        state.onAppVisible(true)
        assertFalse(state.hidden.value)
    }

    @Test
    fun `se pega al borde mas cercano y no se sale de la pantalla`() {
        assertTrue(BubbleState.docksLeft(x = 100, width = 300, area = 1080))
        assertFalse(BubbleState.docksLeft(x = 500, width = 300, area = 1080))
        assertEquals(0, BubbleState.inside(-40, 300, 1080))
        assertEquals(780, BubbleState.inside(2000, 300, 1080))
        assertEquals(0, BubbleState.inside(50, 1200, 1080))
    }

    @Test
    fun `cada momento de la grabacion tiene su aspecto`() {
        assertEquals(BubbleLook.READY, BubbleState.look(recording = false, saved = false, collapsed = false))
        assertEquals(BubbleLook.OPEN, BubbleState.look(recording = true, saved = false, collapsed = false))
        assertEquals(BubbleLook.CLOSED, BubbleState.look(recording = true, saved = false, collapsed = true))
        // Se detuvo con los botones escondidos.
        assertEquals(BubbleLook.SAVED, BubbleState.look(recording = false, saved = true, collapsed = true))
    }
}
