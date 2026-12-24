package com.woicerec.app.ui.player

import com.woicerec.app.ui.CancelAnalysisButton
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.woicerec.app.R
import com.woicerec.app.data.AnalysisStatus
import com.woicerec.app.data.IndexedText
import com.woicerec.app.data.Mark
import com.woicerec.app.data.NoiseLevel
import com.woicerec.app.data.NoiseModel
import com.woicerec.app.data.Segment
import com.woicerec.app.data.SegmentKind
import com.woicerec.app.data.TextMatch
import com.woicerec.app.data.TextSearch
import com.woicerec.app.export.TranscriptSharer
import com.woicerec.app.ml.ModelManager
import com.woicerec.app.ml.ModelState
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonGroup
import com.woicerec.app.ui.CircleButton
import com.woicerec.app.ui.DeleteDialog
import com.woicerec.app.ui.EditPhraseDialog
import com.woicerec.app.ui.GroupButton
import com.woicerec.app.ui.GroupGap
import com.woicerec.app.ui.RenameDialog
import com.woicerec.app.ui.RetranscribeDialog
import com.woicerec.app.ui.formatDate
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.groupShape
import com.woicerec.app.ui.theme.toFamily
import kotlinx.coroutines.launch

@Composable
fun PlayerScreen(
    recordingId: Long,
    /** Momento donde empezar, por ejemplo la frase encontrada al buscar; null para seguir donde quedó. */
    startMs: Long?,
    onBack: () -> Unit,
    vm: PlayerViewModel = viewModel(key = "player-$recordingId", factory = PlayerViewModel.factory(recordingId, startMs)),
) {
    val rec by vm.recording.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val modelState by vm.modelState.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val title = rec?.recording?.title.orEmpty()
    val status = rec?.recording?.status
    val segments = rec?.segments.orEmpty()
    val shown = remember(segments) { segments.filter { it.kind == SegmentKind.SPEECH } }
    // También si volver a transcribir falló o se interrumpió: la transcripción anterior sigue guardada.
    val hasText = shown.isNotEmpty() && status != AnalysisStatus.PROCESSING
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

    val retranscribe = { if (segments.any { it.edited }) retranscribing = true else vm.analyze() }

    if (menu) {
        ActionSheet(
            title,
            buildList {
                if (hasText) {
                    add("Copiar transcripción" to { copyText(context, vm.plainText()) })
                    add("Compartir como texto" to { shareText(context, title, vm.plainText()) })
                    add("Exportar archivo" to { exporting = true })
                }
                add("Compartir audio" to {
                    rec?.recording?.let { TranscriptSharer.shareAudio(context, it.title, it.filePath) }
                })
                // Por ejemplo, tras cambiar de modelo o de idioma.
                if ((hasText || status == AnalysisStatus.DONE) && modelState is ModelState.Ready) {
                    add("Volver a transcribir" to retranscribe)
                }
                add("Renombrar" to { renaming = true })
                add("Borrar" to { deleting = true })
            },
            onDismiss = { menu = false },
        )
    }

    val listState = rememberLazyListState()
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    /** Frase que se veía al abrir la búsqueda: se empieza desde ahí y no desde el principio. */
    var searchFrom by rememberSaveable { mutableIntStateOf(0) }
    val searching = searchOpen && hasText
    /** La lista acompaña al audio hasta que el usuario la mueve para leer otra parte. */
    var following by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) following = false }
    }
    val seekTo: (Long) -> Unit = { following = true; vm.seekTo(it) }
    val indexed = remember(shown, searching) { if (searching) shown.map { IndexedText(it.text) } else emptyList() }
    val matches = remember(indexed, query) { TextSearch.allMatches(indexed, query) }
    // Corregir una frase puede dejar menos coincidencias.
    val currentMatch = matches.getOrNull(chosen.coerceAtMost(matches.lastIndex))
    LaunchedEffect(currentMatch) { currentMatch?.let { listState.animateScrollToItem(it.phrase) } }

    Column(Modifier.fillMaxSize().then(if (searching) Modifier.imePadding() else Modifier)) {
        if (searching) {
            TranscriptSearchBar(
                query = query,
                current = matches.indexOf(currentMatch),
                total = matches.size,
                onQuery = { text ->
                    query = text
                    chosen = TextSearch.allMatches(indexed, text).indexOfFirst { it.phrase >= searchFrom }.coerceAtLeast(0)
                },
                onStep = { step -> chosen = (matches.indexOf(currentMatch) + step).mod(matches.size) },
                onClose = { searchOpen = false; query = ""; chosen = 0 },
            )
        } else Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton("Volver", onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                rec?.recording?.let {
                    Text(
                        formatDate(it.createdAt),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (hasText) {
                CircleButton(
                    "Buscar en la transcripción",
                    { searchFrom = listState.firstVisibleItemIndex; following = false; searchOpen = true },
                ) { Icon(Icons.Filled.Search, null) }
            }
            CircleButton("Más opciones", { menu = true }) { Icon(Icons.Filled.MoreVert, null) }
        }

        Column(Modifier.weight(1f)) {
            val modelReady = modelState is ModelState.Ready
            when {
                status == AnalysisStatus.PROCESSING -> Column {
                    Placeholder("Transcribiendo… ${rec?.recording?.progress ?: 0}%")
                    CancelAnalysisButton(vm::cancelAnalysis, Modifier.padding(horizontal = 24.dp))
                }
                hasText -> {
                    if (status != AnalysisStatus.DONE) {
                        PreviousTranscript(status == AnalysisStatus.FAILED, retranscribe.takeIf { modelReady })
                    }
                    Transcript(
                        title = title,
                        segments = shown,
                        listState = listState,
                        following = following,
                        // Al buscar manda la coincidencia: seguir el audio la sacaría de la pantalla.
                        searching = searching,
                        matches = matches,
                        currentMatch = currentMatch,
                        positionMs = ui.positionMs,
                        fontFamily = settings.font.toFamily(),
                        fontScale = settings.fontScale,
                        onSeek = seekTo,
                        onFollow = { following = true },
                        onEdit = { id, text -> vm.editPhrase(id, text) },
                    )
                }
                status in listOf(AnalysisStatus.NEEDS_MODEL, AnalysisStatus.FAILED, AnalysisStatus.PENDING) ->
                    Column(Modifier.padding(24.dp)) {
                        Text(
                            when {
                                !modelReady -> "Descarga ${ModelManager.forAsr(settings.asrModel).label} en Ajustes para transcribir esta grabación."
                                status == AnalysisStatus.FAILED -> "No se pudo transcribir esta grabación."
                                else -> "Esta grabación no está transcrita."
                            },
                        )
                        if (modelReady) {
                            Button(onClick = vm::analyze, modifier = Modifier.padding(top = 12.dp)) {
                                Text("Transcribir ahora")
                            }
                        }
                    }
                else -> Placeholder("No se detectó voz")
            }
        }

        // Con el teclado abierto no caben los controles y la transcripción a la vez.
        val typing = searching && WindowInsets.ime.getBottom(LocalDensity.current) > 0
        if (!typing) Controls(
            ui = ui,
            segments = segments,
            marks = rec?.marks.orEmpty(),
            noiseLevel = settings.noiseLevel,
            noiseModel = settings.noiseModel,
            onSeek = seekTo,
            onToggle = vm::togglePlay,
            onSkip = { following = true; vm.skip(it) },
            onSpeed = vm::cycleSpeed,
            onVoiceOnly = vm::toggleVoiceOnly,
            onNoise = { vm.cycleNoise() },
        )
    }
}

/** Aviso sobre la transcripción: no se completó la última vez, y lo que se ve es la anterior. */
@Composable
private fun PreviousTranscript(failed: Boolean, onRetry: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (failed) "No se pudo volver a transcribir. Esta es la transcripción anterior."
            else "No se terminó de volver a transcribir. Esta es la transcripción anterior.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        if (onRetry != null) TextButton(onClick = onRetry) { Text("Reintentar") }
    }
}

