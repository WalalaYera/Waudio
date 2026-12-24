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
    /** El micrófono está entregando silencio: otra app lo usa o está bloqueado. */
    val silenced: Boolean = false,
    /** Cuánto se ha grabado así en total. */
    val silencedMs: Long = 0,
    /** Minutos que faltan para que se detenga por falta de espacio. */
    val minutesLeft: Int = Int.MAX_VALUE,
)

/**
 * La grabación en curso. Vive en la app y no en la pantalla, para que siga al
 * bloquear el teléfono o cambiar de app; [RecordingService] mantiene vivo el proceso.
 * Todo corre en el hilo principal.
 */
class RecordingSession(
    private val recorder: AudioRecorder,
    private val settings: suspend () -> AppSettings,
    /** Guarda la grabación y devuelve su id. */
    private val save: suspend (file: File, durationMs: Long, marks: List<Long>) -> Long,
    /** Bytes libres donde se guardan las grabaciones. */
    private val freeSpace: () -> Long,
    /** Avisa que la grabación se detuvo sin que el usuario lo pidiera, y por qué. */
    private val onAutoStop: (String) -> Unit,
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
    private var file: File? = null
    private var bytesPerSecond = 1

    /** Devuelve false si no se pudo empezar; el motivo queda en [RecorderUi.error]. */
    suspend fun start(): Boolean {
        // Un segundo toque mientras empieza no es un error: no debe detener el servicio.
        if (busy || _ui.value.state != RecState.IDLE) return true
        busy = true
        try {
            val s = settings()
            bytesPerSecond = s.quality.bytesPerSecond(s.format)
            if (minutesLeft(freeSpace(), bytesPerSecond) < 1) {
                fail("Casi no queda espacio en el teléfono. Libera espacio o vacía la papelera para grabar.")
                return false
            }
            file = recorder.start(s.quality, s.format, onError = {
                stop("Falló el micrófono o el almacenamiento. Lo grabado hasta ahí quedó en la biblioteca.")
            })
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
        _ui.update { it.copy(state = RecState.PAUSED, elapsedMs = accumulated, silenced = false) }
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
        if (at in _ui.value.marks) return
        _ui.update { it.copy(marks = it.marks + at) }
        // Aparte, para no perderlas si la app se cierra de golpe.
        runCatching { file?.let { marksFile(it).appendText("$at\n") } }
    }

    /**
     * Detiene y guarda. El estado vuelve a IDLE solo cuando ya quedó en la biblioteca.
     * [reason]: por qué se detuvo sola; null si lo pidió el usuario.
     */
    fun stop(reason: String? = null) {
        if (busy || _ui.value.state == RecState.IDLE) return
        busy = true
        val duration = elapsed()
        val marks = _ui.value.marks
        ticker?.cancel()
        scope.launch {
            try {
                val file = recorder.stop()
                if (file == null) {
                    fail("La grabación fue demasiado corta o no se pudo guardar.")
                } else {
                    val id = save(file, duration, marks)
                    marksFile(file).delete()
                    _ui.value = RecorderUi()
                    _saved.tryEmit(id)
                    reason?.let(onAutoStop)
                }
            } catch (e: Exception) {
                fail("No se pudo terminar de guardar. Waudio intentará recuperar la grabación al volver a abrirse.")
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
            var ticks = 0
            var last = elapsed()
            var silentFor = 0L
            while (isActive) {
                val level = (recorder.maxAmplitude() / 32767f).coerceIn(0f, 1f)
                val now = elapsed()
                // Un corte de menos de un segundo no merece aviso, pero sí se cuenta si sigue.
                val before = silentFor
                silentFor = if (recorder.silenced) silentFor + now - last else 0
                val silenced = silentFor >= SILENCE_NOTICE_MS
                val lost = if (!silenced) 0 else if (before < SILENCE_NOTICE_MS) silentFor else now - last
                last = now
                _ui.update {
                    it.copy(
                        elapsedMs = now,
                        levels = (it.levels + level).takeLast(MAX_LEVELS),
                        silenced = silenced,
                        silencedMs = it.silencedMs + lost,
                    )
                }
                if (ticks++ % SPACE_TICKS == 0) {
                    val left = minutesLeft(freeSpace(), bytesPerSecond)
                    _ui.update { it.copy(minutesLeft = left) }
                    if (left < 1) {
                        stop("Quedaba muy poco espacio en el teléfono. Lo grabado está en la biblioteca.")
                        return@launch
                    }
                }
                delay(80)
            }
        }
    }

    companion object {
        const val MAX_LEVELS = 60
        private const val SILENCE_NOTICE_MS = 1_000L
        /** El espacio se revisa cada 5 segundos. */
        private const val SPACE_TICKS = 62
        /** Lo que se deja libre, para completar el archivo y para que el teléfono siga funcionando. */
        private const val RESERVE = 100_000_000L

        /** Minutos que se pueden grabar con [free] bytes libres. */
        fun minutesLeft(free: Long, bytesPerSecond: Int): Int =
            ((free - RESERVE).coerceAtLeast(0) / bytesPerSecond / 60).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        /** Marcas de una grabación sin terminar, una por línea. */
        fun marksFile(recording: File) = File(recording.path + ".marcas")
    }
}
