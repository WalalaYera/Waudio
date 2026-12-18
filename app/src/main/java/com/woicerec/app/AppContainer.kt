package com.woicerec.app

import android.content.Context
import com.woicerec.app.audio.AudioRecorder
import com.woicerec.app.data.AppDatabase
import com.woicerec.app.data.RecordingRepository
import com.woicerec.app.data.SettingsRepository
import com.woicerec.app.ml.AnalysisPipeline
import com.woicerec.app.ml.StubModels

/** Inyección de dependencias manual. Aquí se cambian los modelos de prueba por los reales. */
class AppContainer(context: Context) {
    private val db = AppDatabase.create(context)

    val recordings = RecordingRepository(db.recordingDao())
    val settings = SettingsRepository(context)
    val recorder = AudioRecorder(context)

    val pipeline = AnalysisPipeline(
        repository = recordings,
        vad = StubModels.vad,
        transcriber = StubModels.transcriber,
        soundTagger = StubModels.soundTagger,
    )
    val noiseSuppressor = StubModels.noiseSuppressor
}
