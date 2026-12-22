package com.woicerec.app.audio

import android.os.SystemClock
import com.woicerec.app.data.AppSettings
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RecState { IDLE, RECORDING, PAUSED }

data class RecorderUi(
    val state: RecState = RecState.IDLE,
    val elapsedMs: Long = 0,
    /** Últimas amplitudes normalizadas (0..1) para dibujar la onda. */
    val levels: List<Float> = emptyList(),
    /** Momentos marcados durante la grabación. */
    val marks: List<Long> = emptyList(),
    val error: String? = null,
)

/**
 * La grabación en curso. Vive en la app y no en la pantalla, para que siga al
 * bloquear el teléfono o cambiar de app; [RecordingService] mantiene vivo el proceso.
 * Todo corre en el hilo principal, porque MediaRecorder no admite varios hilos.
 */
class RecordingSession(
    private val recorder: AudioRecorder,
    private val settings: suspend () -> AppSettings,
    /** Guarda la grabación y devuelve su id. */
    private val save: suspend (file: File, durationMs: Long, marks: List<Long>) -> Long,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _ui = MutableStateFlow(RecorderUi())
    val ui: StateFlow<RecorderUi> = _ui.asStateFlow()

    private val _saved = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    /** Avisa el id de cada grabación guardada. */
    val saved: SharedFlow<Long> = _saved.asSharedFlow()

    private var ticker: Job? = null
    private var startedAt = 0L
    private var accumulated = 0L
    /** Evita dobles toques mientras empieza o termina. */
    private var busy = false

    /** Devuelve false si no se pudo empezar; el motivo queda en [RecorderUi.error]. */
    suspend fun start(): Boolean {
        // Un segundo toque mientras empieza no es un error: no debe detener el servicio.
        if (busy || _ui.value.state != RecState.IDLE) return true
        busy = true
        try {
            val s = settings()
            recorder.start(s.quality, s.format, onError = ::stop)
        } catch (e: Exception) {
            fail("No se pudo grabar. Revisa si otra app está usando el micrófono.")
            return false
        } finally {
            busy = false
        }
        accumulated = 0
        startedAt = SystemClock.elapsedRealtime()
        _ui.value = RecorderUi(state = RecState.RECORDING)
        startTicker()
        return true
    }

    fun pause() {
        if (busy || _ui.value.state != RecState.RECORDING) return
        recorder.pause()
        accumulated = elapsed()
        ticker?.cancel()
        _ui.update { it.copy(state = RecState.PAUSED, elapsedMs = accumulated) }
    }

    fun resume() {
        if (busy || _ui.value.state != RecState.PAUSED) return
        recorder.resume()
        startedAt = SystemClock.elapsedRealtime()
        _ui.update { it.copy(state = RecState.RECORDING) }
        startTicker()
    }

    fun addMark() {
        if (busy || _ui.value.state == RecState.IDLE) return
        val at = elapsed()
        _ui.update { if (at in it.marks) it else it.copy(marks = it.marks + at) }
    }

    /** Detiene y guarda. El estado vuelve a IDLE solo cuando ya quedó en la biblioteca. */
    fun stop() {
        if (busy || _ui.value.state == RecState.IDLE) return
        busy = true
        val duration = elapsed()
        val marks = _ui.value.marks
        ticker?.cancel()
        val file = recorder.stop()
        scope.launch {
            try {
                if (file == null) {
                    fail("La grabación fue demasiado corta o no se pudo guardar.")
                } else {
                    val id = save(file, duration, marks)
                    _ui.value = RecorderUi()
                    _saved.tryEmit(id)
                }
            } catch (e: Exception) {
                fail("No se pudo guardar la grabación.")
            } finally {
                busy = false
            }
        }
    }

    fun fail(message: String) {
        _ui.value = RecorderUi(error = message)
    }

    private fun elapsed(): Long = when (_ui.value.state) {
        RecState.RECORDING -> accumulated + SystemClock.elapsedRealtime() - startedAt
        else -> accumulated
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val level = (recorder.maxAmplitude() / 32767f).coerceIn(0f, 1f)
                _ui.update { it.copy(elapsedMs = elapsed(), levels = (it.levels + level).takeLast(MAX_LEVELS)) }
                delay(80)
            }
        }
    }

    companion object {
        const val MAX_LEVELS = 60
    }
}
