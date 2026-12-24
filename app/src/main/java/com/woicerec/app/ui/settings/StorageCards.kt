package com.woicerec.app.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.data.StorageUsage
import com.woicerec.app.data.formatBytes
import com.woicerec.app.ml.DownloadableModel
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.ui.DeleteForeverDialog
import kotlinx.coroutines.launch

/** Cuánto ocupa cada parte de la app. */
@Composable
internal fun StorageCard(usage: StorageUsage?) {
    if (usage == null) {
        CardTitle("Calculando…")
        return
    }
    CardTitle("Waudio ocupa ${formatBytes(usage.total)}")
    Note("Quedan ${formatBytes(usage.free)} libres en el teléfono.")
    Part("Grabaciones (${usage.recordingCount})", usage.recordings, usage.total)
    Part("Papelera (${usage.trashCount})", usage.trash, usage.total)
    Part("Modelos de transcripción", usage.models, usage.total)
    Part("Fondo propio y temporales", usage.other, usage.total)
}

@Composable
private fun Part(name: String, bytes: Long, total: Long) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(name, Modifier.weight(1f))
        Text(formatBytes(bytes), fontWeight = FontWeight.SemiBold)
    }
    LinearProgressIndicator(
        progress = { if (total == 0L) 0f else bytes.toFloat() / total },
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    )
}

@Composable
internal fun EmptyTrashCard(usage: StorageUsage) {
    val app = LocalContext.current.applicationContext as WoiceRecApp
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) {
        DeleteForeverDialog(
            "todo lo que hay en la papelera",
            onConfirm = { asking = false; app.appScope.launch { app.container.recordings.emptyTrash() } },
            onDismiss = { asking = false },
        )
    }
    CardTitle("Papelera")
    Note("Vaciarla libera ${formatBytes(usage.trash).lowercaseFirst()}.")
    BouncyButton({ asking = true }, Modifier.fillMaxWidth().padding(top = 12.dp)) { ButtonText("Vaciar la papelera") }
}

/** Un modelo descargado que no es el elegido. */
@Composable
internal fun UnusedModelCard(model: DownloadableModel) {
    val models = (LocalContext.current.applicationContext as WoiceRecApp).container.models
    CardTitle(model.label)
    Note("No es el modelo elegido. Si lo borras, liberas ${formatBytes(model.totalBytes)}; después puedes volver a descargarlo.")
    BouncyButton({ models.delete(model) }, Modifier.fillMaxWidth().padding(top = 12.dp)) { ButtonText("Borrar el modelo") }
}

private fun String.lowercaseFirst() = replaceFirstChar { it.lowercase() }
