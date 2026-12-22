package com.woicerec.app

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.woicerec.app.audio.AudioImporter
import com.woicerec.app.audio.AudioPlayer
import com.woicerec.app.audio.AudioRecorder
import com.woicerec.app.audio.RecordingSession
import com.woicerec.app.data.AppDatabase
import com.woicerec.app.data.Recording
import com.woicerec.app.data.RecordingRepository
import com.woicerec.app.data.SettingsRepository
import com.woicerec.app.ml.AnalysisPipeline
import com.woicerec.app.ml.ModelManager
import com.woicerec.app.ml.SherpaTranscriber
import com.woicerec.app.ml.SileroVad
import com.woicerec.app.ml.SherpaNoiseSuppressor
import com.woicerec.app.ml.StubModels
import com.woicerec.app.ui.formatDate
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Inyección de dependencias manual. Aquí se cambian los modelos de prueba por los reales. */
class AppContainer(private val context: Context, private val appScope: CoroutineScope) {
    private val db = AppDatabase.create(context)

    val recordings = RecordingRepository(db.recordingDao())
    val settings = SettingsRepository(context)
    private val importer = AudioImporter(context)
    val models = ModelManager(context)

    val pipeline = AnalysisPipeline(
        repository = recordings,
        models = models,
        vad = SileroVad(context.assets),
        transcriber = SherpaTranscriber(models),
        soundTagger = StubModels.soundTagger,
        tempDir = File(context.cacheDir, "pcm"),
    )

    val session = RecordingSession(
        recorder = AudioRecorder(context),
        quality = { settings.settings.first().quality },
        save = { file, durationMs, marks ->
            add("Grabación ${formatDate(System.currentTimeMillis())}", file, durationMs, marks)
        },
    )

    /** Agrega audios de otras apps a la biblioteca y los transcribe. Sigue aunque se cierre la pantalla. */
    fun importAudio(uris: List<Uri>) {
        if (uris.isEmpty()) return
        appScope.launch {
            toast(if (uris.size == 1) "Importando audio…" else "Importando ${uris.size} audios…")
            var failed = 0
            for (uri in uris) {
                try {
                    val a = importer.import(uri)
                    add(a.title, a.file, a.durationMs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("AppContainer", "No se pudo importar un audio", e)
                    failed++
                }
            }
            val ok = uris.size - failed
            toast(
                when {
                    failed == 0 && ok == 1 -> "Audio agregado a la biblioteca"
                    failed == 0 -> "$ok audios agregados a la biblioteca"
                    ok == 0 -> "No se pudo importar. ¿Es un archivo con audio?"
                    else -> "$ok agregados, $failed no se pudieron importar"
                },
            )
        }
    }

    /** Guarda en la biblioteca y, si el ajuste está activado, lanza la transcripción. */
    private suspend fun add(title: String, file: File, durationMs: Long, marks: List<Long> = emptyList()): Long {
        val id = recordings.add(
            Recording(
                title = title,
                filePath = file.absolutePath,
                createdAt = System.currentTimeMillis(),
                durationMs = durationMs,
            ),
        )
        if (marks.isNotEmpty()) recordings.addMarks(id, marks)
        val s = settings.settings.first()
        if (s.autoTranscribe) appScope.launch { pipeline.analyze(id, s) }
        return id
    }

    private suspend fun toast(text: String) = withContext(Dispatchers.Main) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }

    fun audioPlayer() = AudioPlayer(context) { SherpaNoiseSuppressor(context.assets, it) }
}
