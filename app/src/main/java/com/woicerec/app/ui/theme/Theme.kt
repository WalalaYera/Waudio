package com.woicerec.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.woicerec.app.data.ThemeMode
import com.woicerec.app.data.TranscriptFont

private val Light = lightColorScheme(primary = Color(0xFF3949AB), secondary = Color(0xFF00897B))
private val Dark = darkColorScheme(primary = Color(0xFF9FA8DA), secondary = Color(0xFF80CBC4))

/** Color de los tramos con voz y sin voz en la línea de tiempo. */
val SpeechColor = Color(0xFF5C6BC0)
val SoundColor = Color(0xFFFFA726)

@Composable
fun WoiceRecTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val ctx = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/** Fuente de la transcripción según ajustes. ROUNDED usa la sans del sistema hasta agregar una propia. */
fun TranscriptFont.toFamily(): FontFamily = when (this) {
    TranscriptFont.SANS -> FontFamily.SansSerif
    TranscriptFont.SERIF -> FontFamily.Serif
    TranscriptFont.MONO -> FontFamily.Monospace
    TranscriptFont.ROUNDED -> FontFamily.SansSerif
}
