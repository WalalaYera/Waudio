package com.woicerec.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.woicerec.app.data.AppPalette
import com.woicerec.app.data.Tone
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** Color principal y secundario de cada paleta; null si es de un solo color. */
private val AppPalette.seeds: Pair<Tone, Tone?>
    get() = when (this) {
        AppPalette.FOREST, AppPalette.CUSTOM -> Tone(155f, 0.75f) to null
        // La del fondo de pantalla la entrega Android; esto es solo un respaldo.
        AppPalette.CORAL, AppPalette.WALLPAPER -> Tone(36f, 1f) to null
        AppPalette.OCEAN -> Tone(232f, 0.9f) to null
        AppPalette.INDIGO -> Tone(274f, 1f) to null
        AppPalette.PLUM -> Tone(338f, 0.95f) to null
        AppPalette.GRAPHITE -> Tone(260f, 0.06f) to null
        AppPalette.FOREST_ORANGE -> Tone(155f, 0.75f) to Tone(55f, 1f)
        AppPalette.OCEAN_CORAL -> Tone(232f, 0.9f) to Tone(30f, 1f)
        AppPalette.INDIGO_AMBER -> Tone(274f, 1f) to Tone(80f, 1f)
        AppPalette.PLUM_MINT -> Tone(338f, 0.95f) to Tone(170f, 0.8f)
        AppPalette.WINE_GOLD -> Tone(12f, 0.9f) to Tone(88f, 0.9f)
        AppPalette.GRAPHITE_TURQUOISE -> Tone(260f, 0.06f) to Tone(195f, 0.9f)
    }

val AppPalette.isTwoTone: Boolean get() = seeds.second != null

fun paletteScheme(palette: AppPalette, dark: Boolean): ColorScheme =
    palette.seeds.let { (main, accent) -> paletteScheme(main, accent, dark) }

/**
 * Esquema de color completo a partir de uno o dos colores. La luminosidad de cada rol es la misma
 * en todos, así el contraste no depende del color elegido (ver DesignTest).
 */
fun paletteScheme(main: Tone, accent: Tone?, dark: Boolean): ColorScheme {
    val one = oneColorScheme(main, dark)
    if (accent == null) return one
    fun a(l: Double, k: Double) = oklch(l, k * accent.vivid, accent.hue.toDouble())
    // El segundo color va más vivo que en las paletas de un color: si no, casi no se distingue.
    return if (dark) {
        one.copy(
            secondary = a(0.8, 0.135), onSecondary = a(0.24, 0.06),
            secondaryContainer = a(0.74, 0.145), onSecondaryContainer = a(0.22, 0.05),
            tertiary = a(0.8, 0.09), onTertiary = a(0.24, 0.06),
            tertiaryContainer = a(0.4, 0.06), onTertiaryContainer = a(0.94, 0.03),
        )
    } else {
        one.copy(
            secondary = a(0.56, 0.17), onSecondary = Color.White,
            secondaryContainer = a(0.8, 0.125), onSecondaryContainer = a(0.26, 0.06),
            tertiary = a(0.52, 0.12), onTertiary = Color.White,
            tertiaryContainer = a(0.84, 0.06), onTertiaryContainer = a(0.28, 0.08),
        )
    }
}

/** Color tal cual lo eligió el usuario, para muestras y para el logo. */
fun Tone.toColor(): Color = oklch(light.toDouble(), 0.25 * vivid, hue.toDouble())

