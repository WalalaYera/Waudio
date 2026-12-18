package com.woicerec.app.ml

import android.util.Log
import com.woicerec.app.data.AnalysisStatus
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.RecordingRepository
import com.woicerec.app.data.Segment
import com.woicerec.app.data.SegmentKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Flujo de análisis de una grabación:
 *
 * 1. Decodificar a PCM 16 kHz mono.
 * 2. VAD: separar tramos con voz del resto.
 * 3. Tramos con voz -> [Transcriber].
 * 4. Tramos sin voz (de al menos [MIN_SOUND_MS]) -> [SoundTagger].
 * 5. Unir todo en una línea de tiempo ordenada y guardarla.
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
) {

    suspend fun analyze(recordingId: Long, settings: AppSettings) = withContext(Dispatchers.Default) {
        val rec = repository.get(recordingId) ?: return@withContext
        if (!models.isReady(ModelManager.WHISPER_SMALL)) {
            repository.update(rec.copy(status = AnalysisStatus.NEEDS_MODEL, progress = 0))
            return@withContext
        }
        repository.update(rec.copy(status = AnalysisStatus.PROCESSING, progress = 0))
        try {
            val pcm = AudioDecoder.decodeToMono16k(rec.filePath)
            val totalMs = pcm.size * 1000L / SAMPLE_RATE
            val speech = vad.detect(pcm)
            setProgress(recordingId, 20)

            val segments = mutableListOf<Segment>()
            speech.forEachIndexed { i, span ->
                transcriber.transcribe(pcm.slice(span), span.startMs, settings.language).forEach {
                    segments += Segment(
                        recordingId = recordingId,
                        startMs = it.span.startMs,
                        endMs = it.span.endMs,
                        kind = SegmentKind.SPEECH,
                        text = it.text,
                        confidence = it.confidence,
                    )
                }
                setProgress(recordingId, 20 + 60 * (i + 1) / speech.size.coerceAtLeast(1))
            }

            if (settings.soundTags) {
                for (gap in gaps(speech, totalMs)) {
                    if (gap.endMs - gap.startMs < MIN_SOUND_MS) continue
                    val tags = soundTagger.tag(pcm.slice(gap)).filter { it.score >= MIN_TAG_SCORE }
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
            repository.saveAnalysis(recordingId, segments, summarize(segments))
        } catch (e: Exception) {
            Log.e("AnalysisPipeline", "Falló el análisis de $recordingId", e)
            repository.get(recordingId)?.let { repository.update(it.copy(status = AnalysisStatus.FAILED)) }
        }
    }

    private suspend fun setProgress(id: Long, p: Int) {
        repository.get(id)?.let { repository.update(it.copy(progress = p)) }
    }

    /** Resumen provisional: primeras palabras. Pendiente: modelo de lenguaje pequeño. */
    private fun summarize(segments: List<Segment>): String? =
        segments.filter { it.kind == SegmentKind.SPEECH }
            .joinToString(" ") { it.text }
            .take(140)
            .ifBlank { null }

    private fun FloatArray.slice(span: TimeSpan): FloatArray {
        val from = (span.startMs * SAMPLE_RATE / 1000).toInt().coerceIn(0, size)
        val to = (span.endMs * SAMPLE_RATE / 1000).toInt().coerceIn(from, size)
        return copyOfRange(from, to)
    }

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
        const val MIN_TAG_SCORE = 0.3f
    }
}
