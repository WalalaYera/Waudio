package com.woicerec.app.bubble

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.woicerec.app.R
import com.woicerec.app.audio.RecState
import com.woicerec.app.audio.RecorderUi
import com.woicerec.app.ui.bouncy
import com.woicerec.app.ui.cappedSp
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.recorder.loudness
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Lo que se puede hacer desde la burbuja. */
class BubbleActions(
    val record: () -> Unit,
    val pause: () -> Unit,
    val resume: () -> Unit,
    val mark: () -> Unit,
    val stop: () -> Unit,
    val close: () -> Unit,
)

/** Espacio transparente alrededor de la píldora, para que quepa su sombra. */
val BubbleMargin = 8.dp
private const val COLLAPSE_MS = 4_000L

/**
 * La píldora que flota sobre otras apps. Lista para grabar, grabando, en pausa o recién guardada.
 * Al grabar se achica sola si no se toca, y queda solo la cuerda del logo con el tiempo.
 */
@Composable
fun BubblePill(ui: RecorderUi, saved: Boolean, actions: BubbleActions) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        shadowElevation = 5.dp,
        // Sin el borde se perdería sobre una app del mismo color.
        border = BorderStroke(1.dp, colors.onSurface.copy(alpha = 0.16f)),
        modifier = Modifier.padding(BubbleMargin),
    ) {
        Row(Modifier.height(52.dp).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                ui.state != RecState.IDLE -> Recording(ui, actions)
                saved -> Saved()
                else -> Ready(actions)
            }
        }
    }
}

@Composable
private fun Ready(actions: BubbleActions) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = actions.record,
        shape = CircleShape,
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
        interactionSource = source,
        modifier = Modifier.fillMaxHeight().bouncy(source).semantics { role = Role.Button },
    ) {
        Row(
            Modifier.padding(start = 13.dp, end = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_mic), null, Modifier.size(22.dp))
            Text("Grabar", style = pillText(), maxLines = 1)
        }
    }
    PillButton("Cerrar burbuja", actions.close, CircleShape, Color.Transparent, colors.onSurface) {
        Icon(Icons.Filled.Close, null, Modifier.size(22.dp))
    }
}

@Composable
private fun Saved() {
    Row(
        Modifier.padding(start = 14.dp, end = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.secondary)
        Text("Guardada", style = pillText(), maxLines = 1)
    }
}

@Composable
private fun Recording(ui: RecorderUi, actions: BubbleActions) {
    val colors = MaterialTheme.colorScheme
    val recording = ui.state == RecState.RECORDING
    var open by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(open, touches, ui.state) {
        if (!open) return@LaunchedEffect
        // Con TalkBack Android pide más tiempo, o que no se cierre nunca.
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(COLLAPSE_MS, containsIcons = true, containsControls = true)
                ?: COLLAPSE_MS,
        )
        open = false
    }

    val status = if (!recording) "En pausa" else if (ui.silenced) "Sin sonido" else "Grabando"
    Row(
        Modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(onClickLabel = if (open) "Ocultar los botones" else "Mostrar los botones") { open = !open }
            // El tiempo no va en la descripción: TalkBack lo leería cada segundo.
            .semantics(mergeDescendants = true) { contentDescription = status; role = Role.Button }
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StringWave(
            level = if (recording && !ui.silenced) loudness(ui.levels.lastOrNull() ?: 0f).coerceAtLeast(0.12f) else 0f,
            phase = ui.elapsedMs / 1000f * 9f,
            color = if (ui.silenced) colors.error else colors.secondary,
        )
        Text(formatDuration(ui.elapsedMs), style = pillText(), maxLines = 1)
    }
    val bounce = spring<IntSize>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)
    AnimatedVisibility(
        open,
        enter = expandHorizontally(bounce) + fadeIn(),
        exit = shrinkHorizontally(bounce) + fadeOut(),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            PillButton(
                if (recording) "Pausar" else "Reanudar",
                { touches++; if (recording) actions.pause() else actions.resume() },
                RoundedCornerShape(22.dp, 10.dp, 10.dp, 22.dp), colors.surfaceContainerHigh, colors.onSurface,
            ) {
                Icon(painterResource(if (recording) R.drawable.ic_pause else R.drawable.ic_mic), null, Modifier.size(22.dp))
            }
            // Un destello confirma la marca: no hay vibración, porque se oiría en la grabación.
            var flash by remember { mutableStateOf(false) }
            LaunchedEffect(flash, touches) {
                if (flash) {
                    delay(500)
                    flash = false
                }
            }
            PillButton(
                "Marcar",
                { touches++; flash = true; actions.mark() },
                RoundedCornerShape(10.dp),
                if (flash) colors.secondaryContainer else colors.surfaceContainerHigh,
                if (flash) colors.onSecondaryContainer else colors.onSurface,
            ) { Icon(painterResource(R.drawable.ic_flag), null, Modifier.size(22.dp)) }
            PillButton(
                "Detener y guardar", actions.stop,
                RoundedCornerShape(10.dp, 22.dp, 22.dp, 10.dp), colors.primary, colors.onPrimary,
            ) { Icon(painterResource(R.drawable.ic_stop), null, Modifier.size(22.dp)) }
        }
    }
}

@Composable
private fun PillButton(
    description: String,
    onClick: () -> Unit,
    shape: Shape,
    container: Color,
    content: Color,
    icon: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = shape,
        color = container,
        contentColor = content,
        interactionSource = source,
        modifier = Modifier.size(44.dp).bouncy(source).semantics { role = Role.Button; contentDescription = description },
    ) { Box(contentAlignment = Alignment.Center) { icon() } }
}

/** El tiempo no crece con la letra grande del sistema, o la píldora taparía media pantalla. */
@Composable
private fun pillText(): TextStyle = MaterialTheme.typography.bodyLarge.copy(
    fontSize = cappedSp(16), fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum",
)

/**
 * La cuerda del logo: vibra con el sonido y queda recta en pausa. Se mueve con cada lectura del
 * micrófono y no cuadro a cuadro, para gastar poca batería en grabaciones de horas.
 */
@Composable
private fun StringWave(level: Float, phase: Float, color: Color) {
    val path = remember { Path() }
    Canvas(Modifier.size(30.dp, 22.dp)) {
        path.rewind()
        for (i in 0..WAVE_POINTS) {
            val t = i.toFloat() / WAVE_POINTS
            val y = center.y + level * size.height * 0.45f * sin(t * 4 * PI.toFloat() + phase) * sin(t * PI.toFloat())
            if (i == 0) path.moveTo(0f, y) else path.lineTo(t * size.width, y)
        }
        drawPath(path, color, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

private const val WAVE_POINTS = 24
