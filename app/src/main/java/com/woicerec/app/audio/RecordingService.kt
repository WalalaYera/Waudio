package com.woicerec.app.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.woicerec.app.AppActivity
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.bubble.BubbleActions
import com.woicerec.app.bubble.BubbleLook
import com.woicerec.app.bubble.BubblePill
import com.woicerec.app.bubble.BubbleState
import com.woicerec.app.bubble.BubbleWindow
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.theme.WoiceRecTheme
import com.woicerec.app.ui.theme.colorSchemeOutsideApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano de micrófono: permite que la grabación siga con la pantalla
 * apagada o con otra app abierta. Su notificación deja pausar, marcar y detener.
 */
class RecordingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container by lazy { (application as WoiceRecApp).container }
    private val session by lazy { container.session }
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastStartId = 0
    private var active = false
    /** Entre que se pide grabar y el micrófono responde. */
    private var starting = false
    /** Se está grabando o mostrando "Guardada". */
    private val busy = MutableStateFlow(false)
    private val bubble by lazy { container.bubble }
    private val window by lazy {
        BubbleWindow(
            context = this,
            state = bubble,
            onDismiss = ::closeBubble,
            content = { inner ->
                val settings by container.currentSettings.collectAsState()
                WoiceRecTheme(settings, inner)
            },
            pill = { look, opening ->
                val ui by session.ui.collectAsState()
                BubblePill(ui, look, opening, bubble, bubbleActions)
            },
        )
    }
    private val bubbleActions = BubbleActions(
        // El servicio ya está en primer plano: no se vuelve a pedir, porque ahora la app no está visible.
        record = { begin() },
        pause = { session.pause() },
        resume = { session.resume() },
        mark = { session.addMark() },
        stop = { session.stop() },
        close = { closeBubble() },
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Grabación en curso", NotificationManager.IMPORTANCE_LOW),
        )
        scope.launch {
            val changes = session.ui.distinctUntilChangedBy { Triple(it.state, it.marks.size, it.silenced) }
            // Los ajustes también cuentan: ahí está la paleta.
            combine(changes, container.currentSettings, bubble.open) { _, _, _ -> session.ui.value }.collectLatest { ui ->
                if (ui.state != RecState.IDLE) {
                    active = true
                    busy.value = true
                    manager.notify(NOTIFICATION_ID, notification(ui))
                    return@collectLatest
                }
                if (active) {
                    active = false
                    releaseWakeLock()
                    if (bubble.hidden.value) {
                        // Se quitó mientras se grababa: no vuelve sola al terminar.
                        busy.value = false
                        bubble.open.value = false
                        bubble.hidden.value = false
                    } else if (window.isShowing && ui.error == null) {
                        try {
                            bubble.saved.value = true
                            delay(SAVED_MS)
                        } finally {
                            bubble.saved.value = false
                        }
                    }
                }
                busy.value = false
                settle()
            }
        }
        scope.launch {
            combine(bubble.open, bubble.hidden, bubble.appVisible, busy, container.currentSettings) { _, _, _, _, settings ->
                // Con los valores de ahora: si cambian varios juntos, no parpadea por uno a medio camino.
                BubbleState.visible(
                    bubble.open.value, bubble.hidden.value, bubble.appVisible.value, busy.value, settings.bubbleOnLeave,
                )
            }.distinctUntilChanged().collect { visible -> if (visible) window.show() else window.hide() }
        }
        scope.launch {
            val recording = session.ui.map { it.state != RecState.IDLE }.distinctUntilChanged()
                .onEach { if (it) bubble.collapsed.value = false }
            combine(recording, bubble.saved, bubble.collapsed, busy) { _, _, _, _ ->
                BubbleState.look(session.ui.value.state != RecState.IDLE, bubble.saved.value, bubble.collapsed.value)
                    // Recién detenida y todavía sin "Guardada": espera, o "Grabar" parpadearía entre medio.
                    .takeUnless { it == BubbleLook.READY && busy.value }
            }.filterNotNull().distinctUntilChanged().collect(window::look)
        }
        scope.launch {
            // Con otra app en pantalla, el motivo escrito en Grabar no se vería.
            session.ui.map { it.error }.distinctUntilChanged().collect { error ->
                if (error != null && !bubble.appVisible.value) {
                    RecordingAlert.show(this@RecordingService, "Problema con la grabación", error)
                }
            }
        }
        scope.launch {
            var silenced = false
            session.ui.collect { ui ->
                if (ui.silenced == silenced) return@collect
                silenced = ui.silenced
                if (silenced) {
                    RecordingAlert.show(
                        this@RecordingService, "No se está grabando sonido",
                        "Otra app usa el micrófono o está bloqueado. La grabación sigue, pero en silencio.",
                    )
                } else if (ui.state == RecState.RECORDING) {
                    RecordingAlert.show(
                        this@RecordingService, "El micrófono volvió",
                        "La grabación tiene ${formatDuration(ui.silencedMs)} en silencio.",
                    )
                } else {
                    RecordingAlert.cancel(this@RecordingService)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_START -> if (foreground()) begin()
            ACTION_BUBBLE -> {
                bubble.open.value = true
                foreground()
            }
            ACTION_CLOSE_BUBBLE -> closeBubble()
            ACTION_PAUSE -> session.pause()
            ACTION_RESUME -> session.resume()
            ACTION_MARK -> session.addMark()
            ACTION_STOP -> session.stop()
        }
        if (intent?.action != ACTION_START) settle()
        return START_NOT_STICKY
    }

    /**
     * Pasa a primer plano. Hacerlo con la app visible es lo que después permite empezar a grabar desde
     * la burbuja con otra app en pantalla: Android no deja abrir el micrófono de otra forma.
     */
    private fun foreground(): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(session.ui.value), type)
        true
    } catch (e: Exception) {
        session.fail("Android no permitió grabar en segundo plano.")
        bubble.open.value = false
        finish()
        false
    }

    private fun begin() {
        if (starting) return
        starting = true
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WoiceRec:grabacion")
                .apply { acquire(MAX_WAKE_MS) }
        }
        scope.launch {
            session.start()
            starting = false
            settle()
        }
    }

    /** Sin nada que grabar, el servicio sigue solo si la burbuja está abierta. */
    private fun settle() {
        // Con lastStartId en 0 el servicio recién se crea y todavía no sabe para qué.
        if (lastStartId == 0 || starting || bubble.saved.value || session.ui.value.state != RecState.IDLE) return
        if (bubble.open.value) {
            releaseWakeLock()
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(session.ui.value))
        } else {
            finish()
        }
    }

    /** Quita la burbuja. Si se está grabando, la grabación sigue en la notificación. */
    private fun closeBubble() {
        if (session.ui.value.state == RecState.IDLE) bubble.open.value = false else bubble.hidden.value = true
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun finish() {
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // Con el id: si justo se pidió otra grabación, el servicio no se detiene.
        stopSelf(lastStartId)
    }

    override fun onDestroy() {
        session.stop()
        window.hide()
        bubble.open.value = false
        bubble.saved.value = false
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(ui: RecorderUi): Notification {
        val colors = colorSchemeOutsideApp(this, container.currentSettings.value)
        if (ui.state == RecState.IDLE && bubble.open.value) {
            return RecordingNotification.ready(this, CHANNEL, colors, AppActivity.openIntent(this), action(ACTION_CLOSE_BUBBLE))
        }
        return RecordingNotification.build(this, CHANNEL, ui, colors, actions(ui))
    }

    private fun actions(ui: RecorderUi) = RecordingNotification.Actions(
        toggle = action(if (ui.state == RecState.PAUSED) ACTION_RESUME else ACTION_PAUSE),
        mark = action(ACTION_MARK),
        stop = action(ACTION_STOP),
        open = AppActivity.openIntent(this),
    )

    /** Con el tema del sistema, los colores dependen del modo oscuro. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (active || bubble.open.value) getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(session.ui.value))
    }

    private fun action(name: String) = PendingIntent.getService(
        this, 0, Intent(this, RecordingService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val CHANNEL = "recording"
        private const val NOTIFICATION_ID = 1
        private const val MAX_WAKE_MS = 12 * 60 * 60 * 1000L
        private const val ACTION_START = "com.woicerec.app.START"
        private const val SAVED_MS = 1_600L
        private const val ACTION_BUBBLE = "com.woicerec.app.BUBBLE"
        private const val ACTION_CLOSE_BUBBLE = "com.woicerec.app.CLOSE_BUBBLE"
        private const val ACTION_PAUSE = "com.woicerec.app.PAUSE"
        private const val ACTION_RESUME = "com.woicerec.app.RESUME"
        private const val ACTION_MARK = "com.woicerec.app.MARK"
        private const val ACTION_STOP = "com.woicerec.app.STOP"

        /** Llamar con la app visible y el permiso de micrófono concedido. */
        fun start(context: Context) = ContextCompat.startForegroundService(
            context, Intent(context, RecordingService::class.java).setAction(ACTION_START),
        )

        /** Abre la burbuja lista para grabar. Llamar en las mismas condiciones que [start]. */
        fun openBubble(context: Context) = ContextCompat.startForegroundService(
            context, Intent(context, RecordingService::class.java).setAction(ACTION_BUBBLE),
        )

        /** Llamar con la app visible. */
        fun closeBubble(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_CLOSE_BUBBLE))
        }
    }
}
