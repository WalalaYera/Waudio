package com.woicerec.app

import android.content.Context
import com.woicerec.app.audio.AudioRecorder
import com.woicerec.app.data.AppDatabase
import com.woicerec.app.data.RecordingRepository
import com.woicerec.app.data.SettingsRepository
import com.woicerec.app.ml.AnalysisPipeline
import com.woicerec.app.ml.CamPlusSpeakerEmbedder
import com.woicerec.app.ml.ModelManager
import com.woicerec.app.ml.SileroVad
import com.woicerec.app.ml.StubModels
import com.woicerec.app.ml.WhisperTranscriber

/** Inyección de dependencias manual. Aquí se cambian los modelos de prueba por los reales. */
class AppContainer(context: Context) {
    private val db = AppDatabase.create(context)

    val recordings = RecordingRepository(db.recordingDao())
    val settings = SettingsRepository(context)
    val recorder = AudioRecorder(context)
    val models = ModelManager(context)

    val pipeline = AnalysisPipeline(
        repository = recordings,
        models = models,
        vad = SileroVad(context.assets),
        transcriber = WhisperTranscriber(models),
        speakerEmbedder = CamPlusSpeakerEmbedder(models),
        soundTagger = StubModels.soundTagger,
    )
    val noiseSuppressor = StubModels.noiseSuppressor
}
