package com.woicerec.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WoiceRecApp : Application() {
    lateinit var container: AppContainer
        private set

    /** Ámbito de la app para trabajos que deben sobrevivir a una pantalla (análisis). */
    val appScope = CoroutineScope(SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, appScope)
        appScope.launch {
            container.recordings.resetInterrupted()
            container.recoverRecordings()
            container.recordings.purgeTrash()
            // Va al final: lo que empiece antes de resetInterrupted volvería a "sin transcribir".
            container.transcribeWhenReady()
        }
    }
}
