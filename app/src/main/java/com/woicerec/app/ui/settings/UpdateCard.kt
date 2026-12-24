package com.woicerec.app.ui.settings

import com.woicerec.app.ui.isMetered
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.audio.RecState
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.update.UpdateState
import kotlinx.coroutines.launch

/** Busca, descarga e instala la última versión. La descarga sigue al cambiar de pantalla. */
@Composable
internal fun UpdateCard() {
    val app = LocalContext.current.applicationContext as WoiceRecApp
    val updater = app.container.updater
    val state by updater.state.collectAsStateWithLifecycle()
    val recording by app.container.session.ui.collectAsStateWithLifecycle()
    val check: () -> Unit = { app.appScope.launch { updater.check() } }
    Column {
        CardTitle("Versión ${updater.installedVersion}")
        when (val s = state) {
            UpdateState.Idle -> Action("Buscar actualización", check)
            UpdateState.Checking -> Note("Buscando…")
            UpdateState.UpToDate -> {
                Note("Ya tienes la última versión.")
                Action("Buscar de nuevo", check)
            }
            is UpdateState.Available -> {
                Note("Hay una versión nueva: ${s.release.version}. Tus grabaciones se conservan.")
                if (isMetered(LocalContext.current)) Note("Estás usando datos móviles. Conviene descargarla con Wi-Fi.")
                Action("Descargar (${s.release.bytes / 1_000_000} MB)") { app.appScope.launch { updater.download() } }
            }
            is UpdateState.Downloading -> {
                LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
                Note("Descargando la versión ${s.release.version}… ${(s.progress * 100).toInt()}%")
            }
            is UpdateState.Ready -> if (recording.state == RecState.IDLE) {
                Note("Android te pedirá confirmar. La primera vez también pide permiso para instalar desde Waudio.")
                Action("Instalar la versión ${s.release.version}", updater::install)
            } else {
                // Instalar cierra la app y cortaría la grabación.
                Note("La versión ${s.release.version} está lista. Detén la grabación para instalarla.")
            }
            is UpdateState.Failed -> {
                Text(s.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 10.dp))
                Action("Reintentar", check)
            }
        }
    }
}

@Composable
private fun Action(text: String, onClick: () -> Unit) {
    BouncyButton(
        onClick,
        Modifier.fillMaxWidth().padding(top = 12.dp),
        container = MaterialTheme.colorScheme.primary,
        content = MaterialTheme.colorScheme.onPrimary,
    ) { ButtonText(text) }
}
