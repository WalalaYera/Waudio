package com.woicerec.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.AudioQuality
import com.woicerec.app.data.NoiseLevel
import com.woicerec.app.data.NoiseModel
import com.woicerec.app.data.ThemeMode
import com.woicerec.app.data.TranscriptFont
import com.woicerec.app.ml.DownloadableModel
import com.woicerec.app.ml.ModelManager
import com.woicerec.app.ml.ModelState
import com.woicerec.app.ui.player.label
import com.woicerec.app.ui.theme.toFamily
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen() {
    val repo = (LocalContext.current.applicationContext as WoiceRecApp).container.settings
    val s by repo.settings.collectAsStateWithLifecycle(AppSettings())
    val scope = rememberCoroutineScope()
    val set: ((AppSettings) -> AppSettings) -> Unit = { f -> scope.launch { repo.update(f) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Ajustes", style = MaterialTheme.typography.headlineMedium)

        Section("Texto")
        Choice("Fuente", TranscriptFont.entries, s.font, { it.label }) { v -> set { it.copy(font = v) } }
        Text("Tamaño de letra: ${(s.fontScale * 100).toInt()}%")
        Slider(
            value = s.fontScale,
            onValueChange = { v -> set { it.copy(fontScale = v) } },
            valueRange = 0.8f..1.6f,
            steps = 7,
        )
        Text(
            "Así se verá la transcripción.",
            fontFamily = s.font.toFamily(),
            fontSize = (16 * s.fontScale).sp,
        )

        Section("Apariencia")
        Choice("Tema", ThemeMode.entries, s.theme, { it.label }) { v -> set { it.copy(theme = v) } }

        Section("Grabación")
        Choice("Calidad", AudioQuality.entries, s.quality, { it.label }) { v -> set { it.copy(quality = v) } }

        Section("Transcripción")
        ModelCard(ModelManager.WHISPER_SMALL, "Corre en el teléfono, sin internet.")
        Choice("Idioma", listOf("es", "en", "auto"), s.language, { it }) { v -> set { it.copy(language = v) } }
        Toggle("Transcribir al terminar de grabar", s.autoTranscribe) { v -> set { it.copy(autoTranscribe = v) } }
        Toggle("Etiquetar sonidos sin voz", s.soundTags) { v -> set { it.copy(soundTags = v) } }

        Section("Hablantes")
        Toggle("Identificar hablantes", s.speakers, "Marca cada frase con Hablante 1, Hablante 2…") { v ->
            set { it.copy(speakers = v) }
        }
        if (s.speakers) {
            ModelCard(ModelManager.SPEAKER, "Reconoce voces distintas. No guarda ni compara con voces conocidas.")
        }

        Section("Supresión de ruido")
        Choice("Modelo", NoiseModel.entries, s.noiseModel, { it.label }) { v -> set { it.copy(noiseModel = v) } }
        Choice("Intensidad al reproducir", NoiseLevel.entries, s.noiseLevel, { it.label }) { v ->
            set { it.copy(noiseLevel = v) }
        }
        Toggle("Aplicar también al grabar", s.noiseOnRecord, "Modifica el archivo original") { v ->
            set { it.copy(noiseOnRecord = v) }
        }
        Toggle("Usar audio limpio para transcribir", s.noiseForAsr, "Puede empeorar la transcripción") { v ->
            set { it.copy(noiseForAsr = v) }
        }
    }
}

/** Estado y descarga de un modelo. */
@Composable
private fun ModelCard(model: DownloadableModel, description: String) {
    val app = LocalContext.current.applicationContext as WoiceRecApp
    val models = app.container.models
    val state by models.state(model).collectAsStateWithLifecycle()
    val mb = model.totalBytes / 1_000_000
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(model.label, style = MaterialTheme.typography.titleSmall)
            Text(
                "$description Descarga única de $mb MB.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (val st = state) {
                ModelState.Missing -> Button(
                    onClick = { app.appScope.launch { models.download(model) } },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text("Descargar ($mb MB)") }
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
                    Text("Error: ${st.message}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = { app.appScope.launch { models.download(model) } },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text("Reintentar") }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    HorizontalDivider(Modifier.padding(top = 16.dp))
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) })
        }
    }
}

@Composable
private fun Toggle(title: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            hint?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private val TranscriptFont.label get() = when (this) {
    TranscriptFont.SANS -> "Sans"
    TranscriptFont.SERIF -> "Serif"
    TranscriptFont.MONO -> "Mono"
    TranscriptFont.ROUNDED -> "Redondeada"
}
private val ThemeMode.label get() = when (this) {
    ThemeMode.SYSTEM -> "Sistema"
    ThemeMode.LIGHT -> "Claro"
    ThemeMode.DARK -> "Oscuro"
}
private val AudioQuality.label get() = when (this) {
    AudioQuality.LOW -> "Baja (voz)"
    AudioQuality.STANDARD -> "Estándar"
    AudioQuality.HIGH -> "Alta"
}
private val NoiseLevel.label get() = when (this) {
    NoiseLevel.OFF -> "Apagada"
    NoiseLevel.LIGHT -> "Suave"
    NoiseLevel.STRONG -> "Fuerte"
}
