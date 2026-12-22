package com.woicerec.app.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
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
 * lo que falta por escuchar va más tenue. Sin transcripción es una barra común.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Timeline(positionMs: Long, durationMs: Long, segments: List<Segment>, onSeek: (Long) -> Unit) {
    val spans = remember(segments) { speechSpans(segments) }
    val voice = MaterialTheme.colorScheme.primary
    val silence = MaterialTheme.colorScheme.outlineVariant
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
            Box(Modifier.size(width = 6.dp, height = 32.dp).background(voice, RoundedCornerShape(3.dp)))
        },
        track = {
            Canvas(Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(6.dp))) {
                val playedX = size.width * position / total
                fun bar(x0: Float, x1: Float, color: Color) {
                    if (x1 > x0) drawRect(color, Offset(x0, 0f), Size(x1 - x0, size.height))
                }
                fun split(x0: Float, x1: Float, color: Color) {
                    bar(x0, minOf(x1, playedX), color)
                    bar(maxOf(x0, playedX), x1, color.copy(alpha = UNPLAYED))
                }
                if (spans.isEmpty()) {
                    bar(0f, playedX, voice)
                    bar(playedX, size.width, silence)
                } else {
                    bar(0f, size.width, silence)
                    for (s in spans) {
                        val x0 = size.width * s.startMs / total
                        // Una palabra suelta en un audio largo mediría menos de un píxel.
                        split(x0, maxOf(size.width * s.endMs / total, x0 + 1.dp.toPx()), voice)
                    }
                }
            }
        },
    )
}

private const val UNPLAYED = 0.45f
