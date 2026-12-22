package com.woicerec.app.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.woicerec.app.audio.AudioPlayer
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
)

class PlayerViewModel(private val app: WoiceRecApp, private val id: Long, private val startMs: Long) : ViewModel() {
    private val c = app.container
    private val player = AudioPlayer()
    private var ticker: Job? = null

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
            // Un archivo dañado no debe cerrar la app: el reproductor queda en cero.
            if (runCatching { player.load(rec.recording.filePath) }.isFailure) player.release()
            player.setOnCompletion { stopTicker(); _ui.update { it.copy(playing = false, positionMs = 0) } }
            _ui.update { it.copy(durationMs = player.durationMs) }
            if (startMs > 0) seekTo(startMs)
        }
    }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause(); stopTicker()
        } else {
            player.play(); startTicker()
        }
        _ui.update { it.copy(playing = player.isPlaying) }
    }

    fun seekTo(ms: Long) {
        val clamped = ms.coerceIn(0, _ui.value.durationMs)
        player.seekTo(clamped)
        _ui.update { it.copy(positionMs = clamped) }
    }

    fun skip(deltaMs: Long) = seekTo(_ui.value.positionMs + deltaMs)

    fun cycleSpeed() {
        val next = SPEEDS[(SPEEDS.indexOf(_ui.value.speed) + 1) % SPEEDS.size]
        player.setSpeed(next)
        _ui.update { it.copy(speed = next) }
    }

    fun rename(title: String) = viewModelScope.launch { c.recordings.rename(id, title) }

    /** Detiene la reproducción, borra audio y transcripción, y avisa al terminar. */
    fun delete(onDone: () -> Unit) {
        stopTicker()
        player.release()
        viewModelScope.launch {
            c.recordings.delete(id)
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

    fun toggleVoiceOnly() = _ui.update { it.copy(voiceOnly = !it.voiceOnly) }

    /** Apagada -> Suave -> Fuerte. Se guarda en ajustes para la próxima vez. */
    fun cycleNoise() = viewModelScope.launch {
        c.settings.update {
            val levels = NoiseLevel.entries
            it.copy(noiseLevel = levels[(it.noiseLevel.ordinal + 1) % levels.size])
        }
        // Pendiente: conectar c.noiseSuppressor a la cadena de audio (ver AudioPlayer).
    }

    private fun startTicker() {
        stopTicker()
        ticker = viewModelScope.launch {
            while (isActive) {
                var pos = player.positionMs
                if (_ui.value.voiceOnly) pos = skipNonSpeech(pos)
                _ui.update { it.copy(positionMs = pos) }
                delay(100)
            }
        }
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

    override fun onCleared() {
        stopTicker()
        player.release()
    }

    companion object {
        val SPEEDS = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)
        fun factory(id: Long, startMs: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer { PlayerViewModel(app(), id, startMs) }
        }
    }
}
