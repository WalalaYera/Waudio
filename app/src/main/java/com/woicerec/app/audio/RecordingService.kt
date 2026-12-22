package com.woicerec.app.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.woicerec.app.R
import com.woicerec.app.WoiceRecApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano de micrófono: permite que la grabación siga con la pantalla
 * apagada o con otra app abierta. Su notificación deja pausar, marcar y detener.
 */
class RecordingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val session by lazy { (application as WoiceRecApp).container.session }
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
            session.ui.distinctUntilChangedBy { it.state to it.marks.size }.collect { ui ->
                if (ui.state != RecState.IDLE) {
                    active = true
                    manager.notify(NOTIFICATION_ID, notification(ui))
                } else if (active) {
                    active = false
                    finish()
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

    private fun notification(ui: RecorderUi): Notification {
        val paused = ui.state == RecState.PAUSED
        val open = packageManager.getLaunchIntentForPackage(packageName)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(if (paused) "Grabación en pausa" else "Grabando")
            .setContentText(
                when (ui.marks.size) {
                    0 -> "WoiceRec"
                    1 -> "1 marca"
                    else -> "${ui.marks.size} marcas"
                },
            )
            .setContentIntent(open?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(!paused)
            .setUsesChronometer(!paused)
            .setWhen(System.currentTimeMillis() - ui.elapsedMs)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                if (paused) R.drawable.ic_mic else R.drawable.ic_pause,
                if (paused) "Reanudar" else "Pausar",
                action(if (paused) ACTION_RESUME else ACTION_PAUSE),
            )
            .addAction(R.drawable.ic_flag, "Marcar", action(ACTION_MARK))
            .addAction(R.drawable.ic_stop, "Detener", action(ACTION_STOP))
            .build()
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
