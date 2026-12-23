package com.woicerec.app.audio

import android.os.SystemClock

/** Lo que se está reproduciendo, para mostrarlo y controlarlo fuera de la app. */
data class NowPlaying(
    val title: String,
    val durationMs: Long,
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float,
    val control: Control,
    /** Momento en que se midió [positionMs]: desde ahí Android calcula solo el avance. */
    val measuredAt: Long = SystemClock.elapsedRealtime(),
) {
    /** Usar desde el hilo principal. */
    interface Control {
        fun play()
        fun pause()
        fun seekTo(ms: Long)
        fun skip(deltaMs: Long)
    }
}
