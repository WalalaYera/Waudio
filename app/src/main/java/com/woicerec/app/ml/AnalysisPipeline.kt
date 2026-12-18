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
 * 2. VAD: cortar en tramos con voz en cada pausa (≈ una frase cada uno).
 * 3. Cada tramo -> [Transcriber], con [ASR_PAD_MS] de margen para no perder la
 *    primera palabra. El tramo guardado es el del VAD, sin margen.
 * 4. Si un tramo trae varias oraciones o es largo, [PhraseSplitter] lo divide.
 * 5. Si está activado: un embedding de voz por frase y [SpeakerClustering].
 * 6. Tramos sin voz (de al menos [MIN_SOUND_MS]) -> [SoundTagger].
 * 7. Unir todo en una línea de tiempo ordenada y guardarla.
 *
 * Si falta el modelo, la grabación queda en NEEDS_MODEL y se puede analizar después.
 * Pendiente: mover a WorkManager para que siga si la app se cierra.
 */
class AnalysisPipeline(
    private val repository: RecordingRepository,
    private val models: ModelManager,
    private val vad: VoiceActivityDetector,
    private val transcriber: Transcriber,
    private val speakerEmbedder: SpeakerEmbedder,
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

            val phrases = mutableListOf<TranscribedPhrase>()
            val withSpeakers = settings.speakers && models.isReady(ModelManager.SPEAKER)
            val asrShare = if (withSpeakers) 60 else 75
            speech.forEachIndexed { i, span ->
                val padded = TimeSpan((span.startMs - ASR_PAD_MS).coerceAtLeast(0), (span.endMs + ASR_PAD_MS).coerceAtMost(totalMs))
                val text = transcriber.transcribe(pcm.slice(padded), padded.startMs, settings.language)
                    .joinToString(" ") { it.text.trim() }
                    .trim()
                if (text.isNotEmpty()) phrases += PhraseSplitter.split(PhraseSplitter.estimateWords(text, span))
                setProgress(recordingId, 20 + asrShare * (i + 1) / speech.size.coerceAtLeast(1))
            }

            val speakers: List<Int?> = if (withSpeakers) {
                val embeddings = phrases.map { speakerEmbedder.embed(pcm.slice(it.span)) }
                SpeakerClustering.cluster(embeddings, phrases.map { it.span.endMs - it.span.startMs })
            } else {
                phrases.map { null }
            }
            setProgress(recordingId, 95)

            val segments = phrases.mapIndexed { i, p ->
                Segment(
                    recordingId = recordingId,
                    startMs = p.span.startMs,
                    endMs = p.span.endMs,
                    kind = SegmentKind.SPEECH,
                    text = p.text,
                    speaker = speakers[i]?.let { "Hablante ${it + 1}" },
                    confidence = p.confidence,
                )
            }.toMutableList()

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
        const val ASR_PAD_MS = 250L
        const val MIN_TAG_SCORE = 0.3f
    }
}
