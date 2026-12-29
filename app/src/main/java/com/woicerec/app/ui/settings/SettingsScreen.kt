package com.woicerec.app.ui.settings

import com.woicerec.app.update.UpdateState
import com.woicerec.app.ml.ModelState
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woicerec.app.R
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.data.AppSettings
import com.woicerec.app.data.AsrModel
import com.woicerec.app.data.LANGUAGES
import com.woicerec.app.data.AudioQuality
import com.woicerec.app.data.BackupState
import com.woicerec.app.data.NoiseLevel
import com.woicerec.app.data.NoiseModel
import com.woicerec.app.data.RecordFormat
import com.woicerec.app.data.ThemeMode
import com.woicerec.app.data.TranscriptFont
import com.woicerec.app.ml.ModelManager
import com.woicerec.app.ui.BigTitle
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonGroup
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.ui.CircleButton
import com.woicerec.app.ui.GroupButton
import com.woicerec.app.ui.GroupCard
import com.woicerec.app.ui.GroupGap
import com.woicerec.app.ui.ModelCard
import com.woicerec.app.ui.formatDate
import com.woicerec.app.ui.groupShape
import com.woicerec.app.ui.player.label
import com.woicerec.app.ui.theme.toFamily
import kotlinx.coroutines.launch

/** Categorías de Ajustes. */
enum class SettingsPage(val title: String) {
    APPEARANCE("Apariencia"),
    LOGO("Logo"),
    RECORDING("Grabación"),
    TRANSCRIPTION("Transcripción"),
    NOISE("Reducción de ruido"),
    BACKUP("Copia de seguridad"),
    STORAGE("Espacio usado"),
    PERMISSIONS("Permisos"),
    UPDATE("Actualizaciones"),
    HELP("Ayuda"),
}

private typealias SetSettings = ((AppSettings) -> AppSettings) -> Unit

