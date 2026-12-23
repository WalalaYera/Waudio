package com.woicerec.app.ui.recorder

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.woicerec.app.ui.formatDuration

/** Fila de la tabla de marcas: [sinceLastMs] es el tiempo desde la marca anterior. */
internal data class MarkRow(val number: Int, val sinceLastMs: Long, val atMs: Long)

/**
 * Filas de la tabla, con la marca más nueva primero. Se calcula sobre segundos enteros, los
 * mismos que se muestran, para que los tiempos relativos siempre sumen el absoluto.
 */
internal fun markRows(marks: List<Long>): List<MarkRow> {
    val whole = marks.map { it / 1000 * 1000 }
    return whole.mapIndexed { i, at -> MarkRow(i + 1, at - (whole.getOrNull(i - 1) ?: 0L), at) }.asReversed()
}

/** Marcas puestas mientras se graba, como las vueltas de un cronómetro. */
@Composable
internal fun MarksTable(marks: List<Long>, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    // Tres filas a la vista; dos en pantallas bajas, para dejar lugar al botón de grabar.
    val height = if (LocalConfiguration.current.screenHeightDp < 700) 64.dp else 96.dp
    // La última marca siempre queda a la vista.
    LaunchedEffect(marks.size) { list.scrollToItem(0) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            val head = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
            Cells("Marca", "Desde la anterior", "En la grabación", head)
            LazyColumn(state = list, modifier = Modifier.heightIn(max = height)) {
                items(markRows(marks), key = { it.number }) { row ->
                    val style = MaterialTheme.typography.bodyLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = if (row.number == marks.size) FontWeight.Bold else FontWeight.Normal,
                    )
                    Cells("${row.number}", "+${formatDuration(row.sinceLastMs)}", formatDuration(row.atMs), style)
                }
            }
        }
    }
}

@Composable
private fun Cells(number: String, relative: String, absolute: String, style: TextStyle) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(number, Modifier.weight(0.6f), style = style)
        Text(relative, Modifier.weight(1.2f), style = style, textAlign = TextAlign.End)
        Text(absolute, Modifier.weight(1.2f), style = style, textAlign = TextAlign.End)
    }
}
