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
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.woicerec.app.AppActivity
import com.woicerec.app.R
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.logo.LogoShortcut
import com.woicerec.app.ui.theme.colorSchemeOutsideApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Mantiene la reproducción con la pantalla apagada o en otra app, y pone sus controles en las
 * notificaciones, la pantalla de bloqueo y los audífonos. El audio lo sigue manejando la pantalla
 * del reproductor; aquí solo se muestra [NowPlaying] y se le pasan las órdenes.
 */
class PlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container by lazy { (application as WoiceRecApp).container }
    private lateinit var session: MediaSession
    private var idle: Job? = null
    /** Portada con los colores de la app y los colores con que se hizo. */
    private var cover: Pair<Pair<Int, Int>, Bitmap>? = null

    private val control get() = container.nowPlaying.value?.control

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Reproducción", NotificationManager.IMPORTANCE_LOW),
        )
        session = MediaSession(this, "Waudio").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { control?.play() }
                override fun onPause() { control?.pause() }
                override fun onStop() { control?.pause() }
                override fun onSeekTo(pos: Long) { control?.seekTo(pos) }
                override fun onRewind() { control?.skip(-SKIP_MS) }
                override fun onFastForward() { control?.skip(SKIP_MS) }
                override fun onCustomAction(action: String, extras: Bundle?) = run(action)
            })
            setSessionActivity(AppActivity.openIntent(this@PlaybackService))
            isActive = true
        }
    }

    private var watching = false
    /** Ya se está cerrando: no volver a mostrar la notificación. */
    private var closed = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START) begin() else run(intent?.action)
        return START_NOT_STICKY
    }

    private fun begin() {
        val now = container.nowPlaying.value
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        try {
            now?.let(::publish)
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(now), type)
        } catch (e: Exception) {
            // El audio sigue mientras la app esté visible.
            Log.w("PlaybackService", "Sin controles fuera de la app", e)
            stopSelf()
            return
        }
        if (watching) return
        watching = true
        scope.launch {
            // Los ajustes también cuentan: ahí está la paleta.
            combine(container.nowPlaying, container.currentSettings) { playing, _ -> playing }.collect { playing ->
                if (playing == null) finish() else show(playing)
            }
        }
    }

    private fun run(action: String?) {
        when (action) {
            ACTION_TOGGLE -> if (container.nowPlaying.value?.playing == true) control?.pause() else control?.play()
            ACTION_BACK -> control?.skip(-SKIP_MS)
            ACTION_FORWARD -> control?.skip(SKIP_MS)
            ACTION_CLOSE -> {
                control?.pause()
                finish()
            }
        }
    }

    private fun show(now: NowPlaying) {
        if (closed) return
        publish(now)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(now))
        if (now.playing) {
            idle?.cancel()
            idle = null
        } else if (idle == null) {
            // En pausa se queda un rato, para poder seguir desde la notificación.
            idle = scope.launch {
                delay(MAX_PAUSE_MS)
                finish()
            }
        }
    }

    /** Lo que leen la pantalla de bloqueo, los audífonos y, desde Android 13, también la notificación. */
    private fun publish(now: NowPlaying) {
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, now.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.app_name))
                .putLong(MediaMetadata.METADATA_KEY_DURATION, now.durationMs)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover(colors()))
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_REWIND or PlaybackState.ACTION_FAST_FORWARD or
                        PlaybackState.ACTION_STOP,
                )
                // Android los pone a los lados del botón de pausa, en este orden.
                .addCustomAction(ACTION_BACK, "Retroceder 5 segundos", R.drawable.ic_replay5)
                .addCustomAction(ACTION_FORWARD, "Adelantar 5 segundos", R.drawable.ic_forward5)
                .setState(
                    if (now.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    now.positionMs, if (now.playing) now.speed else 0f, now.measuredAt,
                )
                .build(),
        )
    }

    private fun notification(now: NowPlaying?): Notification {
        val colors = colors()
        val playing = now?.playing == true
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_logo)
            .setContentTitle(now?.title)
            .setContentText(getString(R.string.app_name))
            .setLargeIcon(cover(colors))
            .setColor(colors.primaryContainer.toArgb())
            .setColorized(true)
            .setContentIntent(AppActivity.openIntent(this))
            .setDeleteIntent(action(ACTION_CLOSE))
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(button(R.drawable.ic_replay5, "Retroceder 5 segundos", ACTION_BACK))
            .addAction(button(if (playing) R.drawable.ic_pause else R.drawable.ic_play, if (playing) "Pausar" else "Reproducir", ACTION_TOGGLE))
            .addAction(button(R.drawable.ic_forward5, "Adelantar 5 segundos", ACTION_FORWARD))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun colors(): ColorScheme = colorSchemeOutsideApp(this, container.currentSettings.value)

    /** Android saca de la portada los colores del reproductor: por eso lleva los de la paleta. */
    private fun cover(colors: ColorScheme): Bitmap {
        val key = colors.primaryContainer.toArgb() to colors.secondary.toArgb()
        cover?.let { if (it.first == key) return it.second }
        return LogoShortcut.cover(this, key.first, key.second).also { cover = key to it }
    }

    private fun button(icon: Int, label: String, name: String) =
        Notification.Action.Builder(Icon.createWithResource(this, icon), label, action(name)).build()

    private fun action(name: String) = PendingIntent.getService(
        this, 0, Intent(this, PlaybackService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
    )

    /** Con el tema del sistema, los colores dependen del modo oscuro. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (watching) container.nowPlaying.value?.let(::show)
    }

    private fun finish() {
        closed = true
        running = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        session.release()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "playback"
        private const val NOTIFICATION_ID = 2
        const val SKIP_MS = 5_000L
        private const val MAX_PAUSE_MS = 10 * 60 * 1000L
        private const val ACTION_START = "com.woicerec.app.PLAYBACK"
        private const val ACTION_TOGGLE = "com.woicerec.app.PLAY_PAUSE"
        private const val ACTION_BACK = "com.woicerec.app.BACK_5"
        private const val ACTION_FORWARD = "com.woicerec.app.FORWARD_5"
        private const val ACTION_CLOSE = "com.woicerec.app.CLOSE_PLAYBACK"

        private var running = false

        /** Llamar al empezar a reproducir, con [NowPlaying] ya publicado. */
        fun start(context: Context) {
            // Si ya está andando se entera solo, y Android no deja iniciarlo de nuevo sin la app a la vista.
            if (running) return
            ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java).setAction(ACTION_START))
        }
    }
}
