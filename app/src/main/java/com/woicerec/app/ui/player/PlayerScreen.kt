package com.woicerec.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.woicerec.app.R
import com.woicerec.app.data.AnalysisStatus
import com.woicerec.app.data.NoiseLevel
import com.woicerec.app.data.NoiseModel
import com.woicerec.app.data.Segment
import com.woicerec.app.data.SegmentKind
import com.woicerec.app.ml.ModelState
import com.woicerec.app.ui.DeleteDialog
import com.woicerec.app.ui.RenameDialog
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.theme.SoundColor
import com.woicerec.app.ui.theme.toFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    recordingId: Long,
    onBack: () -> Unit,
    vm: PlayerViewModel = viewModel(key = "player-$recordingId", factory = PlayerViewModel.factory(recordingId)),
) {
    val rec by vm.recording.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val modelState by vm.modelState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val title = rec?.recording?.title.orEmpty()
    if (renaming) {
        RenameDialog(title, onConfirm = { vm.rename(it); renaming = false }, onDismiss = { renaming = false })
    }
    if (deleting) {
        DeleteDialog(title, onConfirm = { deleting = false; vm.delete(onBack) }, onDismiss = { deleting = false })
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(rec?.recording?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
            },
            actions = {
                // Rehacer la transcripción, por ejemplo tras activar hablantes o cambiar de idioma.
                if (rec?.recording?.status == AnalysisStatus.DONE && modelState is ModelState.Ready) {
                    IconButton(onClick = vm::analyze) { Icon(Icons.Filled.Refresh, "Volver a transcribir") }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Más opciones") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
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
                                !modelReady -> "Descarga el modelo de transcripción en Ajustes para transcribir esta grabación."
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
                    segments = shown,
                    positionMs = ui.positionMs,
                    fontFamily = settings.font.toFamily(),
                    fontScale = settings.fontScale,
                    onSeek = vm::seekTo,
                )
            }
        }

        Controls(
            ui = ui,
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

/** Lista de frases. La frase actual se resalta y tocar una salta a ese momento. */
@Composable
private fun Transcript(
    segments: List<Segment>,
    positionMs: Long,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    fontScale: Float,
    onSeek: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    val currentIndex = segments.indexOfFirst { positionMs in it.startMs until it.endMs }
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) listState.animateScrollToItem(currentIndex)
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        itemsIndexed(segments, key = { _, s -> s.id }) { i, seg ->
            val active = positionMs in seg.startMs until seg.endMs
            // Nombre del hablante solo cuando cambia respecto de la frase anterior.
            if (seg.speaker != null && seg.speaker != segments.getOrNull(i - 1)?.speaker) {
                Text(
                    seg.speaker,
                    style = MaterialTheme.typography.labelMedium,
                    color = speakerColor(seg.speaker),
                    modifier = Modifier.padding(start = 56.dp, top = 8.dp),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(
                        if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        RoundedCornerShape(8.dp),
                    )
                    .clickable { onSeek(seg.startMs) }
                    .padding(8.dp),
            ) {
                Text(
                    formatDuration(seg.startMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (seg.kind == SegmentKind.SOUND) SoundColor else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(48.dp).padding(top = 2.dp),
                )
                if (seg.speaker != null) {
                    Box(
                        Modifier
                            .padding(end = 8.dp, top = 3.dp)
                            .size(width = 3.dp, height = (18 * fontScale).dp)
                            .background(speakerColor(seg.speaker), RoundedCornerShape(2.dp)),
                    )
                }
                Text(
                    seg.text,
                    fontFamily = fontFamily,
                    fontSize = (16 * fontScale).sp,
                    lineHeight = (22 * fontScale).sp,
                )
            }
        }
    }
}

@Composable
private fun Controls(
    ui: PlaybackUi,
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
        Slider(
            value = ui.positionMs.toFloat(),
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..ui.durationMs.coerceAtLeast(1).toFloat(),
        )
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
                "${noiseModel.label} en el teléfono · el archivo original no cambia",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

private val SpeakerPalette = listOf(
    Color(0xFF3949AB), Color(0xFF00897B), Color(0xFFD81B60), Color(0xFFF4511E),
    Color(0xFF8E24AA), Color(0xFF6D4C41), Color(0xFF039BE5), Color(0xFF7CB342),
)

/** Color estable por hablante: "Hablante 1" siempre del mismo color. */
private fun speakerColor(name: String): Color {
    val n = name.filter { it.isDigit() }.toIntOrNull() ?: name.hashCode()
    return SpeakerPalette[Math.floorMod(n - 1, SpeakerPalette.size)]
}

val NoiseModel.label: String
    get() = when (this) {
        NoiseModel.RNNOISE -> "RNNoise"
        NoiseModel.DEEPFILTERNET -> "DeepFilterNet3"
        NoiseModel.ANDROID_BUILTIN -> "Filtro de Android"
    }
