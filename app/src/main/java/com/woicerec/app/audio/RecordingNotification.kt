package com.woicerec.app.audio

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.woicerec.app.R
import com.woicerec.app.ui.formatDuration

/**
 * Notificación de la grabación en curso. Dibuja su propia tarjeta y botones porque Android no deja
 * elegir los colores de los botones normales, y así sigue la paleta de la app.
 */
object RecordingNotification {
    class Actions(val toggle: PendingIntent, val mark: PendingIntent, val stop: PendingIntent, val open: PendingIntent)

    fun build(context: Context, channel: String, ui: RecorderUi, colors: ColorScheme, actions: Actions): Notification =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_mic)
            .setColor(colors.primary.toArgb())
            // Para relojes y lectores, que no muestran la vista propia.
            .setContentTitle(status(ui))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views(context, R.layout.notif_recording_small, ui, colors, actions))
            .setCustomBigContentView(views(context, R.layout.notif_recording, ui, colors, actions))
            .setContentIntent(actions.open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            // Permite pausar, marcar y detener con el teléfono bloqueado.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    /** Con la burbuja abierta y sin grabar. El micrófono no se usa hasta tocar Grabar. */
    fun ready(context: Context, channel: String, colors: ColorScheme, open: PendingIntent, close: PendingIntent): Notification =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_mic)
            .setColor(colors.primary.toArgb())
            .setContentTitle("Burbuja lista para grabar")
            .setContentText("No se está grabando.")
            .setContentIntent(open)
            .addAction(0, "Cerrar burbuja", close)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    private fun status(ui: RecorderUi): String {
        val state = when {
            ui.state == RecState.PAUSED -> "En pausa"
            ui.silenced -> "Sin sonido"
            else -> "Grabando"
        }
        return when (ui.marks.size) {
            0 -> state
            1 -> "$state · 1 marca"
            else -> "$state · ${ui.marks.size} marcas"
        }
    }

    internal fun views(context: Context, layout: Int, ui: RecorderUi, colors: ColorScheme, actions: Actions): RemoteViews {
        val small = layout == R.layout.notif_recording_small
        val paused = ui.state == RecState.PAUSED
        val ink = colors.onSurface.toArgb()
        return RemoteViews(context.packageName, layout).apply {
            setInt(R.id.card, "setColorFilter", colors.surfaceContainer.toArgb())
            setTextColor(R.id.time, ink)
            setChronometer(R.id.time, SystemClock.elapsedRealtime() - ui.elapsedMs, null, !paused)
            // Detenido, el cronómetro se recalcularía cada vez que Android redibuja la notificación.
            if (paused) setTextViewText(R.id.time, formatDuration(ui.elapsedMs))

            fun button(id: Int, back: Int, content: Int, accent: Boolean, action: PendingIntent) {
                setInt(back, "setColorFilter", (if (accent) colors.primary else colors.secondaryContainer).toArgb())
                val color = (if (accent) colors.onPrimary else colors.onSecondaryContainer).toArgb()
                if (small) setInt(content, "setColorFilter", color) else setTextColor(content, color)
                setOnClickPendingIntent(id, action)
            }
            button(R.id.toggle, R.id.toggle_back, if (small) R.id.toggle_icon else R.id.toggle_text, false, actions.toggle)
            button(R.id.mark, R.id.mark_back, if (small) R.id.mark_icon else R.id.mark_text, false, actions.mark)
            button(R.id.stop, R.id.stop_back, if (small) R.id.stop_icon else R.id.stop_text, true, actions.stop)

            val toggle = if (paused) "Reanudar" else "Pausar"
            setContentDescription(R.id.toggle, toggle)
            if (small) {
                setImageViewResource(R.id.toggle_icon, if (paused) R.drawable.ic_mic else R.drawable.ic_pause)
            } else {
                setTextViewText(R.id.toggle_text, toggle)
                setTextViewText(R.id.status, status(ui))
                setTextColor(R.id.status, ink)
            }
        }
    }
}
