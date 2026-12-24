package com.woicerec.app.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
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
fun ModelCard(
    model: DownloadableModel,
    description: String,
    modifier: Modifier = Modifier,
    /** null si no se puede elegir, como en el tutorial. */
    selected: Boolean? = null,
    onSelect: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as WoiceRecApp
    val models = app.container.models
    val state by models.state(model).collectAsStateWithLifecycle()
    val mb = model.totalBytes / 1_000_000
    val download = { app.appScope.launch { models.download(model) }; Unit }
    val colors = MaterialTheme.colorScheme
    val round by animateDpAsState(if (selected == false) 16.dp else 28.dp, spring(dampingRatio = 0.6f, stiffness = 500f), label = "esquina")
    Surface(
        shape = RoundedCornerShape(round),
        color = if (selected == true) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected == true) colors.onSecondaryContainer else colors.onSurface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .then(if (selected == null) Modifier else Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(model.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (selected != null) RadioButton(selected, onClick = null)
            }
            Text(
                "$description Descarga única de $mb MB.",
                style = MaterialTheme.typography.bodySmall,
                color = if (selected == true) colors.onSecondaryContainer else colors.onSurfaceVariant,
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
                    Text("Instalado", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { models.delete(model) }) { Text("Eliminar", color = if (selected == true) colors.onSecondaryContainer else colors.primary) }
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

internal fun isMetered(context: Context): Boolean =
    (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
