package com.woicerec.app.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 75_000 -> "1:15"; 3_725_000 -> "1:02:05". */
fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private val dateFormat = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es"))

fun formatDate(epochMs: Long): String = dateFormat.format(Date(epochMs))
