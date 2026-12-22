package com.woicerec.app.ui.player

import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.woicerec.app.R
import com.woicerec.app.data.AnalysisStatus
import com.woicerec.app.data.Mark
import com.woicerec.app.data.NoiseLevel
import com.woicerec.app.data.NoiseModel
import com.woicerec.app.data.Segment
import com.woicerec.app.data.SegmentKind
import com.woicerec.app.export.TranscriptSharer
import com.woicerec.app.ml.ModelManager
import com.woicerec.app.ml.ModelState
import com.woicerec.app.ui.DeleteDialog
import com.woicerec.app.ui.EditPhraseDialog
import com.woicerec.app.ui.RenameDialog
import com.woicerec.app.ui.RetranscribeDialog
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.theme.SoundColor
import com.woicerec.app.ui.theme.toFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    recordingId: Long,
    /** Momento donde empezar, por ejemplo la frase encontrada al buscar. */
    startMs: Long,
    onBack: () -> Unit,
    vm: PlayerViewModel = viewModel(key = "player-$recordingId", factory = PlayerViewModel.factory(recordingId, startMs)),
) {
    val rec by vm.recording.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val modelState by vm.modelState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val title = rec?.recording?.title.orEmpty()
    if (renaming) {
        RenameDialog(title, onConfirm = { vm.rename(it); renaming = false }, onDismiss = { renaming = false })
    }
    if (deleting) {
        DeleteDialog(title, onConfirm = { deleting = false; vm.delete(onBack) }, onDismiss = { deleting = false })
    }

    var retranscribing by rememberSaveable { mutableStateOf(false) }
    if (retranscribing) {
        RetranscribeDialog(
            onConfirm = { retranscribing = false; vm.analyze() },
            onDismiss = { retranscribing = false },
        )
    }
    if (exporting) {
        ExportDialog(title, render = vm::export, onDismiss = { exporting = false })
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(rec?.recording?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
            },
            actions = {
                // Rehacer la transcripción, por ejemplo tras cambiar de modelo o de idioma.
                if (rec?.recording?.status == AnalysisStatus.DONE && modelState is ModelState.Ready) {
                    IconButton(onClick = {
                        if (rec?.segments.orEmpty().any { it.edited }) retranscribing = true else vm.analyze()
                    }) { Icon(Icons.Filled.Refresh, "Volver a transcribir") }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Más opciones") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        val hasText = rec?.recording?.status == AnalysisStatus.DONE &&
                            rec?.segments.orEmpty().any { it.kind == SegmentKind.SPEECH }
                        if (hasText) {
                            DropdownMenuItem(
                                text = { Text("Copiar transcripción") },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_copy), null) },
                                onClick = { menu = false; copyText(context, vm.plainText()) },
                            )
                            DropdownMenuItem(
                                text = { Text("Compartir como texto") },
                                leadingIcon = { Icon(Icons.Filled.Share, null) },
                                onClick = { menu = false; shareText(context, title, vm.plainText()) },
                            )
                            DropdownMenuItem(
                                text = { Text("Exportar archivo") },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_export), null) },
                                onClick = { menu = false; exporting = true },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Compartir audio") },
                            leadingIcon = { Icon(Icons.Filled.Share, null) },
                            onClick = {
                                menu = false
                                rec?.recording?.let { TranscriptSharer.shareAudio(context, it.title, it.filePath) }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Renombrar") },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menu = false; renaming = true },
                        )
                        DropdownMenuItem(
                            text = { Text("Borrar", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; deleting = true },
                        )
                    }
                }
            },
        )

        TabRow(selectedTabIndex = tab) {
            Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Transcripción") })
            Tab(tab == 1, onClick = { tab = 1 }, text = { Text("Sonidos") })
        }

        val segments = rec?.segments.orEmpty()
        val shown = segments.filter { it.kind == if (tab == 0) SegmentKind.SPEECH else SegmentKind.SOUND }
        Column(Modifier.weight(1f)) {
            val status = rec?.recording?.status
            val modelReady = modelState is ModelState.Ready
            when {
                status == AnalysisStatus.PROCESSING ->
                    Placeholder("Transcribiendo… ${rec?.recording?.progress ?: 0}%")
                status in listOf(AnalysisStatus.NEEDS_MODEL, AnalysisStatus.FAILED, AnalysisStatus.PENDING) ->
                    Column(Modifier.padding(24.dp)) {
                        Text(
                            when {
                                !modelReady -> "Descarga ${ModelManager.forAsr(settings.asrModel).label} en Ajustes para transcribir esta grabación."
                                status == AnalysisStatus.FAILED -> "No se pudo transcribir esta grabación."
                                else -> "Esta grabación no está transcrita."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (modelReady) {
                            Button(onClick = vm::analyze, modifier = Modifier.padding(top = 12.dp)) {
                                Text("Transcribir ahora")
                            }
                        }
                    }
                shown.isEmpty() ->
                    Placeholder(if (tab == 0) "No se detectó voz" else "Sin sonidos detectados")
                else -> Transcript(
                    title = title,
                    segments = shown,
                    positionMs = ui.positionMs,
                    fontFamily = settings.font.toFamily(),
                    fontScale = settings.fontScale,
                    onSeek = vm::seekTo,
                    onEdit = { id, text -> vm.editPhrase(id, text) },
                )
            }
        }

        Marks(rec?.marks.orEmpty(), onSeek = vm::seekTo)

        Controls(
            ui = ui,
            segments = segments,
            noiseLevel = settings.noiseLevel,
            noiseModel = settings.noiseModel,
            onSeek = vm::seekTo,
            onToggle = vm::togglePlay,
            onSkip = vm::skip,
            onSpeed = vm::cycleSpeed,
            onVoiceOnly = vm::toggleVoiceOnly,
            onNoise = { vm.cycleNoise() },
        )
    }
}

