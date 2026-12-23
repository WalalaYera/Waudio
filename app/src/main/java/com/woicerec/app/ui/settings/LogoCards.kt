package com.woicerec.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.audio.RecState
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.Tone
import com.woicerec.app.logo.LogoIcon
import com.woicerec.app.logo.LogoShortcut
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.ui.LogoMark
import com.woicerec.app.ui.theme.toColor
import com.woicerec.app.ui.theme.toTone

/** Ícono de la app: uno de los que vienen incluidos. */
@Composable
internal fun LogoIconCard() {
    val context = LocalContext.current
    val app = context.applicationContext as WoiceRecApp
    val recording by app.container.session.ui.collectAsStateWithLifecycle()
    val idle = recording.state == RecState.IDLE
    var current by remember { mutableStateOf(LogoIcon.current(context)) }
    CardTitle("Ícono de la app")
    Column(Modifier.padding(top = 12.dp)) {
        SwatchGrid(
            LogoIcon.entries, current, { it.label },
            onSelect = {
                runCatching { LogoIcon.apply(context, it) }.onFailure {
                    Toast.makeText(context, "No se pudo cambiar el ícono", Toast.LENGTH_LONG).show()
                }
                current = LogoIcon.current(context)
            },
            height = 84.dp,
            // Algunos teléfonos cierran la app al cambiarlo, y se cortaría la grabación.
            enabled = idle,
        ) { LogoMark(colorResource(it.back), colorResource(it.string), 72.dp) }
    }
    Note(
        if (idle) {
            "Puede tardar unos segundos en verse. Según el teléfono, quizá tengas que volver a poner la app en la pantalla de inicio."
        } else {
            "Termina la grabación para cambiar el ícono."
        },
    )
}

/** Logo con colores libres, para un acceso en la pantalla de inicio. */
@Composable
internal fun LogoCustomCard(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    // Copias locales: guardar toma un instante y los controles no deben saltar mientras se arrastran.
    var back by remember { mutableStateOf(s.logoBack) }
    var string by remember { mutableStateOf(s.logoString) }
    fun change(newBack: Tone, newString: Tone) {
        back = newBack
        string = newString
        set { it.copy(logoBack = newBack, logoString = newString) }
    }
    CardTitle("Tus colores")
    Note("Android no permite un ícono de cualquier color, pero sí un acceso a Waudio en la pantalla de inicio con el logo que hagas aquí.")
    Column(
        Modifier.fillMaxWidth().padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { LogoMark(back.toColor(), string.toColor(), 128.dp) }
    TwoToneEditor(
        "Fondo" to back,
        "Cuerda" to string,
        onFirst = { change(it, string) },
        onSecond = { change(back, it) },
        withLight = true,
    )
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BouncyButton(
            { change(scheme.surfaceContainerHigh.toTone(), scheme.secondary.toTone()) },
            Modifier.fillMaxWidth(),
        ) { ButtonText("Usar los colores de la app") }
        BouncyButton(
            {
                val result = runCatching { LogoShortcut.put(context, back.toColor().toArgb(), string.toColor().toArgb()) }
                val message = when (result.getOrDefault(LogoShortcut.Result.UNSUPPORTED)) {
                    LogoShortcut.Result.REQUESTED -> null
                    LogoShortcut.Result.UPDATED -> "Colores del acceso actualizados"
                    LogoShortcut.Result.UNSUPPORTED -> "Tu pantalla de inicio no permite agregar accesos"
                }
                if (message != null) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            },
            Modifier.fillMaxWidth(),
            container = scheme.primary,
            content = scheme.onPrimary,
        ) { ButtonText("Poner en la pantalla de inicio") }
    }
}
