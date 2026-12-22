package com.woicerec.app.ui.player

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.woicerec.app.export.ExportFormat
import com.woicerec.app.export.TranscriptExport
import com.woicerec.app.export.TranscriptSharer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Exporta la transcripción como archivo: se comparte con otra app o se guarda en el teléfono.
 * [render] recibe el formato y si se incluyen los tiempos.
 */
@Composable
fun ExportDialog(
    title: String,
    render: suspend (ExportFormat, Boolean) -> String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var format by rememberSaveable { mutableStateOf(ExportFormat.TXT) }
    var withTimes by rememberSaveable { mutableStateOf(true) }

    fun run(done: String?, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                if (done != null) Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
                onDismiss()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, "No se pudo exportar la transcripción", Toast.LENGTH_LONG).show()
            }
        }
    }

    val save = rememberLauncherForActivityResult(
        remember(format) { ActivityResultContracts.CreateDocument(format.mimeType) },
    ) { uri ->
        if (uri != null) {
            run("Transcripción guardada") { TranscriptSharer.save(context, uri, render(format, withTimes)) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exportar transcripción") },
        text = {
            Column {
                ExportFormat.entries.forEach { f ->
                    Row(
                        Modifier.fillMaxWidth().selectable(f == format, role = Role.RadioButton) { format = f }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = f == format, onClick = null)
                        Text(f.label, Modifier.padding(start = 12.dp))
                    }
                }
                val always = format == ExportFormat.SRT
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(withTimes || always, enabled = !always, role = Role.Checkbox) { withTimes = it }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = withTimes || always, onCheckedChange = null, enabled = !always)
                    Text("Incluir los tiempos", Modifier.padding(start = 12.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                run(null) {
                    TranscriptSharer.shareFile(
                        context, TranscriptExport.fileName(title, format), format.mimeType, render(format, withTimes),
                    )
                }
            }) { Text("Compartir") }
        },
        dismissButton = {
            TextButton(onClick = {
                // Falla si el teléfono no tiene un selector de archivos.
                runCatching { save.launch(TranscriptExport.fileName(title, format)) }.onFailure {
                    Toast.makeText(context, "No se pudo abrir el selector de archivos", Toast.LENGTH_LONG).show()
                }
            }) { Text("Guardar") }
        },
    )
}
