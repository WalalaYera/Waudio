package com.woicerec.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySortTest {
    private fun rec(title: String, createdAt: Long, durationMs: Long) =
        Recording(title = title, filePath = "", createdAt = createdAt, durationMs = durationMs)

    private val items = listOf(rec("Zapato", 3, 10), rec("árbol", 1, 30), rec("Nube", 4, 20), rec("ñandú", 2, 30), rec("Barco", 5, 5))

    private fun order(sort: LibrarySort) = sort.sort(items).joinToString(" ") { it.title }

    @Test
    fun `ordena por fecha, nombre y duracion`() {
        assertEquals("Barco Nube Zapato ñandú árbol", order(LibrarySort.NEWEST))
        assertEquals("árbol ñandú Zapato Nube Barco", order(LibrarySort.OLDEST))
        // Con la misma duración, primero la más nueva.
        assertEquals("ñandú árbol Nube Zapato Barco", order(LibrarySort.LONGEST))
        assertEquals("Barco Zapato Nube ñandú árbol", order(LibrarySort.SHORTEST))
    }

    @Test
    fun `las tildes y mayusculas no cambian el orden por nombre`() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("es"))
            assertEquals("árbol Barco Nube ñandú Zapato", order(LibrarySort.NAME))
        } finally {
            java.util.Locale.setDefault(before)
        }
    }

    @Test
    fun `muestra el espacio en la unidad que corresponde`() {
        assertEquals("0 MB", formatBytes(0))
        assertEquals("Menos de 1 MB", formatBytes(999_999))
        assertEquals("48 MB", formatBytes(48_362_398))
        assertEquals("1,2 GB", formatBytes(1_234_000_000))
    }
}