@Composable
private fun Placeholder(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
}

private fun copyText(context: Context, text: String) {
    if (!TranscriptSharer.copy(context, text)) {
        Toast.makeText(context, TOO_LONG, Toast.LENGTH_LONG).show()
    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        // Desde Android 13 el sistema ya avisa que se copió.
        Toast.makeText(context, "Texto copiado", Toast.LENGTH_SHORT).show()
    }
}

private fun shareText(context: Context, title: String, text: String) {
    if (!TranscriptSharer.shareText(context, title, text)) {
        Toast.makeText(context, TOO_LONG, Toast.LENGTH_LONG).show()
    }
}

private const val TOO_LONG = "La transcripción es muy larga. Usa «Exportar archivo»."

/** Momentos marcados al grabar. Tocar uno salta ahí. */
@Composable
private fun Marks(marks: List<Mark>, onSeek: (Long) -> Unit) {
    if (marks.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(marks.sortedBy { it.positionMs }, key = { it.id }) { m ->
            AssistChip(
                onClick = { onSeek(m.positionMs) },
                label = { Text(formatDuration(m.positionMs)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_flag), "Marca", Modifier.size(16.dp)) },
            )
        }
    }
}

/**
 * Transcripción como chat: una burbuja por frase, todas a la izquierda (no hay
 * "mensajes propios"). Los sonidos van al centro, como avisos del chat.
 * La frase actual se resalta; tocar una salta a ese momento y mantenerla
 * presionada permite copiarla, compartirla o corregirla.
 */
