package com.woicerec.app.update

import org.junit.Assert.assertEquals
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
}
