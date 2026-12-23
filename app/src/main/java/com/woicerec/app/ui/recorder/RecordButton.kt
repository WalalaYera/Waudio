package com.woicerec.app.ui.recorder

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.woicerec.app.R
import com.woicerec.app.audio.RecState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

private val ButtonSize = 148.dp
/** Espacio que ocupan las ondas en su punto más alto. */
private val WavesSize = 344.dp
private const val LAYERS = 3
private const val PETALS = 8
private const val SPIKES = 12
private val LayerAlpha = listOf(0.42f, 0.24f, 0.13f)

/** Lo que se dibuja en un cuadro: tamaño de cada capa de ondas, cuánto de estrella y giro. */
private data class Waves(val levels: List<Float> = List(LAYERS) { 0f }, val star: Float = 0f, val turn: Float = 0f)

/**
 * Botón de grabar. Al empezar crece con efecto resorte y lo rodean ondas que siguen el volumen:
 * una flor si hay voz y una estrella si hay sonido sin voz. En silencio casi no se mueven.
 *
 * [level] es la amplitud del micrófono (0..1) y [voice] es null si no se sabe si hay voz.
 */
@Composable
fun RecordButton(state: RecState, level: Float, voice: Boolean?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(state) {
        val goal = when (state) {
            RecState.IDLE -> 1f
            RecState.RECORDING -> 1.17f
            RecState.PAUSED -> 1.07f
        }
        scale.animateTo(goal, spring(dampingRatio = 0.34f, stiffness = 260f))
    }

    val loudness by rememberUpdatedState(if (state == RecState.RECORDING) loudness(level).coerceAtLeast(0.16f) else 0f)
    val starry by rememberUpdatedState(voice == false && loudness(level) > 0.3f)
    var waves by remember { mutableStateOf(Waves()) }
    LaunchedEffect(state == RecState.RECORDING) {
        // Con las animaciones del sistema apagadas no gira, pero sigue reaccionando al sonido.
        val turning = ValueAnimator.areAnimatorsEnabled()
        var last = withFrameNanos { it }
        while (state == RecState.RECORDING || waves.levels.any { it > 0.01f }) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                // Cada capa sigue a la anterior: el sonido parece alejarse del botón.
                var target = loudness
                val levels = waves.levels.map { l -> (l + (target - l) * (dt * 13f).coerceAtMost(1f)).also { target = it } }
                waves = Waves(
                    levels,
                    waves.star + ((if (starry) 1f else 0f) - waves.star) * (dt * 6f).coerceAtMost(1f),
                    if (turning) waves.turn + dt else 0f,
                )
            }
        }
        waves = Waves()
    }

    val color = MaterialTheme.colorScheme.secondary
    val path = remember { Path() }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // En pantallas bajas todo se achica junto, sin que el botón quede difícil de tocar.
        val fit = minOf(1f, maxWidth / WavesSize, maxHeight / WavesSize).coerceAtLeast(0.5f)
        Canvas(Modifier.fillMaxSize()) {
            val w = waves
            for (i in LAYERS - 1 downTo 0) {
                val l = w.levels[i]
                if (l <= 0.01f) continue
                val base = (ButtonSize.toPx() / 2 * scale.value - 2.dp.toPx()) + l * (12 + i * 17).dp.toPx()
                val height = l * (13 + i * 8).dp.toPx()
                val turn = w.turn * if (i % 2 == 0) 0.3f else -0.22f
                path.rewind()
                for (j in 0 until POINTS) {
                    val a = (j * 2 * PI / POINTS).toFloat()
                    val r = (base + height * waveShape(a, w.star)) * fit
                    val x = center.x + r * cos(a + turn)
                    val y = center.y + r * sin(a + turn)
                    if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, color.copy(alpha = LayerAlpha[i]))
            }
        }
        val idle = state == RecState.IDLE
        Box(
            Modifier
                .graphicsLayer { scaleX = scale.value * fit; scaleY = scale.value * fit }
                .requiredSize(ButtonSize)
                .clip(CircleShape)
                .background(color)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (idle) R.drawable.ic_mic else R.drawable.ic_stop),
                contentDescription = if (idle) "Grabar" else "Detener y guardar",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(64.dp),
            )
        }
    }
}

private const val POINTS = 192

/**
 * Relieve de la onda en el ángulo [a], entre -1 y 1. Con [star] 0, pocos pétalos anchos; con
 * [star] 1, más puntas, delgadas y romas. Ninguna de las dos tiene quiebres.
 */
internal fun waveShape(a: Float, star: Float): Float {
    val flower = 2 * softAbs(sin(a * PETALS / 2), 0.25f) - 1
    val spikes = 1 - 2 * softAbs(cos(a * SPIKES / 2), 0.2f)
    return flower * (1 - star) + spikes * star * 0.7f
}

/** Valor absoluto de [x] (-1..1) sin el quiebre en 0; con más [round], más redondeado. */
private fun softAbs(x: Float, round: Float): Float =
    (sqrt(x * x + round) - sqrt(round)) / (sqrt(1 + round) - sqrt(round))

/** Volumen percibido (0..1) de una amplitud lineal: 0 en -48 dB, 1 cerca del máximo. */
internal fun loudness(amplitude: Float): Float =
    if (amplitude <= 0f) 0f else ((20 * log10(amplitude) + 48) / 42).coerceIn(0f, 1f)