/** Lo inverso de [Tone.toColor]. */
fun Color.toTone(): Tone {
    fun linear(v: Float) = if (v <= 0.04045f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    val (r, g, b) = listOf(linear(red), linear(green), linear(blue))
    val x = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val y = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val z = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    val light = 0.2104542553 * x + 0.7936177850 * y - 0.0040720468 * z
    val a = 1.9779984951 * x - 2.4285922050 * y + 0.4505937099 * z
    val o = 0.0259040371 * x + 0.7827717662 * y - 0.8086757660 * z
    val hue = (atan2(o, a) * 180 / PI + 360) % 360
    return Tone(hue.toFloat(), (hypot(a, o) / 0.25).toFloat().coerceIn(0f, 1f), light.toFloat().coerceIn(0f, 1f))
}

private fun oneColorScheme(main: Tone, dark: Boolean): ColorScheme {
    fun c(l: Double, k: Double) = oklch(l, k * main.vivid, main.hue.toDouble())
    return if (dark) {
        val page = c(0.19, 0.025)
        val card = c(0.25, 0.032)
        val high = c(0.31, 0.04)
        val ink = c(0.95, 0.012)
        val muted = c(0.78, 0.03)
        darkColorScheme(
            primary = c(0.8, 0.125), onPrimary = c(0.24, 0.06),
            primaryContainer = c(0.4, 0.085), onPrimaryContainer = c(0.94, 0.03),
            secondary = c(0.8, 0.125), onSecondary = c(0.24, 0.06),
            secondaryContainer = c(0.4, 0.085), onSecondaryContainer = c(0.94, 0.03),
            tertiary = c(0.8, 0.09), onTertiary = c(0.24, 0.06),
            tertiaryContainer = c(0.4, 0.06), onTertiaryContainer = c(0.94, 0.03),
            background = page, onBackground = ink, surface = page, onSurface = ink,
            surfaceVariant = high, onSurfaceVariant = muted, surfaceTint = c(0.8, 0.125),
            surfaceDim = page, surfaceBright = high,
            surfaceContainerLowest = page, surfaceContainerLow = card, surfaceContainer = card,
            surfaceContainerHigh = high, surfaceContainerHighest = high,
            outline = c(0.62, 0.04), outlineVariant = c(0.45, 0.04),
            inverseSurface = ink, inverseOnSurface = page, inversePrimary = c(0.52, 0.17),
        )
    } else {
        val page = c(0.972, 0.013)
        val card = c(0.93, 0.034)
        val high = c(0.9, 0.046)
        val ink = c(0.25, 0.045)
        val muted = c(0.44, 0.045)
        lightColorScheme(
            primary = c(0.52, 0.17), onPrimary = Color.White,
            primaryContainer = c(0.84, 0.085), onPrimaryContainer = c(0.28, 0.08),
            secondary = c(0.52, 0.17), onSecondary = Color.White,
            secondaryContainer = c(0.84, 0.085), onSecondaryContainer = c(0.28, 0.08),
            tertiary = c(0.52, 0.12), onTertiary = Color.White,
            tertiaryContainer = c(0.84, 0.06), onTertiaryContainer = c(0.28, 0.08),
            background = page, onBackground = ink, surface = page, onSurface = ink,
            surfaceVariant = high, onSurfaceVariant = muted, surfaceTint = c(0.52, 0.17),
            surfaceDim = high, surfaceBright = page,
            surfaceContainerLowest = page, surfaceContainerLow = card, surfaceContainer = card,
            surfaceContainerHigh = high, surfaceContainerHighest = high,
            outline = c(0.55, 0.05), outlineVariant = c(0.76, 0.05),
            inverseSurface = ink, inverseOnSurface = page, inversePrimary = c(0.8, 0.125),
        )
    }
}

/** Fondo negro puro; las tarjetas se oscurecen, pero siguen distinguiéndose del fondo. */
fun ColorScheme.toAmoled(): ColorScheme {
    fun Color.darker(k: Float) = Color(red * k, green * k, blue * k)
    return copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = surfaceContainerLow.darker(0.6f),
        surfaceContainer = surfaceContainer.darker(0.6f),
        surfaceContainerHigh = surfaceContainerHigh.darker(0.75f),
        surfaceContainerHighest = surfaceContainerHighest.darker(0.75f),
        surfaceVariant = surfaceVariant.darker(0.75f),
    )
}

/** OKLCH a sRGB. Si el color no existe en pantalla, baja la viveza hasta que exista. */
internal fun oklch(l: Double, chroma: Double, hueDegrees: Double): Color {
    val h = hueDegrees * PI / 180
    var c = chroma
    while (true) {
        val rgb = oklabToLinear(l, c * cos(h), c * sin(h))
        if (c <= 0.0 || rgb.all { it in -0.0005..1.0005 }) {
            val (r, g, b) = rgb.map { gamma(it.coerceIn(0.0, 1.0)).toFloat().coerceIn(0f, 1f) }
            return Color(r, g, b)
        }
        c -= 0.002
    }
}

private fun oklabToLinear(l: Double, a: Double, b: Double): List<Double> {
    val x = (l + 0.3963377774 * a + 0.2158037573 * b).pow(3)
    val y = (l - 0.1055613458 * a - 0.0638541728 * b).pow(3)
    val z = (l - 0.0894841775 * a - 1.2914855480 * b).pow(3)
    return listOf(
        4.0767416621 * x - 3.3077115913 * y + 0.2309699292 * z,
        -1.2684380046 * x + 2.6097574011 * y - 0.3413193965 * z,
        -0.0041960863 * x - 0.7034186147 * y + 1.7076147010 * z,
    )
}

private fun gamma(v: Double) = if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1 / 2.4) - 0.055
