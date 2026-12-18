package com.woicerec.app.audio

import android.media.MediaPlayer
import android.media.PlaybackParams

/**
 * Reproductor simple sobre MediaPlayer.
 *
 * Pendiente: la supresión de ruido al reproducir necesita decodificar a PCM y
 * pasar los cuadros por [com.woicerec.app.ml.NoiseSuppressor] (AudioTrack o
 * un AudioProcessor de Media3/ExoPlayer). MediaPlayer no permite procesar el audio.
 */
class AudioPlayer {

    private var player: MediaPlayer? = null

    fun load(path: String) {
        release()
        player = MediaPlayer().apply {
            setDataSource(path)
            prepare()
        }
    }

    val durationMs: Long get() = player?.duration?.toLong() ?: 0L
    val positionMs: Long get() = player?.currentPosition?.toLong() ?: 0L
    val isPlaying: Boolean get() = player?.isPlaying == true

    fun play() = player?.start()

    fun pause() = player?.pause()

    fun seekTo(ms: Long) = player?.seekTo(ms.toInt())

    fun setSpeed(speed: Float) {
        val p = player ?: return
        val wasPlaying = p.isPlaying
        p.playbackParams = PlaybackParams().setSpeed(speed)
        // Cambiar la velocidad arranca la reproducción; respetar el estado previo.
        if (!wasPlaying) p.pause()
    }

    fun setOnCompletion(block: () -> Unit) {
        player?.setOnCompletionListener { block() }
    }

    fun release() {
        player?.release()
        player = null
    }
}
