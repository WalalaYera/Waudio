package com.woicerec.app.data

import java.io.File
import java.util.Locale

/** Espacio que ocupa la app, en bytes. */
data class StorageUsage(
    val recordings: Long,
    val recordingCount: Int,
    val trash: Long,
    val trashCount: Int,
    val models: Long,
    /** Fondo propio y archivos temporales. */
    val other: Long,
    val free: Long,
) {
    val total: Long get() = recordings + trash + models + other
}

internal fun sizeOf(dir: File): Long = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

/** "1,2 GB" o "48 MB", con las mismas unidades que muestra Android. */
fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale("es"), "%.1f GB", bytes / 1e9)
    bytes >= 1_000_000 -> "${bytes / 1_000_000} MB"
    bytes > 0 -> "Menos de 1 MB"
    else -> "0 MB"
}
