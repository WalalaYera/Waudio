package com.woicerec.app.ui.recorder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.audio.RecordingService
import com.woicerec.app.audio.RecordingSession
import com.woicerec.app.data.AppSettings
import com.woicerec.app.ui.app
import kotlinx.coroutines.launch

/** La grabación vive en [com.woicerec.app.audio.RecordingSession]; salir de la pantalla no la detiene. */
class RecorderViewModel(private val app: WoiceRecApp) : ViewModel() {
    private val session = app.container.session
    val ui = session.ui
    val saved = session.saved
    val settings = app.container.settings.settings

    val askedNotifications: Boolean get() = app.container.currentSettings.value.askedNotifications

    fun markNotificationsAsked() {
        app.appScope.launch { app.container.settings.update { it.copy(askedNotifications = true) } }
    }

    /** Si se oye voz ahora; ver [com.woicerec.app.audio.VoiceMonitor]. */
    fun voice() = app.container.voiceMonitor.voice()

    /** Si la burbuja quedó abierta desde esta pantalla. */
    val bubbleOpen = app.container.bubble.open

    fun openBubble() {
        runCatching { RecordingService.openBubble(app) }
            .onFailure { session.fail("Android no permitió abrir la burbuja.") }
    }

    fun closeBubble() = RecordingService.closeBubble(app)

    fun start() {
        // Android la rechaza si la app dejó de estar visible justo al tocar el botón.
        runCatching { RecordingService.start(app) }
            .onFailure { session.fail("Android no permitió empezar a grabar.") }
    }

    /** Minutos que caben en el espacio libre con el formato y la calidad elegidos. */
    fun minutesLeft(s: AppSettings) =
        RecordingSession.minutesLeft(app.container.freeSpace(), s.quality.bytesPerSecond(s.format))

    fun pause() = session.pause()
    fun resume() = session.resume()
    fun mark() = session.addMark()
    fun stop() = session.stop()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { RecorderViewModel(app()) }
        }
    }
}
