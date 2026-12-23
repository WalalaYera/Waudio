package com.woicerec.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.woicerec.app.data.AppPalette
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.Tone
import com.woicerec.app.ui.ButtonGroup
import com.woicerec.app.ui.GroupButton
import com.woicerec.app.ui.theme.colorSchemeFor
import com.woicerec.app.ui.theme.hasWallpaperColors
import com.woicerec.app.ui.theme.isDark
import com.woicerec.app.ui.theme.isTwoTone
import com.woicerec.app.ui.theme.toColor

/** Elige la paleta: de un color, de dos o con colores propios. */
@Composable
internal fun PaletteCard(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val all = AppPalette.entries - AppPalette.CUSTOM
    val (two, one) = all.filter { it != AppPalette.WALLPAPER || hasWallpaperColors }.partition { it.isTwoTone }
    CardTitle("Color")
    Subtitle("Dos colores")
    Samples(two, s, set)
    Subtitle("Un color")
    Samples(one, s, set)
    Subtitle("A tu gusto")
    Samples(listOf(AppPalette.CUSTOM), s, set)
    if (s.palette == AppPalette.CUSTOM) {
        // Copias locales: guardar toma un instante y los controles no deben saltar mientras se arrastran.
        var main by remember { mutableStateOf(s.customMain) }
        var accent by remember { mutableStateOf(s.customAccent) }
        TwoToneEditor(
            "Principal" to main,
            "Secundario" to accent,
            onFirst = { t ->
                main = t
                set { it.copy(customMain = t) }
            },
            onSecond = { t ->
                accent = t
                set { it.copy(customAccent = t) }
            },
        )
        Note("El principal tiñe el fondo y los botones; el secundario, los detalles. La claridad la ajusta la app para que siempre se lea.")
    }
}

@Composable
private fun Samples(palettes: List<AppPalette>, s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val dark = isDark(s.theme)
    val context = LocalContext.current
    SwatchGrid(palettes, s.palette, { it.label }, { p -> set { it.copy(palette = p) } }, height = 44.dp) { p ->
        val colors = remember(p, dark, s.customMain, s.customAccent) { colorSchemeFor(context, s.copy(palette = p), dark) }
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.55f).fillMaxHeight().background(colors.primary))
            Box(Modifier.weight(0.45f).fillMaxHeight().background(colors.secondaryContainer))
        }
    }
}

@Composable
internal fun Subtitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
    )
}

/** Muestras en filas de tres; la elegida lleva borde. */
@Composable
internal fun <T> SwatchGrid(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    height: Dp,
    enabled: Boolean = true,
    sample: @Composable BoxScope.(T) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { o ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(colors.surfaceContainerHigh)
                            .border(3.dp, if (o == selected) colors.primary else Color.Transparent, shape)
                            .selectable(o == selected, enabled, Role.RadioButton) { onSelect(o) }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) { sample(o) }
                        Text(
                            label(o),
                            fontSize = 14.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Edita dos colores con los mismos controles; arriba se elige cuál. */
@Composable
internal fun TwoToneEditor(
    first: Pair<String, Tone>,
    second: Pair<String, Tone>,
    onFirst: (Tone) -> Unit,
    onSecond: (Tone) -> Unit,
    /** En las paletas la claridad la decide la app; en el logo, el usuario. */
    withLight: Boolean = false,
) {
    var editingSecond by remember { mutableStateOf(false) }
    ButtonGroup(
        listOf(
            GroupButton(first.first, !editingSecond, { editingSecond = false }),
            GroupButton(second.first, editingSecond, { editingSecond = true }),
        ),
        Modifier.padding(top = 12.dp),
    )
    val tone = if (editingSecond) second.second else first.second
    val change = if (editingSecond) onSecond else onFirst
    val light = if (withLight) tone.light else 0.7f
    ToneSlider("Tono", tone.hue, 360f, (0..12).map { Tone(it * 30f, 0.6f, 0.7f).toColor() }) { change(tone.copy(hue = it)) }
    ToneSlider("Viveza", tone.vivid, 1f, (0..4).map { Tone(tone.hue, it / 4f, light).toColor() }) {
        change(tone.copy(vivid = it))
    }
    if (withLight) {
        ToneSlider("Claridad", tone.light, 1f, (0..8).map { Tone(tone.hue, tone.vivid, it / 8f).toColor() }) {
            change(tone.copy(light = it))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToneSlider(label: String, value: Float, max: Float, track: List<Color>, onChange: (Float) -> Unit) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = 0f..max,
        modifier = Modifier.semantics { contentDescription = label },
        track = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(Brush.horizontalGradient(track), CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
        },
    )
}

internal val AppPalette.label get() = when (this) {
    AppPalette.FOREST -> "Bosque"
    AppPalette.CORAL -> "Coral"
    AppPalette.OCEAN -> "Océano"
    AppPalette.INDIGO -> "Índigo"
    AppPalette.PLUM -> "Ciruela"
    AppPalette.GRAPHITE -> "Grafito"
    AppPalette.FOREST_ORANGE -> "Bosque y naranjo"
    AppPalette.OCEAN_CORAL -> "Océano y coral"
    AppPalette.INDIGO_AMBER -> "Índigo y ámbar"
    AppPalette.PLUM_MINT -> "Ciruela y menta"
    AppPalette.WINE_GOLD -> "Vino y dorado"
    AppPalette.GRAPHITE_TURQUOISE -> "Grafito y turquesa"
    AppPalette.WALLPAPER -> "Fondo de pantalla"
    AppPalette.CUSTOM -> "Tus colores"
}
