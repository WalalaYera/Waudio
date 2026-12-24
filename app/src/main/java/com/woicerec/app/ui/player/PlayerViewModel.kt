package com.woicerec.app.ui.player

import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.CoroutineStart
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.woicerec.app.audio.NowPlaying
import com.woicerec.app.audio.PlaybackService
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.NoiseLevel
import com.woicerec.app.data.RecordingWithSegments
import com.woicerec.app.data.SegmentKind
import com.woicerec.app.export.ExportFormat
import com.woicerec.app.export.TranscriptExport
import com.woicerec.app.ml.ModelManager
import com.woicerec.app.ml.ModelState
import com.woicerec.app.ui.app
import com.woicerec.app.ui.formatDate
import com.woicerec.app.WoiceRecApp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUi(
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val playing: Boolean = false,
    val speed: Float = 1f,
    /** Saltar los tramos sin voz al reproducir. */
    val voiceOnly: Boolean = false,
    /** Problema al reducir ruido, para mostrarlo en pantalla. */
    val noiseWarning: NoiseWarning? = null,
    /** El audio no se pudo reproducir: archivo dañado o que ya no está. */
    val failed: Boolean = false,
)

enum class NoiseWarning { FAILED, TOO_SLOW }

class PlayerViewModel(private val app: WoiceRecApp, private val id: Long, private val startMs: Long?) :
    ViewModel(), NowPlaying.Control {
    private val c = app.container
    private val player = c.audioPlayer()
    private var ticker: Job? = null
    /** Ya se reprodujo algo: los controles de fuera de la app se muestran. */
    private var shown = false
    /** La posición cambió desde la última vez que se guardó. */
    private var moved = false
    private var saving: Job? = null
    private val saveLock = Mutex()

    val recording: StateFlow<RecordingWithSegments?> =
        c.recordings.observe(id).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val settings: StateFlow<AppSettings> =
        c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    /** Estado del modelo de transcripción elegido en Ajustes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val modelState: StateFlow<ModelState> =
        c.settings.settings
            .flatMapLatest { c.models.state(ModelManager.forAsr(it.asrModel)) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, ModelState.Missing)

    private val _ui = MutableStateFlow(PlaybackUi())
    val ui: StateFlow<PlaybackUi> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val rec = recording.filterNotNull().first()
            _ui.update { it.copy(durationMs = rec.recording.durationMs) }
            player.load(
                rec.recording.filePath,
                onReady = { duration -> _ui.update { it.copy(durationMs = duration, failed = false) } },
                onStopped = { stopTicker(); _ui.update { it.copy(playing = false, positionMs = 0) }; publish() },
                onPlaying = ::onPlaying,
                onError = { _ui.update { it.copy(failed = true) } },
            )
            val at = (startMs ?: rec.recording.positionMs).coerceIn(0, rec.recording.durationMs)
            if (at > 0) {
                player.seekTo(at)
                _ui.update { it.copy(positionMs = at) }
            }
        }
        viewModelScope.launch { settings.collect { player.setNoise(it.noiseLevel, it.noiseModel) } }
    }

    fun togglePlay() = if (player.isPlaying) pause() else play()

    override fun play() = player.play()

    override fun pause() = player.pause()

    private fun onPlaying(playing: Boolean) {
        if (playing) startTicker() else stopTicker()
        _ui.update { it.copy(playing = playing, positionMs = player.positionMs) }
        if (playing) shown = true
        moved = true
        if (!playing) savePosition()
        publish()
        // Si Android no lo permite, el audio suena igual, solo que sin controles fuera de la app.
        if (playing) runCatching { PlaybackService.start(app) }
    }

    /** Actualiza los controles de fuera de la app, que aparecen con la primera reproducción. */
    private fun publish() {
        if (!shown) return
        val now = _ui.value
        c.nowPlaying.value = NowPlaying(
            title = recording.value?.recording?.title.orEmpty(),
            durationMs = now.durationMs,
            positionMs = now.positionMs,
            playing = now.playing,
            speed = now.speed,
            control = this,
        )
    }

    /** Guarda dónde quedó. Al terminar, la próxima vez empieza desde el principio. */
    private fun savePosition() {
        if (!moved) return
        moved = false
        val now = _ui.value
        val at = if (now.positionMs > now.durationMs - END_MS) 0 else now.positionMs
        // En el ámbito de la app, porque al salir esta pantalla ya no existe, y en orden.
        app.appScope.launch(start = CoroutineStart.UNDISPATCHED) { saveLock.withLock { c.recordings.setPosition(id, at) } }
    }

    private fun release() {
        savePosition()
        stopTicker()
        shown = false
        if (c.nowPlaying.value?.control === this) c.nowPlaying.value = null
        player.release()
    }

    override fun seekTo(ms: Long) {
        val clamped = ms.coerceIn(0, _ui.value.durationMs)
        player.seekTo(clamped)
        _ui.update { it.copy(positionMs = clamped) }
        publish()
        moved = true
        // Al arrastrar la línea de tiempo llegan muchos cambios seguidos.
        saving?.cancel()
        saving = viewModelScope.launch { delay(1_000); savePosition() }
    }

    override fun skip(deltaMs: Long) = seekTo(_ui.value.positionMs + deltaMs)

    fun cycleSpeed() {
        val next = SPEEDS[(SPEEDS.indexOf(_ui.value.speed) + 1) % SPEEDS.size]
        player.setSpeed(next)
        _ui.update { it.copy(speed = next, positionMs = player.positionMs) }
        publish()
    }

    fun rename(title: String) = viewModelScope.launch { c.recordings.rename(id, title) }

    /** Detiene la reproducción, manda la grabación a la papelera y avisa al terminar. */
    fun delete(onDone: () -> Unit) {
        release()
        viewModelScope.launch {
            c.recordings.moveToTrash(id)
            onDone()
        }
    }

    fun editPhrase(segmentId: Long, text: String) = viewModelScope.launch { c.recordings.editPhrase(id, segmentId, text) }

    /** Solo las frases, para copiar o compartir como texto. */
    fun plainText(): String = TranscriptExport.plainText(recording.value?.segments.orEmpty())

    /** Contenido del archivo a exportar. Espera a que la grabación esté cargada. */
    suspend fun export(format: ExportFormat, withTimes: Boolean): String {
        val rec = recording.filterNotNull().first()
        return TranscriptExport.render(
            format, rec.recording.title, formatDate(rec.recording.createdAt), rec.segments, withTimes,
        )
    }

    /** Transcribe de nuevo (o por primera vez). Corre en el ámbito de la app. */
    fun analyze() {
        app.appScope.launch { c.pipeline.analyze(id, settings.value) }
    }

    fun cancelAnalysis() = c.pipeline.cancel(id)

    fun toggleVoiceOnly() = _ui.update { it.copy(voiceOnly = !it.voiceOnly) }

    /** Apagada -> Suave -> Fuerte. Se guarda en ajustes para la próxima vez. */
    fun cycleNoise() = viewModelScope.launch {
        c.settings.update {
            val levels = NoiseLevel.entries
            it.copy(noiseLevel = levels[(it.noiseLevel.ordinal + 1) % levels.size])
        }
    }

    private fun startTicker() {
        stopTicker()
        ticker = viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                var pos = player.positionMs
                val real = pos
                if (_ui.value.voiceOnly) pos = skipNonSpeech(pos)
                _ui.update { it.copy(positionMs = pos, noiseWarning = noiseWarning(it.speed)) }
                if (pos != real) publish()
                // Cada pocos segundos, por si el sistema cierra la app.
                moved = true
                if (++ticks % 50 == 0) savePosition()
                delay(100)
            }
        }
    }

    private fun noiseWarning(speed: Float): NoiseWarning? = when {
        settings.value.noiseLevel == NoiseLevel.OFF -> null
        player.noiseFailed -> NoiseWarning.FAILED
        player.noiseLoad * speed > MAX_NOISE_LOAD -> NoiseWarning.TOO_SLOW
        else -> null
    }

    /** Si la posición cae en un tramo sin voz, salta al siguiente tramo con voz. */
    private fun skipNonSpeech(pos: Long): Long {
        val speech = recording.value?.segments?.filter { it.kind == SegmentKind.SPEECH } ?: return pos
        if (speech.isEmpty() || speech.any { pos in it.startMs until it.endMs }) return pos
        val next = speech.firstOrNull { it.startMs > pos } ?: return pos
        player.seekTo(next.startMs)
        return next.startMs
    }

    private fun stopTicker() { ticker?.cancel(); ticker = null }

    override fun onCleared() = release()

    companion object {
        /** Sobre esto el audio empieza a cortarse, porque decodificar también toma tiempo. */
        const val MAX_NOISE_LOAD = 0.85f
        /** A menos de esto del final se da por terminada. */
        const val END_MS = 3_000L
        val SPEEDS = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)
        fun factory(id: Long, startMs: Long?): ViewModelProvider.Factory = viewModelFactory {
            initializer { PlayerViewModel(app(), id, startMs) }
        }
    }
}
