package com.woicerec.app

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.woicerec.app.ml.ModelState
import com.woicerec.app.data.sizeOf
import com.woicerec.app.data.StorageUsage
import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.woicerec.app.audio.AudioImporter
import com.woicerec.app.audio.AudioPlayer
import com.woicerec.app.audio.AudioRecorder
import com.woicerec.app.audio.M4aFile
import com.woicerec.app.audio.NowPlaying
import com.woicerec.app.audio.RecordingAlert
import com.woicerec.app.audio.RecordingSession
import com.woicerec.app.audio.VoiceMonitor
import com.woicerec.app.audio.WavFile
import com.woicerec.app.bubble.BubbleState
import com.woicerec.app.data.AppDatabase
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.BackdropPhoto
import com.woicerec.app.data.BackupManager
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
import com.woicerec.app.update.AppUpdater
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Inyección de dependencias manual. Aquí se cambian los modelos de prueba por los reales. */
class AppContainer(private val context: Context, private val appScope: CoroutineScope) {
    private val db = AppDatabase.create(context)

    val recordings = RecordingRepository(db.recordingDao())
    val settings = SettingsRepository(context)
    /** Los últimos ajustes leídos, para las notificaciones, que no pueden esperar. */
    val currentSettings = settings.settings.stateIn(appScope, SharingStarted.Eagerly, AppSettings())
    /** Lo que se está reproduciendo; null si no hay nada. */
    val nowPlaying = MutableStateFlow<NowPlaying?>(null)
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
        settings = { settings.settings.first() },
        save = { file, durationMs, marks ->
            add("Grabación ${formatDate(System.currentTimeMillis())}", file, durationMs, marks)
        },
        freeSpace = ::freeSpace,
        onAutoStop = { reason -> RecordingAlert.show(context, "La grabación se detuvo", reason) },
    )

    /** La burbuja para grabar sobre otras apps. */
    val bubble = BubbleState()
    val voiceMonitor = VoiceMonitor(context.assets)
    val updater = AppUpdater(context)
    val backdropPhoto = BackdropPhoto(context)
    val backup = BackupManager(context, recordings, settings, appScope)

    /** Bytes libres para grabaciones. */
    fun freeSpace(): Long = context.filesDir.usableSpace

    /** Mide el espacio cada vez que cambia la biblioteca. */
    fun storageUsage(): Flow<StorageUsage> = combine(recordings.observeAll(), recordings.observeTrash()) { all, trash ->
        fun size(list: List<Recording>) = list.sumOf { File(it.filePath).length() }
        StorageUsage(
            recordings = size(all),
            recordingCount = all.size,
            trash = size(trash),
            trashCount = trash.size,
            models = sizeOf(File(context.filesDir, "models")),
            other = sizeOf(File(context.filesDir, "backdrop")) + sizeOf(context.cacheDir),
            free = freeSpace(),
        )
    }.conflate().distinctUntilChanged().flowOn(Dispatchers.IO)

    /**
     * Transcribe lo que quedó esperando el modelo, cuando el elegido termina de descargarse o se
     * elige uno ya descargado. No termina: sigue atento mientras la app está abierta.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun transcribeWhenReady() {
        settings.settings.map { it.asrModel }.distinctUntilChanged()
            .flatMapLatest { models.state(ModelManager.forAsr(it)) }
            .collect { state ->
                if (state != ModelState.Ready) return@collect
                val s = settings.settings.first()
                // Cada una por separado, para poder cancelarlas; el análisis las hace de a una.
                recordings.waitingForModel().forEach { id -> appScope.launch { pipeline.analyze(id, s) } }
            }
    }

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

    /** Agrega a la biblioteca las grabaciones que quedaron a medias porque la app se cerró de golpe. */
    suspend fun recoverRecordings() {
        val now = System.currentTimeMillis()
        val known = recordings.filePaths().toSet()
        val files = File(context.filesDir, "recordings").listFiles().orEmpty()
        var recovered = 0
        for (file in files) {
            val startedAt = RECORDED.matchEntire(file.name)?.groupValues?.get(1)?.toLongOrNull() ?: continue
            // Una más nueva que esta búsqueda puede estar grabándose ahora.
            if (startedAt >= now || file.absolutePath in known) continue
            val durationMs = runCatching {
                if (file.extension == "wav") WavFile.repair(file) else M4aFile.repair(file)
            }.getOrNull() ?: continue
            val marksFile = RecordingSession.marksFile(file)
            val marks = runCatching { marksFile.readLines().mapNotNull { it.toLongOrNull() } }.getOrDefault(emptyList())
            add("Recuperada ${formatDate(startedAt)}", file, durationMs, marks.filter { it <= durationMs }, startedAt)
            marksFile.delete()
            recovered++
        }
        if (recovered > 0) {
            toast(if (recovered == 1) "Se recuperó una grabación que se había cortado" else "Se recuperaron $recovered grabaciones que se habían cortado")
        }
    }

    /** Guarda en la biblioteca y, si el ajuste está activado, lanza la transcripción. */
    private suspend fun add(
        title: String,
        file: File,
        durationMs: Long,
        marks: List<Long> = emptyList(),
        createdAt: Long = System.currentTimeMillis(),
    ): Long {
        val id = recordings.add(
            Recording(
                title = title,
                filePath = file.absolutePath,
                createdAt = createdAt,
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

    private companion object {
        val RECORDED = Regex("""rec_(\d+)\.(?:wav|m4a)""")
    }
}
