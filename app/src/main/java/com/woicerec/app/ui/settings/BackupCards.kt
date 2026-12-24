package com.woicerec.app.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.BackupManager
import com.woicerec.app.data.BackupState
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.ui.formatDate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun rememberBackup(): BackupManager = (LocalContext.current.applicationContext as WoiceRecApp).container.backup

@Composable
internal fun SaveBackupCard(s: AppSettings) {
    val backup = rememberBackup()
    val state by backup.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(backup::save)
    }
    CardTitle("Guardar una copia")
    Note(
        "Un archivo ZIP con tus audios, transcripciones y marcas. Tú eliges dónde queda. " +
            "No va cifrado: quien tenga el archivo puede escuchar tus grabaciones.",
    )
    Note(if (s.lastBackupAt == 0L) "Todavía no guardas ninguna." else "Última copia: ${formatDate(s.lastBackupAt)}")
    if (state !is BackupState.Working) {
        Action("Guardar copia", main = true) {
            val name = "Waudio copia ${SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())}.zip"
            // Falla si el teléfono no tiene un selector de archivos.
            runCatching { picker.launch(name) }.onFailure {
                Toast.makeText(context, "No se pudo abrir el selector de archivos", Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
internal fun RestoreBackupCard() {
    val backup = rememberBackup()
    val state by backup.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(backup::restore) }
    CardTitle("Restaurar una copia")
    Note("Agrega las grabaciones de la copia a las que ya tienes. No borra ni repite ninguna.")
    if (state !is BackupState.Working) {
        Action("Elegir la copia") {
            runCatching { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }.onFailure {
                Toast.makeText(context, "No se pudo abrir el selector de archivos", Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** Avance o resultado de la última copia. */
@Composable
internal fun BackupStatusCard() {
    val backup = rememberBackup()
    val state by backup.state.collectAsStateWithLifecycle()
    when (val s = state) {
        BackupState.Idle -> Unit
        is BackupState.Working -> {
            // Con la pantalla apagada, el teléfono podría detener la copia.
            val view = LocalView.current
            DisposableEffect(view) {
                view.keepScreenOn = true
                onDispose { view.keepScreenOn = false }
            }
            CardTitle(if (s.restoring) "Restaurando… ${(s.progress * 100).toInt()}%" else "Guardando… ${(s.progress * 100).toInt()}%")
            LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
            Note("Deja Waudio abierta hasta que termine.")
            Action("Cancelar") { backup.cancel() }
        }
        is BackupState.Done -> {
            CardTitle("Listo")
            Note(s.message)
        }
        is BackupState.Failed -> {
            CardTitle("No se completó")
            Text(s.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Action(text: String, main: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    BouncyButton(
        onClick,
        Modifier.fillMaxWidth().padding(top = 12.dp),
        container = if (main) colors.primary else colors.secondaryContainer,
        content = if (main) colors.onPrimary else colors.onSecondaryContainer,
    ) { ButtonText(text) }
}
