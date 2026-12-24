package com.woicerec.app.audio

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import com.woicerec.app.data.NoiseLevel
import com.woicerec.app.data.NoiseModel
import com.woicerec.app.ml.NoiseSuppressor
import java.io.File

/**
 * Reproductor sobre Media3, que permite pasar el audio por [NoiseAudioProcessor] sin
 * modificar el archivo. Usar solo desde el hilo principal.
 */
@OptIn(UnstableApi::class)
class AudioPlayer(context: Context, createSuppressor: (NoiseModel) -> NoiseSuppressor) {

    private val noise = NoiseAudioProcessor(createSuppressor)
    private var onReady: (Long) -> Unit = {}
    private var onStopped: () -> Unit = {}
    private var onPlaying: (Boolean) -> Unit = {}
    private var onError: () -> Unit = {}
    private var player: ExoPlayer? = build(context)

    private fun build(context: Context): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(noise)).build()
        }
        // Sin esto, en algunos MP3 y AMR importados no se podría saltar a una frase.
        val extractors = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)
        val sources = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context), extractors)
        return ExoPlayer.Builder(context, renderers, sources).build().apply {
            // De un video importado solo se usa el audio.
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
            // Pausa si entra una llamada, suena otra app o se desconectan los audífonos.
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                true,
            )
            setHandleAudioBecomingNoisy(true)
            // Para seguir con la pantalla apagada.
            setWakeMode(C.WAKE_MODE_LOCAL)
            addListener(object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = onPlaying(playWhenReady)

                override fun onPlaybackStateChanged(state: Int) {
                    when (state) {
                        Player.STATE_READY -> if (duration != C.TIME_UNSET) onReady(duration)
                        Player.STATE_ENDED -> {
                            pause()
                            seekTo(0)
                            onStopped()
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.e("AudioPlayer", "Falló la reproducción", error)
                    pause()
                    onStopped()
                    onError()
                }
            })
        }
    }

    /**
     * [onReady] entrega la duración; [onStopped] avisa que terminó o que el archivo falló;
     * [onPlaying], que empezó o se pausó, también cuando lo decide Android, y [onError], que no se pudo leer.
     */
    fun load(
        path: String,
        onReady: (Long) -> Unit,
        onStopped: () -> Unit,
        onPlaying: (Boolean) -> Unit,
        onError: () -> Unit,
    ) {
        this.onError = onError
        this.onPlaying = onPlaying
        this.onReady = onReady
        this.onStopped = onStopped
        player?.run {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
            prepare()
        }
    }

    val positionMs: Long get() = player?.currentPosition ?: 0L
    val isPlaying: Boolean get() = player?.playWhenReady == true

    fun play() {
        val p = player ?: return
        // Después de un error hay que preparar de nuevo.
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        p.play()
    }

    fun pause() { player?.pause() }

    fun seekTo(ms: Long) { player?.seekTo(ms) }

    fun setSpeed(speed: Float) { player?.setPlaybackSpeed(speed) }

    /** Se puede cambiar mientras suena: se nota en menos de un segundo. */
    fun setNoise(level: NoiseLevel, model: NoiseModel) {
        noise.model = model
        noise.strength = level.strength
    }

    /** Fracción del tiempo real que usa el supresor. Con velocidad 2× el límite baja a la mitad. */
    val noiseLoad: Float get() = noise.load
    val noiseFailed: Boolean get() = noise.failed

    fun release() {
        player?.release()
        player = null
    }
}
