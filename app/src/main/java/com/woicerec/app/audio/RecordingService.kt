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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.woicerec.app.AppActivity
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.theme.colorSchemeOutsideApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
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
            combine(changes, container.currentSettings) { _, _ -> session.ui.value }.collect { ui ->
                if (ui.state != RecState.IDLE) {
                    active = true
                    manager.notify(NOTIFICATION_ID, notification(ui))
                } else if (active) {
                    active = false
                    finish()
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
            ACTION_START -> begin()
            ACTION_PAUSE -> session.pause()
            ACTION_RESUME -> session.resume()
            ACTION_MARK -> session.addMark()
            ACTION_STOP -> session.stop()
        }
        if (intent?.action != ACTION_START && session.ui.value.state == RecState.IDLE) finish()
        return START_NOT_STICKY
    }

    private fun begin() {
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(session.ui.value), type)
        } catch (e: Exception) {
            session.fail("Android no permitió grabar en segundo plano.")
            finish()
            return
        }
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WoiceRec:grabacion")
                .apply { acquire(MAX_WAKE_MS) }
        }
        scope.launch { if (!session.start() && !active) finish() }
    }

    private fun finish() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // Con el id: si justo se pidió otra grabación, el servicio no se detiene.
        stopSelf(lastStartId)
    }

    override fun onDestroy() {
        session.stop()
        wakeLock?.let { if (it.isHeld) it.release() }
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(ui: RecorderUi): Notification = RecordingNotification.build(
        this, CHANNEL, ui, colorSchemeOutsideApp(this, container.currentSettings.value),
        RecordingNotification.Actions(
            toggle = action(if (ui.state == RecState.PAUSED) ACTION_RESUME else ACTION_PAUSE),
            mark = action(ACTION_MARK),
            stop = action(ACTION_STOP),
            open = AppActivity.openIntent(this),
        ),
    )

    /** Con el tema del sistema, los colores dependen del modo oscuro. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (active) getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(session.ui.value))
    }

    private fun action(name: String) = PendingIntent.getService(
        this, 0, Intent(this, RecordingService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val CHANNEL = "recording"
        private const val NOTIFICATION_ID = 1
        private const val MAX_WAKE_MS = 12 * 60 * 60 * 1000L
        private const val ACTION_START = "com.woicerec.app.START"
        private const val ACTION_PAUSE = "com.woicerec.app.PAUSE"
        private const val ACTION_RESUME = "com.woicerec.app.RESUME"
        private const val ACTION_MARK = "com.woicerec.app.MARK"
        private const val ACTION_STOP = "com.woicerec.app.STOP"

        /** Llamar con la app visible y el permiso de micrófono concedido. */
        fun start(context: Context) = ContextCompat.startForegroundService(
            context, Intent(context, RecordingService::class.java).setAction(ACTION_START),
        )
    }
}
