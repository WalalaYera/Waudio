package com.woicerec.app.ui.recorder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.data.AnalysisStatus
import com.woicerec.app.data.Recording
import com.woicerec.app.ui.app
import com.woicerec.app.ui.formatDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RecState { IDLE, RECORDING, PAUSED }

data class RecorderUi(
    val state: RecState = RecState.IDLE,
    val elapsedMs: Long = 0,
    /** Últimas amplitudes normalizadas (0..1) para dibujar la onda. */
    val levels: List<Float> = emptyList(),
    val error: String? = null,
)

class RecorderViewModel(private val app: WoiceRecApp) : ViewModel() {
    private val c = app.container
    private val _ui = MutableStateFlow(RecorderUi())
    val ui: StateFlow<RecorderUi> = _ui.asStateFlow()

    private var ticker: Job? = null
    private var startedAt = 0L
    private var accumulated = 0L

    fun start() = viewModelScope.launch {
        val quality = c.settings.settings.first().quality
        runCatching { c.recorder.start(quality) }
            .onFailure { e -> _ui.update { it.copy(error = e.message ?: "No se pudo grabar") }; return@launch }
        accumulated = 0
        startedAt = System.currentTimeMillis()
        _ui.value = RecorderUi(state = RecState.RECORDING)
        startTicker()
    }

    fun pause() {
        c.recorder.pause()
        accumulated += System.currentTimeMillis() - startedAt
        ticker?.cancel()
        _ui.update { it.copy(state = RecState.PAUSED, elapsedMs = accumulated) }
    }

    fun resume() {
        c.recorder.resume()
        startedAt = System.currentTimeMillis()
        _ui.update { it.copy(state = RecState.RECORDING) }
        startTicker()
    }

    /** Detiene, guarda en la biblioteca y lanza el análisis si está activado. */
    fun stop(onSaved: () -> Unit) {
        ticker?.cancel()
        val duration = _ui.value.elapsedMs
        val file = c.recorder.stop() ?: return
        _ui.value = RecorderUi()
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val id = c.recordings.add(
                Recording(
                    title = "Grabación ${formatDate(now)}",
                    filePath = file.absolutePath,
                    createdAt = now,
                    durationMs = duration,
                ),
            )
            val settings = c.settings.settings.first()
            if (settings.autoTranscribe) {
                // En el ámbito de la app: el análisis sigue aunque se cierre esta pantalla.
                app.appScope.launch { c.pipeline.analyze(id, settings) }
            } else {
                c.recordings.get(id)?.let { c.recordings.update(it.copy(status = AnalysisStatus.PENDING)) }
            }
            onSaved()
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                val level = (c.recorder.maxAmplitude() / 32767f).coerceIn(0f, 1f)
                _ui.update {
                    it.copy(
                        elapsedMs = accumulated + System.currentTimeMillis() - startedAt,
                        levels = (it.levels + level).takeLast(MAX_LEVELS),
                    )
                }
                delay(80)
            }
        }
    }

    override fun onCleared() {
        // Si se sale sin detener, no dejar el micrófono tomado.
        c.recorder.stop()
    }

    companion object {
        const val MAX_LEVELS = 60
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { RecorderViewModel(app()) }
        }
    }
}
