package com.woicerec.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.woicerec.app.data.AppPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Tono y viveza de cada paleta en OKLCH. La del fondo de pantalla la entrega Android. */
private val AppPalette.seed: Pair<Double, Double>
    get() = when (this) {
        AppPalette.CORAL, AppPalette.WALLPAPER -> 36.0 to 1.0
        AppPalette.FOREST -> 155.0 to 0.75
        AppPalette.OCEAN -> 232.0 to 0.9
        AppPalette.INDIGO -> 274.0 to 1.0
        AppPalette.PLUM -> 338.0 to 0.95
        AppPalette.GRAPHITE -> 260.0 to 0.06
    }

/**
 * Esquema de color completo a partir de una paleta. La luminosidad de cada rol es la misma
 * en todas, así el contraste no depende del color elegido (ver PaletteTest).
 */
fun paletteScheme(palette: AppPalette, dark: Boolean): ColorScheme {
    val (hue, chroma) = palette.seed
    fun c(l: Double, k: Double) = oklch(l, k * chroma, hue)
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
