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
import com.woicerec.app.data.AsrModel
import com.woicerec.app.data.AudioQuality
import com.woicerec.app.data.NoiseLevel
import com.woicerec.app.data.NoiseModel
import com.woicerec.app.data.RecordFormat
import com.woicerec.app.data.ThemeMode
import com.woicerec.app.data.TranscriptFont
import com.woicerec.app.ml.DownloadableModel
import com.woicerec.app.ml.ModelManager
import com.woicerec.app.ml.ModelState
import com.woicerec.app.ui.ModelCard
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
        Choice("Formato", RecordFormat.entries, s.format, { it.name }) { v -> set { it.copy(format = v) } }
        Text(
            if (s.format == RecordFormat.M4A) {
                "Liviano y fácil de compartir."
            } else {
                "Sin comprimir, para editar el audio. Si la app se cierra de golpe, se recupera lo grabado."
            } + " Cerca de ${s.quality.megabytesPerHour(s.format)} MB por hora.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Section("Transcripción")
        Choice("Modelo de transcripción", AsrModel.entries, s.asrModel, { it.label }) { v ->
            set { it.copy(asrModel = v) }
        }
        ModelCard(ModelManager.CANARY_180M, "Recomendado: el más liviano, y rápido. Español e inglés.")
        ModelCard(
            ModelManager.PARAKEET_V3,
            "El más preciso y rápido en las pruebas en PC. Usa cerca de 1,6 GB de memoria: " +
                "puede fallar en teléfonos modestos.",
        )
        ModelCard(ModelManager.WHISPER_SMALL, "Menos preciso y más lento. Sirve para otros idiomas.")
        if (s.asrModel == AsrModel.PARAKEET_V3) {
            Text(
                "Idioma: Parakeet lo detecta solo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // Canary no tiene detección automática.
            val canary = s.asrModel == AsrModel.CANARY_180M
            val languages = if (canary) listOf("es", "en") else listOf("es", "en", "auto")
            val language = if (canary && s.language == "auto") "es" else s.language
            Choice("Idioma", languages, language, { it }) { v -> set { it.copy(language = v) } }
        }
        Toggle("Transcribir al terminar de grabar", s.autoTranscribe) { v -> set { it.copy(autoTranscribe = v) } }
        Toggle("Etiquetar sonidos sin voz", s.soundTags) { v -> set { it.copy(soundTags = v) } }

        Section("Supresión de ruido")
        Choice("Modelo de supresión", NoiseModel.entries, s.noiseModel, { it.label }) { v -> set { it.copy(noiseModel = v) } }
        Choice("Intensidad", NoiseLevel.entries, s.noiseLevel, { it.label }) { v ->
            set { it.copy(noiseLevel = v) }
        }
        Text(
            if (s.noiseModel == NoiseModel.FAST) {
                "Funciona en casi cualquier teléfono."
            } else {
                "Quita más ruido, pero usa más del doble de procesador."
            } + " Se aplica al reproducir y no cambia el archivo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Section("Ayuda")
        TextButton(onClick = { set { it.copy(onboardingDone = false) } }) { Text("Ver el tutorial de nuevo") }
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
private val AsrModel.label get() = when (this) {
    AsrModel.CANARY_180M -> "Canary"
    AsrModel.WHISPER_SMALL -> "Whisper small"
    AsrModel.PARAKEET_V3 -> "Parakeet v3"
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
