package com.woicerec.app

import kotlinx.coroutines.launch
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import com.woicerec.app.ui.onboarding.OnboardingScreen
import com.woicerec.app.ui.Backdrop
import com.woicerec.app.ui.WoiceRecNavHost
import com.woicerec.app.ui.theme.WoiceRecTheme
import com.woicerec.app.ui.theme.isDark

/**
 * La única pantalla. El lanzador no la abre directo, sino por un alias del manifiesto, uno por cada
 * ícono (ver LogoIcon). ".MainActivity" es el alias original: así se llamaba esta clase.
 */
class AppActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Solo la primera vez: ni al girar la pantalla ni al volver desde Recientes.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) {
            (application as WoiceRecApp).container.importAudio(sharedAudio(intent))
        }
        val settingsFlow = (application as WoiceRecApp).container.settings.settings
        setContent {
            // null hasta leer los ajustes: así no aparece el tutorial un instante a quien ya lo vio.
            val settings by settingsFlow.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            val dark = isDark(s.theme)
            // Los íconos de las barras del sistema siguen el tema de la app, no el del teléfono.
            LaunchedEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            WoiceRecTheme(s) {
                Surface(Modifier.fillMaxSize()) {
                    if (s.onboardingDone) {
                        val app = application as WoiceRecApp
                        // También al volver a la app, que puede llevar días abierta.
                        LifecycleEventEffect(Lifecycle.Event.ON_START) {
                            app.appScope.launch { app.container.updater.checkDaily() }
                        }
                        Backdrop(s.backdrop, s.backdropStrength, s.backdropPhoto, Modifier.fillMaxSize())
                        WoiceRecNavHost()
                    } else {
                        OnboardingScreen()
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as WoiceRecApp).container.bubble.onAppVisible(true)
    }

    override fun onStop() {
        (application as WoiceRecApp).container.bubble.onAppVisible(false)
        super.onStop()
    }

    companion object {
        /** Vuelve a la app como estaba, desde una notificación. */
        fun openIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, AppActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Audios enviados desde el menú Compartir de otra app. */
    private fun sharedAudio(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND ->
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }
}