@Composable
private fun Placeholder(text: String) {
    Text(text, modifier = Modifier.padding(24.dp))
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
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(marks.sortedBy { it.positionMs }, key = { it.id }) { m ->
            AssistChip(
                onClick = { onSeek(m.positionMs) },
                label = { Text(formatDuration(m.positionMs)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_flag), "Marca", Modifier.size(16.dp)) },
                shape = CircleShape,
            )
        }
    }
}

/**
 * Transcripción como chat: una burbuja por frase, todas a la izquierda (no hay
 * "mensajes propios").
 * La frase actual se resalta; tocar una salta a ese momento y mantenerla
 * presionada permite copiarla, compartirla o corregirla.
 */
@Composable
private fun Transcript(
    title: String,
    segments: List<Segment>,
    listState: LazyListState,
    /** Desplazarse sola hasta la frase que suena. */
    following: Boolean,
    searching: Boolean,
    matches: List<TextMatch>,
    currentMatch: TextMatch?,
    positionMs: Long,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    fontScale: Float,
    onSeek: (Long) -> Unit,
    onFollow: () -> Unit,
    onEdit: (Long, String) -> Unit,
) {
    val byPhrase = remember(matches) { matches.groupBy { it.phrase } }
    val currentIndex = segments.indexOfFirst { positionMs in it.startMs until it.endMs }
    // En una pausa sigue contando la última frase, para que el botón no aparezca y desaparezca.
    val lastIndex = segments.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
    LaunchedEffect(currentIndex, following, searching) {
        if (following && !searching && currentIndex >= 0) listState.animateScrollToItem(currentIndex)
    }
    val away by remember(lastIndex) {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.let { v -> v.isNotEmpty() && v.none { it.index == lastIndex } } }
    }
    /** La frase actual quedó más arriba de lo que se ve. */
    val above by remember(lastIndex) { derivedStateOf { listState.firstVisibleItemIndex > lastIndex } }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
        ) {
            itemsIndexed(segments, key = { _, s -> s.id }) { i, seg ->
                val active = i == currentIndex
                Bubble(title, seg, highlight(seg.text, byPhrase[i].orEmpty(), currentMatch, active), active, fontFamily, fontScale, onSeek, onEdit)
            }
        }
        if (!following && !searching && away) {
            CircleButton(
                "Volver a la frase actual",
                { onFollow(); scope.launch { listState.animateScrollToItem(lastIndex) } },
                Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                container = MaterialTheme.colorScheme.primary,
                content = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(if (above) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, Modifier.size(30.dp)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    title: String,
    seg: Segment,
    text: AnnotatedString,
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
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (active) colors.primary else colors.surfaceContainer, label = "burbuja")
    val ink by animateColorAsState(if (active) colors.onPrimary else colors.onSurface, label = "texto")
    val round by animateDpAsState(if (active) 28.dp else 22.dp, spring(dampingRatio = 0.5f, stiffness = 400f), label = "esquina")
    // Esquina inferior izquierda casi recta: la "cola" de la burbuja, como en un chat.
    val shape = RoundedCornerShape(round, round, round, 8.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Column(
            Modifier
                .widthIn(max = maxWidth * 0.88f)
                .clip(shape)
                .background(fill)
                .combinedClickable(
                    onLongClickLabel = "Copiar, compartir o editar",
                    onLongClick = { menu = true },
                    onClick = { onSeek(seg.startMs) },
                )
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            Text(
                text,
                color = ink,
                fontFamily = fontFamily,
                fontSize = (16 * fontScale).sp,
                lineHeight = (22 * fontScale).sp,
            )
            Text(
                formatDuration(seg.startMs),
                style = MaterialTheme.typography.labelMedium,
                color = if (active) ink else colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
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

@Composable
private fun Controls(
    ui: PlaybackUi,
    segments: List<Segment>,
    marks: List<Mark>,
    noiseLevel: NoiseLevel,
    noiseModel: NoiseModel,
    onSeek: (Long) -> Unit,
    onToggle: () -> Unit,
    onSkip: (Long) -> Unit,
    onSpeed: () -> Unit,
    onVoiceOnly: () -> Unit,
    onNoise: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp), color = colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 16.dp, bottom = 16.dp)) {
            if (ui.failed) {
                Text(
                    "No se pudo reproducir este audio. El archivo puede estar dañado.",
                    color = colors.error,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                )
            }
            Marks(marks, onSeek)
            Column(Modifier.padding(horizontal = 20.dp)) {
                Timeline(ui.positionMs, ui.durationMs, segments, marks, onSeek)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(ui.positionMs), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Text(formatDuration(ui.durationMs), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BouncyButton(
                        { onSkip(-10_000) },
                        Modifier.weight(1f),
                        shape = RoundedCornerShape(38.dp, 14.dp, 14.dp, 38.dp),
                        minHeight = 76.dp,
                        description = "Retroceder 10 segundos",
                    ) { Icon(painterResource(R.drawable.ic_replay10), null, Modifier.size(28.dp)) }
                    val corner by animateDpAsState(
                        if (ui.playing) 22.dp else 38.dp, spring(dampingRatio = 0.45f, stiffness = 400f), label = "botón",
                    )
                    BouncyButton(
                        onToggle,
                        Modifier.weight(1.7f),
                        shape = RoundedCornerShape(corner),
                        container = colors.primary,
                        content = colors.onPrimary,
                        minHeight = 76.dp,
                        description = if (ui.playing) "Pausar" else "Reproducir",
                    ) {
                        if (ui.playing) {
                            Icon(painterResource(R.drawable.ic_pause), null, Modifier.size(40.dp))
                        } else {
                            Icon(Icons.Filled.PlayArrow, null, Modifier.size(44.dp))
                        }
                    }
                    BouncyButton(
                        { onSkip(10_000) },
                        Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp, 38.dp, 38.dp, 14.dp),
                        minHeight = 76.dp,
                        description = "Avanzar 10 segundos",
                    ) { Icon(painterResource(R.drawable.ic_forward10), null, Modifier.size(28.dp)) }
                }
                ButtonGroup(
                    listOf(
                        GroupButton("Solo voz", ui.voiceOnly, onVoiceOnly),
                        GroupButton(
                            when (noiseLevel) {
                                NoiseLevel.OFF -> "Reducir ruido"
                                NoiseLevel.LIGHT -> "Ruido: suave"
                                NoiseLevel.STRONG -> "Ruido: fuerte"
                            },
                            noiseLevel != NoiseLevel.OFF,
                            onNoise,
                            weight = 1.2f,
                        ),
                        GroupButton("${ui.speed.toString().removeSuffix(".0").replace('.', ',')}×", ui.speed != 1f, onSpeed, weight = 0.6f),
                    ),
                    Modifier.padding(top = 8.dp),
                    exclusive = false,
                )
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
                        color = if (ui.noiseWarning == null) colors.onSurfaceVariant else colors.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/** Menú de la grabación: una hoja que sube desde abajo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionSheet(title: String, actions: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(GroupGap),
        ) {
            Text(
                title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
            )
            actions.forEachIndexed { i, (label, run) ->
                Surface(
                    onClick = { onDismiss(); run() },
                    shape = groupShape(i, actions.size),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        label,
                        fontWeight = FontWeight.SemiBold,
                        color = if (label == "Borrar") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    )
                }
            }
        }
    }
}

val NoiseModel.label: String
    get() = when (this) {
        NoiseModel.FAST -> "Rápido"
        NoiseModel.QUALITY -> "Mayor calidad"
    }
