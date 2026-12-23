package com.woicerec.app.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.woicerec.app.data.Mark
import com.woicerec.app.data.Segment
import com.woicerec.app.data.SegmentKind
import com.woicerec.app.ml.TimeSpan
import com.woicerec.app.ui.formatDuration

/** Tramos con voz, uniendo las frases separadas por pausas de menos de [maxGapMs]. */
fun speechSpans(segments: List<Segment>, maxGapMs: Long = 500): List<TimeSpan> {
    val out = mutableListOf<TimeSpan>()
    for (s in segments.filter { it.kind == SegmentKind.SPEECH }.sortedBy { it.startMs }) {
        val last = out.lastOrNull()
        if (last != null && s.startMs - last.endMs < maxGapMs) {
            out[out.lastIndex] = last.copy(endMs = maxOf(last.endMs, s.endMs))
        } else {
            out += TimeSpan(s.startMs, s.endMs)
        }
    }
    return out
}

/**
 * Línea de tiempo deslizante. Marca con color dónde hay voz y deja en gris los silencios;
 * lo que falta por escuchar va más tenue. Los puntos son las marcas. Sin transcripción es una
 * barra común.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Timeline(positionMs: Long, durationMs: Long, segments: List<Segment>, marks: List<Mark>, onSeek: (Long) -> Unit) {
    val spans = remember(segments) { speechSpans(segments) }
    val voice = MaterialTheme.colorScheme.secondary
    val silence = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val total = durationMs.coerceAtLeast(1).toFloat()
    val position = positionMs.toFloat().coerceIn(0f, total)
    Slider(
        value = position,
        onValueChange = { onSeek(it.toLong()) },
        valueRange = 0f..total,
        modifier = Modifier.semantics {
            contentDescription = "Línea de tiempo"
            stateDescription = "${formatDuration(positionMs)} de ${formatDuration(durationMs)}"
        },
        thumb = {
            // Invisible: la barra se dibuja junto con la línea para que siempre calcen. Material
            // reserva 20 dp de ancho, y una más angosta quedaba corrida a la izquierda.
            Spacer(Modifier.size(width = 20.dp, height = 36.dp))
        },
        track = {
            Canvas(Modifier.fillMaxWidth().height(36.dp)) {
                val playedX = size.width * position / total
                val gap = 1.dp.toPx()
                // Barra redondeada, partida en lo ya escuchado y lo que falta.
                fun bar(x0: Float, x1: Float, thick: Float, color: Color) {
                    val w = maxOf(x1 - x0 - 2 * gap, gap)
                    val top = (size.height - thick) / 2
                    val round = CornerRadius(minOf(thick, w) / 2)
                    fun draw(from: Float, to: Float, c: Color) {
                        if (to > from) {
                            clipRect(left = from, right = to) { drawRoundRect(c, Offset(x0 + gap, top), Size(w, thick), round) }
                        }
                    }
                    draw(x0, minOf(x1, playedX), color)
                    draw(maxOf(x0, playedX), maxOf(x1, x0 + 2 * gap), color.copy(alpha = UNPLAYED))
                }
                val thin = 6.dp.toPx()
                if (spans.isEmpty()) {
                    bar(0f, size.width, thin * 2, voice)
                } else {
                    var from = 0f
                    for (s in spans) {
                        val x0 = size.width * s.startMs / total
                        val x1 = size.width * s.endMs / total
                        if (x0 - from > 3 * gap) bar(from, x0, thin, silence)
                        bar(x0, x1, 20.dp.toPx(), voice)
                        from = x1
                    }
                    if (size.width - from > 3 * gap) bar(from, size.width, thin, silence)
                }
                for (m in marks) {
                    val r = 3.5.dp.toPx()
                    drawCircle(ink, r, Offset((size.width * m.positionMs / total).coerceIn(r, size.width - r), r))
                }
                val half = 3.dp.toPx()
                drawRoundRect(ink, Offset(playedX - half, 0f), Size(2 * half, size.height), CornerRadius(half))
            }
        },
    )
}

private const val UNPLAYED = 0.4f
