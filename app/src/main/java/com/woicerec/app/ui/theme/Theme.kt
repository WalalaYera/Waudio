package com.woicerec.app.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.woicerec.app.R
import com.woicerec.app.data.AppPalette
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.ThemeMode
import com.woicerec.app.data.TranscriptFont

/** Archivo expandida, con licencia SIL OFL (assets/licencias). Solo para títulos y el cronómetro. */
val TitleFont = FontFamily(Font(R.font.archivo_expanded, FontWeight.ExtraBold))

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

private val AppTypography = Typography().run {
    fun TextStyle.title() = copy(fontFamily = TitleFont, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.04).em)
    copy(
        displayLarge = displayLarge.title(),
        headlineMedium = headlineMedium.title(),
        headlineSmall = headlineSmall.title(),
    )
}

/** Los colores del fondo de pantalla existen desde Android 12. */
val hasWallpaperColors: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

fun colorSchemeFor(context: Context, s: AppSettings, dark: Boolean): ColorScheme = when {
    s.palette == AppPalette.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    s.palette == AppPalette.CUSTOM -> paletteScheme(s.customMain, s.customAccent, dark)
    else -> paletteScheme(s.palette, dark)
}

/** Los mismos colores de la app, para lo que se dibuja fuera de ella, como las notificaciones. */
fun colorSchemeOutsideApp(context: Context, s: AppSettings): ColorScheme {
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val dark = when (s.theme) {
        ThemeMode.SYSTEM -> night == Configuration.UI_MODE_NIGHT_YES
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val base = colorSchemeFor(context, s, dark)
    return if (dark && s.amoled) base.toAmoled() else base
}

@Composable
fun WoiceRecTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = isDark(settings.theme)
    val context = LocalContext.current
    // La configuración cambia, entre otras cosas, cuando cambia el fondo de pantalla.
    val configuration = LocalConfiguration.current
    val colors = remember(
        settings.palette, settings.customMain, settings.customAccent, settings.amoled, dark, configuration,
    ) {
        val base = colorSchemeFor(context, settings, dark)
        if (dark && settings.amoled) base.toAmoled() else base
    }
    MaterialTheme(colorScheme = colors, shapes = AppShapes, typography = AppTypography, content = content)
}

/** Fuente de la transcripción según ajustes. ROUNDED ya no se ofrece: equivale a la normal. */
fun TranscriptFont.toFamily(): FontFamily = when (this) {
    TranscriptFont.SANS, TranscriptFont.ROUNDED -> FontFamily.SansSerif
    TranscriptFont.SERIF -> FontFamily.Serif
    TranscriptFont.MONO -> FontFamily.Monospace
}