@Composable
private fun Transcript(
    title: String,
    segments: List<Segment>,
    positionMs: Long,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    fontScale: Float,
    onSeek: (Long) -> Unit,
    onEdit: (Long, String) -> Unit,
) {
    val listState = rememberLazyListState()
    val currentIndex = segments.indexOfFirst { positionMs in it.startMs until it.endMs }
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) listState.animateScrollToItem(currentIndex)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        itemsIndexed(segments, key = { _, s -> s.id }) { i, seg ->
            val active = i == currentIndex
            if (seg.kind == SegmentKind.SOUND) {
                SoundNotice(seg, active, onSeek)
            } else {
                Bubble(title, seg, active, fontFamily, fontScale, onSeek, onEdit)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    title: String,
    seg: Segment,
    active: Boolean,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    fontScale: Float,
    onSeek: (Long) -> Unit,
    onEdit: (Long, String) -> Unit,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    if (editing) {
        EditPhraseDialog(seg.text, onConfirm = { editing = false; onEdit(seg.id, it) }, onDismiss = { editing = false })
    }
    val accent = MaterialTheme.colorScheme.primary
    val fill = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    // Esquina superior izquierda recta: la "cola" de la burbuja, como en un chat.
    val shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Column(
            Modifier
                .widthIn(max = maxWidth * 0.88f)
                .clip(shape)
                .background(fill)
                .then(if (active) Modifier.border(1.5.dp, accent, shape) else Modifier)
                .combinedClickable(
                    onLongClickLabel = "Copiar, compartir o editar",
                    onLongClick = { menu = true },
                    onClick = { onSeek(seg.startMs) },
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                seg.text,
                fontFamily = fontFamily,
                fontSize = (16 * fontScale).sp,
                lineHeight = (22 * fontScale).sp,
            )
            Text(
                formatDuration(seg.startMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Copiar frase") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_copy), null) },
                onClick = { menu = false; copyText(context, seg.text) },
            )
            DropdownMenuItem(
                text = { Text("Compartir frase") },
                leadingIcon = { Icon(Icons.Filled.Share, null) },
                onClick = { menu = false; shareText(context, title, seg.text) },
            )
            DropdownMenuItem(
                text = { Text("Editar frase") },
                leadingIcon = { Icon(Icons.Filled.Edit, null) },
                onClick = { menu = false; editing = true },
            )
        }
    }
}

/** Sonido sin voz: aviso centrado, como los mensajes del sistema en un chat. */
@Composable
private fun SoundNotice(seg: Segment, active: Boolean, onSeek: (Long) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(
            "${formatDuration(seg.startMs)} · ${seg.text}",
            style = MaterialTheme.typography.labelMedium,
            color = SoundColor,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(SoundColor.copy(alpha = if (active) 0.25f else 0.10f))
                .clickable { onSeek(seg.startMs) }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun Controls(
    ui: PlaybackUi,
    segments: List<Segment>,
    noiseLevel: NoiseLevel,
    noiseModel: NoiseModel,
    onSeek: (Long) -> Unit,
    onToggle: () -> Unit,
    onSkip: (Long) -> Unit,
    onSpeed: () -> Unit,
    onVoiceOnly: () -> Unit,
    onNoise: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Timeline(ui.positionMs, ui.durationMs, segments, onSeek)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(ui.positionMs), style = MaterialTheme.typography.labelMedium)
            Text(formatDuration(ui.durationMs), style = MaterialTheme.typography.labelMedium)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = ui.speed != 1f, onClick = onSpeed, label = { Text("${ui.speed}×") })
            FilterChip(selected = ui.voiceOnly, onClick = onVoiceOnly, label = { Text("Solo voz") })
            FilterChip(
                selected = noiseLevel != NoiseLevel.OFF,
                onClick = onNoise,
                label = {
                    Text(
                        when (noiseLevel) {
                            NoiseLevel.OFF -> "Reducir ruido"
                            NoiseLevel.LIGHT -> "Ruido: suave"
                            NoiseLevel.STRONG -> "Ruido: fuerte"
                        },
                    )
                },
            )
        }
        if (noiseLevel != NoiseLevel.OFF) {
            Text(
                when (ui.noiseWarning) {
                    NoiseWarning.FAILED -> "No se pudo cargar el supresor de ruido."
                    NoiseWarning.TOO_SLOW ->
                        if (noiseModel == NoiseModel.QUALITY) {
                            "El audio puede cortarse. En Ajustes, elige el modelo Rápido."
                        } else {
                            "El audio puede cortarse: baja la velocidad o apaga la reducción de ruido."
                        }
                    null -> "Modelo ${noiseModel.label} · el archivo original no cambia"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (ui.noiseWarning == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onSkip(-10_000) }) { Icon(painterResource(R.drawable.ic_replay10), "Retroceder 10 s") }
            FilledIconButton(onClick = onToggle, modifier = Modifier.size(64.dp)) {
                if (ui.playing) {
                    Icon(painterResource(R.drawable.ic_pause), "Pausar", Modifier.size(32.dp))
                } else {
                    Icon(Icons.Filled.PlayArrow, "Reproducir", Modifier.size(32.dp))
                }
            }
            IconButton(onClick = { onSkip(10_000) }) { Icon(painterResource(R.drawable.ic_forward10), "Avanzar 10 s") }
        }
    }
}

val NoiseModel.label: String
    get() = when (this) {
        NoiseModel.FAST -> "Rápido"
        NoiseModel.QUALITY -> "Mayor calidad"
    }
