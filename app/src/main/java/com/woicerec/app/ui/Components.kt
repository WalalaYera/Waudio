package com.woicerec.app.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Tamaño para letras ya enormes: no crecen más con la letra grande del sistema, o no cabrían. */
@Composable
fun cappedSp(size: Int): TextUnit = (size / LocalDensity.current.fontScale.coerceAtLeast(1f)).sp

/** Título grande de una pantalla principal. */
@Composable
fun BigTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.displayLarge.copy(fontSize = cappedSp(38), lineHeight = 1.05.em),
        modifier = modifier.semantics { heading() },
    )
}

/** Se encoge al presionar y vuelve con rebote. */
@Composable
fun Modifier.bouncy(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "presión")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Forma de la fila [index] de un grupo de [count] tarjetas: redonda en los extremos del grupo. */
fun groupShape(index: Int, count: Int): Shape {
    val top = if (index == 0) 28.dp else 8.dp
    val bottom = if (index == count - 1) 28.dp else 8.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** Separación entre las filas de un grupo. */
val GroupGap = 3.dp

/** Botón redondeado con rebote. */
@Composable
fun BouncyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    minHeight: Dp = 48.dp,
    /** Lo que lee TalkBack cuando el botón solo tiene un ícono. */
    description: String? = null,
    body: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = shape,
        color = container,
        contentColor = content,
        interactionSource = source,
        modifier = modifier.heightIn(min = minHeight).bouncy(source).semantics {
            role = Role.Button
            if (description != null) contentDescription = description
        },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) { body() }
    }
}

/** Botón circular con un ícono. */
@Composable
fun CircleButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: Color = MaterialTheme.colorScheme.onSurface,
    icon: @Composable () -> Unit,
) {
    BouncyButton(
        onClick, modifier.size(48.dp), container = container, content = content, description = description, body = icon,
    )
}

/** Texto de un botón: centrado, en negrita y en dos líneas como máximo. */
@Composable
fun ButtonText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = LocalTextStyle.current.copy(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Detiene una transcripción. Avisa que se tocó, porque puede tardar unos segundos en parar. */
@Composable
fun CancelAnalysisButton(onCancel: () -> Unit, modifier: Modifier = Modifier) {
    var cancelling by remember { mutableStateOf(false) }
    BouncyButton({ cancelling = true; onCancel() }, modifier) {
        ButtonText(if (cancelling) "Cancelando…" else "Cancelar la transcripción", Modifier.padding(horizontal = 16.dp))
    }
}

/** Un botón de un grupo unido. El elegido queda relleno y completamente redondo. */
data class GroupButton(val label: String, val selected: Boolean, val onClick: () -> Unit, val weight: Float = 1f)

/** Botones unidos en una fila. Con [exclusive] se comportan como opciones; si no, como interruptores. */
@Composable
fun ButtonGroup(
    buttons: List<GroupButton>,
    modifier: Modifier = Modifier,
    exclusive: Boolean = true,
    idle: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    idleContent: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GroupGap)) {
        buttons.forEachIndexed { i, b ->
            val source = remember { MutableInteractionSource() }
            val bounce = spring<Dp>(dampingRatio = 0.6f, stiffness = 500f)
            val start by animateDpAsState(if (b.selected || i == 0) 24.dp else 10.dp, bounce, label = "inicio")
            val end by animateDpAsState(if (b.selected || i == buttons.lastIndex) 24.dp else 10.dp, bounce, label = "fin")
            Surface(
                selected = b.selected,
                onClick = b.onClick,
                // El rebote puede pasarse un poco: una esquina negativa haría fallar la forma.
                shape = RoundedCornerShape(
                    topStart = start.coerceAtLeast(0.dp), bottomStart = start.coerceAtLeast(0.dp),
                    topEnd = end.coerceAtLeast(0.dp), bottomEnd = end.coerceAtLeast(0.dp),
                ),
                color = if (b.selected) MaterialTheme.colorScheme.primary else idle,
                contentColor = if (b.selected) MaterialTheme.colorScheme.onPrimary else idleContent,
                interactionSource = source,
                modifier = Modifier.weight(b.weight).fillMaxHeight().heightIn(min = 48.dp).bouncy(source)
                    .semantics { role = if (exclusive) Role.RadioButton else Role.Checkbox },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                    ButtonText(b.label)
                }
            }
        }
    }
}

/** Tarjeta de un grupo de ajustes. */
@Composable
fun GroupCard(index: Int, count: Int, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = groupShape(index, count),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), content = content)
    }
}