/** Lista de categorías; cada una muestra su valor actual. */
@Composable
fun SettingsScreen(padding: PaddingValues, onOpen: (SettingsPage) -> Unit) {
    val (s, _) = rememberSettings() ?: return
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
    ) {
        BigTitle("Ajustes", Modifier.padding(start = 8.dp, top = 20.dp, bottom = 20.dp))
        SettingsPage.entries.forEachIndexed { i, page ->
            Surface(
                onClick = { onOpen(page) },
                shape = groupShape(i, SettingsPage.entries.size),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 15.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(46.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(page.icon(), null, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
                    Column(Modifier.weight(1f)) {
                        Text(page.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            page.summary(s),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            }
        }
    }
}

/** Una categoría de Ajustes. */
@Composable
fun SettingsPageScreen(page: SettingsPage, padding: PaddingValues, onBack: () -> Unit) {
    val (s, set) = rememberSettings() ?: return
    val cards = when (page) {
        SettingsPage.APPEARANCE -> appearance(s, set)
        SettingsPage.LOGO -> logo(s, set)
        SettingsPage.RECORDING -> recording(s, set)
        SettingsPage.TRANSCRIPTION -> transcription(s, set)
        SettingsPage.NOISE -> noise(s, set)
        SettingsPage.BACKUP -> backup(s)
        SettingsPage.STORAGE -> storage(s)
        SettingsPage.PERMISSIONS -> permissions()
        SettingsPage.UPDATE -> update()
        SettingsPage.HELP -> help(set)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
    ) {
        Row(
            Modifier.padding(top = 12.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton("Volver", onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
            Text(page.title, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        }
        cards.forEachIndexed { i, card -> GroupCard(i, cards.size, card) }
    }
}

private typealias SettingCard = @Composable ColumnScope.() -> Unit

private fun appearance(s: AppSettings, set: SetSettings): List<SettingCard> = listOf(
    { Choice("Tema", ThemeMode.entries, s.theme, { it.label }) { v -> set { it.copy(theme = v) } } },
    {
        Toggle("Negro AMOLED", "Fondo negro puro cuando el tema es oscuro.", s.amoled) { v -> set { it.copy(amoled = v) } }
    },
    { PaletteCard(s, set) },
    { BackdropCard(s, set) },
    {
        // "Redondeada" se veía igual que la normal.
        val fonts = TranscriptFont.entries - TranscriptFont.ROUNDED
        val font = if (s.font == TranscriptFont.ROUNDED) TranscriptFont.SANS else s.font
        Choice("Letra de la transcripción", fonts, font, { it.label }) { v -> set { it.copy(font = v) } }
    },
    {
        CardTitle("Tamaño de letra: ${(s.fontScale * 100).toInt()}%")
        Slider(
            value = s.fontScale,
            onValueChange = { v -> set { it.copy(fontScale = v) } },
            valueRange = 0.8f..1.6f,
            steps = 7,
            modifier = Modifier.semantics { contentDescription = "Tamaño de letra" },
        )
        Text(
            "Así se verán las frases de tus transcripciones.",
            fontFamily = s.font.toFamily(),
            fontSize = (16 * s.fontScale).sp,
            lineHeight = (22 * s.fontScale).sp,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(22.dp, 22.dp, 22.dp, 8.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
        )
    },
)

private fun logo(s: AppSettings, set: SetSettings): List<SettingCard> = listOf(
    { LogoIconCard() },
    { LogoCustomCard(s, set) },
)

private fun permissions(): List<SettingCard> = AppPermission.entries.map<AppPermission, SettingCard> { p -> { PermissionCard(p) } }

private fun recording(s: AppSettings, set: SetSettings): List<SettingCard> = listOf(
    {
        Choice("Formato", RecordFormat.entries, s.format, { it.name }) { v -> set { it.copy(format = v) } }
        Note(
            if (s.format == RecordFormat.M4A) {
                "Liviano y fácil de compartir."
            } else {
                "Sin comprimir, para editar el audio. Si la app se cierra de golpe, se recupera lo grabado."
            },
        )
    },
    {
        Choice("Calidad", AudioQuality.entries, s.quality, { it.label }) { v -> set { it.copy(quality = v) } }
        Note("Cerca de ${s.quality.megabytesPerHour(s.format)} MB por hora. La baja alcanza para voz.")
    },
    {
        Toggle("Transcribir al terminar", "Empieza apenas detienes la grabación.", s.autoTranscribe) { v ->
            set { it.copy(autoTranscribe = v) }
        }
    },
    {
        val context = LocalContext.current
        val allowed = isGranted(AppPermission.OVERLAY)
        Toggle("Burbuja al salir de la app", "Aparece si estás grabando y abres otra app.", s.bubbleOnLeave) { v ->
            set { it.copy(bubbleOnLeave = v) }
            if (v && !allowed) AppPermission.OVERLAY.openSettings(context)
        }
        if (s.bubbleOnLeave && !allowed) {
            Note("Falta el permiso Mostrar sobre otras apps.")
            BouncyButton(
                { AppPermission.OVERLAY.openSettings(context) },
                Modifier.fillMaxWidth().padding(top = 12.dp),
            ) { ButtonText("Abrir los ajustes del teléfono") }
        }
    },
)

private fun transcription(s: AppSettings, set: SetSettings): List<SettingCard> = listOf(
    {
        CardTitle("Modelo")
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AsrModel.entries.forEach { m ->
                ModelCard(
                    ModelManager.forAsr(m),
                    m.description,
                    selected = m == s.asrModel,
                    onSelect = { set { it.copy(asrModel = m) } },
                )
            }
        }
        Note("Todo ocurre en el teléfono. Internet solo se usa para descargar el modelo y las actualizaciones.")
    },
    {
        if (s.asrModel == AsrModel.PARAKEET_V3) {
            CardTitle("Idioma")
            Note("Parakeet lo detecta solo.")
        } else {
            // Canary no tiene detección automática.
            Choice("Idioma", LANGUAGES, s.language, ::languageLabel) { v -> set { it.copy(language = v) } }
        }
    },
)

private fun noise(s: AppSettings, set: SetSettings): List<SettingCard> = listOf(
    {
        Choice("Modelo", NoiseModel.entries, s.noiseModel, { it.label }) { v -> set { it.copy(noiseModel = v) } }
        Note(
            if (s.noiseModel == NoiseModel.FAST) {
                "Funciona en casi cualquier teléfono."
            } else {
                "Quita más ruido, pero usa más del doble de procesador."
            },
        )
    },
    {
        Choice("Intensidad", NoiseLevel.entries, s.noiseLevel, { it.label }) { v -> set { it.copy(noiseLevel = v) } }
        Note("Se aplica al reproducir y no cambia el archivo.")
    },
)

private fun update(): List<SettingCard> = listOf(
    {
        UpdateCard()
        Note(
            "La app busca versiones nuevas una vez al día, al abrirla. Para eso consulta GitHub, que ve tu dirección IP " +
                "como cualquier sitio web. No se envía nada tuyo ni de tus grabaciones, y solo se descarga si tú lo pides.",
        )
    },
)

/** El avance va primero, solo cuando hay algo que mostrar. */
@Composable
private fun backup(s: AppSettings): List<SettingCard> {
    val state by (LocalContext.current.applicationContext as WoiceRecApp).container.backup.state.collectAsStateWithLifecycle()
    return buildList {
        if (state != BackupState.Idle) add { BackupStatusCard() }
        add { SaveBackupCard(s) }
        add { RestoreBackupCard() }
    }
}

/** Los modelos que sobran aparecen solo si están descargados. */
@Composable
private fun storage(s: AppSettings): List<SettingCard> {
    val c = (LocalContext.current.applicationContext as WoiceRecApp).container
    val selected = ModelManager.forAsr(s.asrModel)
    val unused = ModelManager.ALL.filter { it != selected }.filter {
        val state by c.models.state(it).collectAsStateWithLifecycle()
        state == ModelState.Ready
    }
    // Los modelos no avisan al medidor: se mide de nuevo cuando se borra uno.
    val usage by remember(unused) { c.storageUsage() }.collectAsStateWithLifecycle(null)
    return buildList {
        add { StorageCard(usage) }
        usage?.takeIf { it.trashCount > 0 }?.let { u -> add { EmptyTrashCard(u) } }
        unused.forEach { m -> add { UnusedModelCard(m) } }
    }
}

private fun help(set: SetSettings): List<SettingCard> = listOf(
    {
        CardTitle("Tutorial")
        Note("Un recorrido corto por la app.")
        BouncyButton(
            { set { it.copy(onboardingDone = false) } },
            Modifier.fillMaxWidth().padding(top = 12.dp),
            container = MaterialTheme.colorScheme.primary,
            content = MaterialTheme.colorScheme.onPrimary,
        ) { ButtonText("Ver el tutorial de nuevo") }
    },
    {
        CardTitle("Privacidad")
        Note("Los audios y las transcripciones se quedan en tu teléfono y no entran en la copia de Android en la nube. Para respaldarlos, usa Ajustes → Copia de seguridad.")
    },
    { LicensesCard() },
)

/** null hasta leer los ajustes, para no mostrar un instante los valores por defecto. */
@Composable
private fun rememberSettings(): Pair<AppSettings, SetSettings>? {
    val repo = (LocalContext.current.applicationContext as WoiceRecApp).container.settings
    val s by repo.settings.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    return s?.let { it to { f -> scope.launch { repo.update(f) } } }
}

@Composable
internal fun CardTitle(text: String) {
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
internal fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp),
    )
}

@Composable
internal fun <T> Choice(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    CardTitle(title)
    ButtonGroup(options.map { o -> GroupButton(label(o), o == selected, { onSelect(o) }) }, Modifier.padding(top = 12.dp))
}

@Composable
private fun Toggle(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            CardTitle(title)
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsPage.icon(): Painter = when (this) {
    SettingsPage.APPEARANCE -> painterResource(R.drawable.ic_palette)
    SettingsPage.LOGO -> painterResource(R.drawable.ic_logo)
    SettingsPage.RECORDING -> painterResource(R.drawable.ic_mic)
    SettingsPage.TRANSCRIPTION -> painterResource(R.drawable.ic_chat)
    SettingsPage.NOISE -> painterResource(R.drawable.ic_noise)
    SettingsPage.BACKUP -> painterResource(R.drawable.ic_export)
    SettingsPage.STORAGE -> painterResource(R.drawable.ic_storage)
    SettingsPage.PERMISSIONS -> rememberVectorPainter(Icons.Filled.Lock)
    SettingsPage.UPDATE -> painterResource(R.drawable.ic_download)
    SettingsPage.HELP -> rememberVectorPainter(Icons.Filled.Info)
}

@Composable
private fun SettingsPage.summary(s: AppSettings): String = when (this) {
    SettingsPage.APPEARANCE -> "${s.palette.label} · ${s.theme.label}"
    SettingsPage.LOGO -> "Ícono de la app y acceso con tus colores"
    SettingsPage.RECORDING -> "${s.format.name} · Calidad ${s.quality.label.lowercase()}"
    SettingsPage.TRANSCRIPTION ->
        if (s.asrModel == AsrModel.PARAKEET_V3) s.asrModel.label else "${s.asrModel.label} · ${languageLabel(s.language)}"
    SettingsPage.NOISE -> if (s.noiseLevel == NoiseLevel.OFF) "Apagada" else "${s.noiseLevel.label} · ${s.noiseModel.label}"
    SettingsPage.BACKUP -> if (s.lastBackupAt == 0L) "Aún no guardas ninguna" else "Última: ${formatDate(s.lastBackupAt)}"
    SettingsPage.STORAGE -> "Grabaciones, papelera y modelos"
    SettingsPage.PERMISSIONS -> permissionsSummary()
    SettingsPage.UPDATE -> {
        val update by (LocalContext.current.applicationContext as WoiceRecApp).container.updater.state.collectAsStateWithLifecycle()
        (update as? UpdateState.Available)?.let { "Versión ${it.release.version} disponible" } ?: "Se buscan solas al abrir la app"
    }
    SettingsPage.HELP -> "Tutorial, privacidad y licencias"
}

private fun languageLabel(code: String) = if (code == "en") "Inglés" else "Español"

private val TranscriptFont.label get() = when (this) {
    TranscriptFont.SANS, TranscriptFont.ROUNDED -> "Normal"
    TranscriptFont.SERIF -> "Serif"
    TranscriptFont.MONO -> "Mono"
}
private val ThemeMode.label get() = when (this) {
    ThemeMode.SYSTEM -> "Sistema"
    ThemeMode.LIGHT -> "Claro"
    ThemeMode.DARK -> "Oscuro"
}
private val AsrModel.label get() = when (this) {
    AsrModel.CANARY_180M -> "Canary"
    AsrModel.PARAKEET_V3 -> "Parakeet v3"
}
private val AsrModel.description get() = when (this) {
    AsrModel.CANARY_180M -> "Recomendado: el más liviano, y rápido. Español e inglés."
    AsrModel.PARAKEET_V3 ->
        "El más preciso y rápido en las pruebas en PC. Usa cerca de 1,6 GB de memoria: puede fallar en teléfonos modestos."
}

val AudioQuality.label get() = when (this) {
    AudioQuality.LOW -> "Baja"
    AudioQuality.STANDARD -> "Estándar"
    AudioQuality.HIGH -> "Alta"
}
private val NoiseLevel.label get() = when (this) {
    NoiseLevel.OFF -> "Apagada"
    NoiseLevel.LIGHT -> "Suave"
    NoiseLevel.STRONG -> "Fuerte"
}
