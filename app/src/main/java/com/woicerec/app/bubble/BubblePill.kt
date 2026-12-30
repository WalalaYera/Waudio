package com.woicerec.app.bubble

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.woicerec.app.R
import com.woicerec.app.audio.RecState
import com.woicerec.app.audio.RecorderUi
import com.woicerec.app.ui.bouncy
import com.woicerec.app.ui.cappedSp
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.recorder.loudness
import kotlin.math.PI
import kotlin.math.roundToInt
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
private val ActionSize = 44.dp
private val ActionGap = 3.dp
/** Ancho de los tres botones juntos. */
private val ActionsWidth = ActionSize * 3 + ActionGap * 2

/**
 * La píldora que flota sobre otras apps. Lista para grabar, grabando, en pausa o recién guardada.
 * Al grabar se achica sola si no se toca, y queda solo la cuerda del logo con el tiempo.
 */
@Composable
fun BubblePill(ui: RecorderUi, look: BubbleLook, opening: Boolean, state: BubbleState, actions: BubbleActions) {
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(look == BubbleLook.OPEN) }
    val reveal = remember { Animatable(if (opening) 0f else 1f) }
    if (look == BubbleLook.OPEN) {
        LaunchedEffect(open) {
            if (open) state.collapsed.value = false
            reveal.animateTo(if (open) 1f else 0f, spring(Spring.DampingRatioNoBouncy, stiffness = 500f))
            if (!open) state.collapsed.value = true
        }
    }
    Surface(
        shape = CircleShape,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        shadowElevation = 5.dp,
        // Sin el borde se perdería sobre una app del mismo color.
        border = BorderStroke(1.dp, colors.onSurface.copy(alpha = 0.16f)),
        modifier = Modifier
            .then(if (look == BubbleLook.OPEN) Modifier.keepRoom({ reveal.value }, state.onLeft) else Modifier)
            .padding(BubbleMargin),
    ) {
        Row(Modifier.height(52.dp).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            when (look) {
                BubbleLook.READY -> Ready(actions)
                BubbleLook.OPEN -> {
                    Status(ui, open) { open = !open }
                    Actions(ui, actions, open, { open = false }, { reveal.value }, state)
                }
                BubbleLook.CLOSED -> Status(ui, open = false) { state.collapsed.value = false }
                BubbleLook.SAVED -> Saved()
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

/** La cuerda con el tiempo. Tocarla muestra u oculta los botones. */
@Composable
private fun Status(ui: RecorderUi, open: Boolean, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val recording = ui.state == RecState.RECORDING
    val status = if (!recording) "En pausa" else if (ui.silenced) "Sin sonido" else "Grabando"
    Row(
        Modifier
            .fillMaxHeight()
            .clip(CircleShape)
            // Sin la sombra de presionado: ocupaba media píldora y seguía ahí mientras cambiaba de tamaño.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = if (open) "Ocultar los botones" else "Mostrar los botones",
                onClick = toggle,
            )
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
}

/** Pausar, marcar y detener. Si no se tocan, se esconden solos. */
@Composable
private fun Actions(
    ui: RecorderUi,
    actions: BubbleActions,
    open: Boolean,
    collapse: () -> Unit,
    reveal: () -> Float,
    state: BubbleState,
) {
    val colors = MaterialTheme.colorScheme
    val recording = ui.state == RecState.RECORDING
    var touches by remember { mutableIntStateOf(0) }
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(open, touches, ui.state, state.dragging) {
        if (!open || state.dragging) return@LaunchedEffect
        // Con TalkBack Android pide más tiempo, o que no se cierre nunca.
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(COLLAPSE_MS, containsIcons = true, containsControls = true)
                ?: COLLAPSE_MS,
        )
        collapse()
    }

    // Cerrada del todo no existen: así TalkBack no los encuentra.
    val present by remember { derivedStateOf { reveal() > 0f } }
    if (open || present) {
        Row(Modifier.revealed(reveal, state.onLeft), horizontalArrangement = Arrangement.spacedBy(ActionGap)) {
            PillButton(
                if (recording) "Pausar" else "Reanudar",
                { touches++; if (recording) actions.pause() else actions.resume() },
                RoundedCornerShape(22.dp, 10.dp, 10.dp, 22.dp), colors.surfaceContainerHigh, colors.onSurface,
                Modifier.growing(0, reveal, state.onLeft),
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
                Modifier.growing(1, reveal, state.onLeft),
            ) { Icon(painterResource(R.drawable.ic_flag), null, Modifier.size(22.dp)) }
            PillButton(
                "Detener y guardar", actions.stop,
                RoundedCornerShape(10.dp, 22.dp, 22.dp, 10.dp), colors.primary, colors.onPrimary,
                Modifier.growing(2, reveal, state.onLeft),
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
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = shape,
        color = container,
        contentColor = content,
        interactionSource = source,
        modifier = modifier.size(ActionSize).bouncy(source).semantics { role = Role.Button; contentDescription = description },
    ) { Box(contentAlignment = Alignment.Center) { icon() } }
}

/** Parte visible de los botones, en píxeles, cuando están abiertos en [reveal] (0..1). */
private fun Density.revealedWidth(reveal: Float): Int = (ActionsWidth.roundToPx() * reveal.coerceIn(0f, 1f)).roundToInt()

/**
 * Deja al lado de la píldora el espacio que todavía no ocupan los botones, para que la ventana mida lo
 * mismo durante toda la animación. Cambiar el tamaño de la ventana en cada cuadro la hacía parpadear.
 * Al terminar de cerrarse, [BubbleWindow] pasa a una ventana sin ese espacio, que no tapa la app de abajo.
 */
private fun Modifier.keepRoom(reveal: () -> Float, onLeft: Boolean): Modifier = layout { measurable, constraints ->
    val room = ActionsWidth.roundToPx() - revealedWidth(reveal())
    val pill = measurable.measure(constraints.copy(minWidth = 0))
    layout(pill.width + room, pill.height) { pill.place(if (onLeft) 0 else room, 0) }
}

/** Ocupa solo el ancho ya descubierto, con los botones quietos en la pantalla: es la píldora la que se estira. */
private fun Modifier.revealed(reveal: () -> Float, onLeft: Boolean): Modifier = layout { measurable, _ ->
    val buttons = measurable.measure(Constraints())
    val width = revealedWidth(reveal())
    layout(width, buttons.height) { buttons.place(if (onLeft) 0 else width - buttons.width, 0) }
}

/** El botón número [index] crece justo en el ancho que se va descubriendo: nunca se ve cortado. */
private fun Modifier.growing(index: Int, reveal: () -> Float, onLeft: Boolean): Modifier = graphicsLayer {
    // Se descubren desde el borde de la pantalla hacia el centro.
    val turn = if (onLeft) index else 2 - index
    val shown = (revealedWidth(reveal()) - turn * (ActionSize + ActionGap).toPx()) / ActionSize.toPx()
    val scale = shown.coerceIn(0f, 1f)
    scaleX = scale
    scaleY = scale
    alpha = scale
    transformOrigin = TransformOrigin(if (onLeft) 0f else 1f, 0.5f)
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
