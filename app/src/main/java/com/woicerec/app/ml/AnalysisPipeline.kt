package com.woicerec.app.ml

import kotlinx.coroutines.job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlin.coroutines.coroutineContext
import java.util.concurrent.ConcurrentHashMap
import android.util.Log
import com.woicerec.app.data.AnalysisStatus
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.RecordingRepository
import com.woicerec.app.data.Segment
import com.woicerec.app.data.SegmentKind
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Flujo de análisis de una grabación:
 *
 * 1. Decodificar a PCM 16 kHz mono.
 * 2. VAD: cortar en tramos con voz en cada pausa (≈ una frase cada uno).
 * 3. Cada tramo -> [Transcriber], con [ASR_PAD_MS] de margen para no perder la
 *    primera palabra. El tramo guardado es el del VAD, sin margen.
 * 4. Si un tramo trae varias oraciones o es largo, [PhraseSplitter] lo divide.
 * 5. Tramos sin voz (de al menos [MIN_SOUND_MS]) -> [SoundTagger].
 * 6. Unir todo en una línea de tiempo ordenada y guardarla.
 *
 * Si falta el modelo, la grabación queda en NEEDS_MODEL y se puede analizar después.
 * Pendiente: mover a WorkManager para que siga si la app se cierra.
 */
class AnalysisPipeline(
    private val repository: RecordingRepository,
    private val models: ModelManager,
    private val vad: VoiceActivityDetector,
    private val transcriber: Transcriber,
    private val soundTagger: SoundTagger,
    /** Carpeta temporal para el audio decodificado. */
    private val tempDir: File,
) {
    /** De a una: así varias importaciones seguidas no compiten por memoria. */
    private val lock = Mutex()
    /** Análisis en curso o en la fila. */
    private val waiting = AtomicInteger()
    private val jobs = ConcurrentHashMap<Long, Job>()

    /** Detiene un análisis en curso o en la fila. Puede tardar lo que demore la frase actual. */
    fun cancel(recordingId: Long) {
        jobs[recordingId]?.cancel()
    }

    suspend fun analyze(recordingId: Long, settings: AppSettings) = withContext(Dispatchers.Default) {
        // Ya está en curso o en la fila.
        if (jobs.putIfAbsent(recordingId, coroutineContext.job) != null) return@withContext
        try {
            enqueue(recordingId, settings)
        } finally {
            jobs.remove(recordingId)
        }
    }

    private suspend fun enqueue(recordingId: Long, settings: AppSettings) {
        val rec = repository.get(recordingId) ?: return
        if (!models.isReady(ModelManager.forAsr(settings.asrModel))) {
            repository.setStatus(recordingId, AnalysisStatus.NEEDS_MODEL)
            return
        }
        waiting.incrementAndGet()
        try {
            repository.setStatus(recordingId, AnalysisStatus.PROCESSING)
            lock.withLock { process(recordingId, rec.filePath, settings) }
        } catch (e: CancellationException) {
            // Vuelve a como estaba; si ya tenía una transcripción, sigue guardada.
            withContext(NonCancellable) {
                if (repository.get(recordingId)?.status == AnalysisStatus.PROCESSING) {
                    when (rec.status) {
                        AnalysisStatus.DONE -> repository.setStatus(recordingId, AnalysisStatus.DONE, 100)
                        AnalysisStatus.FAILED -> repository.setStatus(recordingId, AnalysisStatus.FAILED)
                        else -> repository.setStatus(recordingId, AnalysisStatus.PENDING)
                    }
                }
            }
            throw e
        } finally {
            // El modelo ocupa entre 0,8 y 1,6 GB: sin nada más en la fila, se libera.
            if (waiting.decrementAndGet() == 0) withContext(NonCancellable) { transcriber.release() }
        }
    }

    private suspend fun process(recordingId: Long, path: String, settings: AppSettings) {
        // Borra también lo que haya dejado un análisis interrumpido.
        tempDir.deleteRecursively()
        tempDir.mkdirs()
        val temp = File(tempDir, "$recordingId.pcm")
        var opened: PcmFile? = null
        try {
            val context = coroutineContext
            AudioDecoder.decodeToMono16k(path, temp) { context.ensureActive() }
            val pcm = PcmFile(temp).also { opened = it }
            val totalMs = pcm.size * 1000L / SAMPLE_RATE
            val speech = vad.detect(pcm)
            setProgress(recordingId, 20)

            val phrases = mutableListOf<TranscribedPhrase>()
            val asrShare = 75
            speech.forEachIndexed { i, span ->
                val padded = TimeSpan((span.startMs - ASR_PAD_MS).coerceAtLeast(0), (span.endMs + ASR_PAD_MS).coerceAtMost(totalMs))
                val result = transcriber.transcribe(pcm.slice(padded), padded.startMs, settings.language, settings.asrModel)
                // Tiempos reales por palabra si el modelo los da; si no, estimados.
                val words = result.words.ifEmpty { PhraseSplitter.estimateWords(result.text, span) }
                phrases += PhraseSplitter.split(words)
                setProgress(recordingId, 20 + asrShare * (i + 1) / speech.size.coerceAtLeast(1))
            }

            setProgress(recordingId, 95)

            val segments = phrases.map { p ->
                Segment(
                    recordingId = recordingId,
                    startMs = p.span.startMs,
                    endMs = p.span.endMs,
                    kind = SegmentKind.SPEECH,
                    text = p.text,
                    confidence = p.confidence,
                )
            }.toMutableList()

            if (settings.soundTags) {
                for (gap in gaps(speech, totalMs)) {
                    if (gap.endMs - gap.startMs < MIN_SOUND_MS) continue
                    val tags = soundTagger.tag(pcm.slice(gap.copy(endMs = minOf(gap.endMs, gap.startMs + MAX_TAG_MS)))).filter { it.score >= MIN_TAG_SCORE }
                    if (tags.isEmpty()) continue
                    segments += Segment(
                        recordingId = recordingId,
                        startMs = gap.startMs,
                        endMs = gap.endMs,
                        kind = SegmentKind.SOUND,
                        text = tags.take(3).joinToString(", ") { it.label },
                        confidence = tags.first().score,
                    )
                }
            }

            segments.sortBy { it.startMs }
            repository.saveAnalysis(recordingId, segments)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // También OutOfMemoryError: mejor marcar el error que cerrar la app.
            Log.e("AnalysisPipeline", "Falló el análisis de $recordingId", e)
            repository.setStatus(recordingId, AnalysisStatus.FAILED)
        } finally {
            opened?.close()
            temp.delete()
        }
    }

    private suspend fun setProgress(id: Long, p: Int) = repository.setProgress(id, p)

    private fun PcmFile.slice(span: TimeSpan): FloatArray =
        read(span.startMs * SAMPLE_RATE / 1000, span.endMs * SAMPLE_RATE / 1000)

    private fun gaps(speech: List<TimeSpan>, totalMs: Long): List<TimeSpan> {
        val out = mutableListOf<TimeSpan>()
        var cursor = 0L
        for (s in speech.sortedBy { it.startMs }) {
            if (s.startMs > cursor) out += TimeSpan(cursor, s.startMs)
            cursor = maxOf(cursor, s.endMs)
        }
        if (cursor < totalMs) out += TimeSpan(cursor, totalMs)
        return out
    }

    companion object {
        const val MIN_SOUND_MS = 2_000L
        /** Un silencio de una hora no cabe en memoria: se etiqueta solo el comienzo. */
        const val MAX_TAG_MS = 30_000L
        const val ASR_PAD_MS = 250L
        const val MIN_TAG_SCORE = 0.3f
    }
}
