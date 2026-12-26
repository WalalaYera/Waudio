package com.woicerec.app.update

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FirstAvailableTest {
    @Test
    fun `usa la primera direccion que responde y no consulta las demas`() {
        val asked = mutableListOf<String>()
        assertEquals("A", firstAvailable(listOf("a", "b")) { asked += it; it.uppercase() })
        assertEquals(listOf("a"), asked)
    }

    @Test
    fun `si falla la primera usa la de respaldo`() {
        assertEquals("B", firstAvailable(listOf("a", "b")) { if (it == "a") throw IOException() else "B" })
    }

    @Test
    fun `si fallan todas lanza el error de la ultima`() {
        val e = assertThrows(IOException::class.java) { firstAvailable<String>(listOf("a", "b")) { throw IOException(it) } }
        assertEquals("b", e.message)
    }
}
