package com.woicerec.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    private fun release(version: String) = AppRelease(version, "https://ejemplo/$version", 1, "00")

    @Test
    fun `compara versiones por numero y no por letra`() {
        assertTrue(compareVersions("0.10.0", "0.9.0") > 0)
        assertTrue(compareVersions("1.0", "0.13.2") > 0)
        assertEquals(0, compareVersions("0.13", "0.13.0"))
    }

    @Test
    fun `ofrece la version mas alta solo si es mas nueva`() {
        val all = listOf("0.9.0", "0.14.0", "0.13.0").map(::release)
        assertEquals("0.14.0", newestAfter("0.13.0", all)?.version)
        assertNull(newestAfter("0.14.0", all))
        assertNull(newestAfter("0.15.0", all))
        assertNull(newestAfter("0.13.0", emptyList()))
    }

    @Test
    fun `solo acepta el mismo paquete con la misma firma`() {
        fun ok(pkg: String?, update: Set<String>, installed: Set<String> = setOf("a")) =
            isTrustedUpdate("com.woicerec.app", installed, pkg, update)
        assertTrue(ok("com.woicerec.app", setOf("a")))
        assertFalse("otra app disfrazada", ok("com.falsa.app", setOf("a")))
        assertFalse("firma ajena", ok("com.woicerec.app", setOf("b")))
        assertFalse("sin firma", ok("com.woicerec.app", emptySet()))
        assertFalse("no se pudo leer la firma instalada", ok("com.woicerec.app", setOf("a"), emptySet()))
        assertFalse("sin paquete", ok(null, setOf("a")))
        // Al cambiar de llave, la versión nueva trae las dos; después ya no sirve la antigua sola.
        assertTrue(ok("com.woicerec.app", setOf("a", "b")))
        assertFalse(ok("com.woicerec.app", setOf("a"), installed = setOf("b")))
    }
}
