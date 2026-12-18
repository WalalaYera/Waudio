package com.woicerec.app.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.ml.DownloadableModel
import com.woicerec.app.ml.ModelState
import kotlinx.coroutines.launch

/**
 * Estado y descarga de un modelo. Se usa en Ajustes y en el tutorial de inicio.
 * La descarga corre en el ámbito de la app: sigue aunque se cambie de pantalla.
 */
@Composable
fun ModelCard(model: DownloadableModel, description: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as WoiceRecApp
    val models = app.container.models
    val state by models.state(model).collectAsStateWithLifecycle()
    val mb = model.totalBytes / 1_000_000
    val download = { app.appScope.launch { models.download(model) }; Unit }
    Card(modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(model.label, style = MaterialTheme.typography.titleSmall)
            Text(
                "$description Descarga única de $mb MB.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (val st = state) {
                ModelState.Missing -> {
                    if (isMetered(context) && mb > 50) {
                        Text(
                            "Estás usando datos móviles. Conviene descargarlo con Wi-Fi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    Button(onClick = download, modifier = Modifier.padding(top = 8.dp)) { Text("Descargar ($mb MB)") }
                }
                is ModelState.Downloading -> {
                    LinearProgressIndicator(
                        progress = { st.progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    Text(
                        "Descargando… ${(st.progress * 100).toInt()}% · mantén la app abierta",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                ModelState.Ready -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Instalado", color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { models.delete(model) }) { Text("Eliminar") }
                }
                is ModelState.Failed -> {
                    Text(
                        "Error: ${st.message}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = download, modifier = Modifier.padding(top = 8.dp)) { Text("Reintentar") }
                }
            }
        }
    }
}

private fun isMetered(context: Context): Boolean =
    (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
