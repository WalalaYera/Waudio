package com.woicerec.app.ui.library

import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.remember
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.Box
import com.woicerec.app.ui.CancelAnalysisButton
import com.woicerec.app.update.UpdateState
import com.woicerec.app.data.LibrarySort
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.R
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.woicerec.app.data.AnalysisStatus
import com.woicerec.app.data.PhraseRow
import com.woicerec.app.data.Recording
import com.woicerec.app.data.RecordingRepository
import com.woicerec.app.ui.BigTitle
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonGroup
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.ui.CircleButton
import com.woicerec.app.ui.DeleteDialog
import com.woicerec.app.ui.DeleteForeverDialog
import com.woicerec.app.ui.GroupButton
import com.woicerec.app.ui.GroupGap
import com.woicerec.app.ui.RenameDialog
import com.woicerec.app.ui.formatDate
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.groupShape

@Composable
fun LibraryScreen(
    padding: PaddingValues,
    /** Abre una grabación; el segundo valor es el momento donde empezar, o null para seguir donde quedó. */
    onOpen: (Long, Long?) -> Unit,
    onUpdate: () -> Unit,
    vm: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val updater = (context.applicationContext as WoiceRecApp).container.updater
    val update by updater.state.collectAsStateWithLifecycle()
    val dismissed by updater.dismissed.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.import(it) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(GroupGap),
    ) {
        item(key = "encabezado") {
            Column(Modifier.padding(top = 20.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BigTitle("Biblioteca", Modifier.weight(1f))
                    CircleButton(
                        "Importar audio o video",
                        onClick = {
                            // Falla si el teléfono no tiene un selector de archivos.
                            runCatching { picker.launch(arrayOf("audio/*", "video/*", "application/ogg")) }.onFailure {
                                Toast.makeText(context, "No se pudo abrir el selector de archivos", Toast.LENGTH_LONG).show()
                            }
                        },
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) { Icon(Icons.Filled.Add, null) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchField(query, vm::setQuery, Modifier.weight(1f))
                    if (state.filter != LibraryFilter.TRASH) SortButton(state.sort, vm::setSort)
                }
                ButtonGroup(
                    LibraryFilter.entries.map { f -> GroupButton(f.label, state.filter == f, { vm.setFilter(f) }) },
                )
            }
        }
        val newVersion = (update as? UpdateState.Available)?.release?.version
        if (newVersion != null && newVersion != dismissed) {
            item(key = "versión") { UpdateBanner(newVersion, onUpdate, onDismiss = { updater.dismiss(newVersion) }) }
        }
        val trash = state.filter == LibraryFilter.TRASH
        if (trash && state.items.isNotEmpty() && state.query.isBlank()) {
            item(key = "papelera") { TrashHeader(vm::emptyTrash) }
        }
        if (state.items.isEmpty()) {
            item(key = "vacía") {
                Text(
                    when {
                        state.query.isNotBlank() -> "Nada coincide con la búsqueda."
                        trash -> "La papelera está vacía."
                        state.filter == LibraryFilter.FAVORITES -> "Todavía no tienes favoritas."
                        else -> "Sin grabaciones.\nToca Grabar para empezar."
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
                )
            }
        }
        itemsIndexed(state.items, key = { _, rec -> rec.id }) { i, rec ->
            if (trash) {
                TrashRow(
                    rec,
                    shape = groupShape(i, state.items.size),
                    onRestore = { vm.restore(rec.id) },
                    onDelete = { vm.deleteForever(rec.id) },
                )
                return@itemsIndexed
            }
            RecordingRow(
                rec,
                shape = groupShape(i, state.items.size),
                match = state.matches[rec.id],
                onOpen = { onOpen(rec.id, state.matches[rec.id]?.startMs) },
                onFavorite = { vm.toggleFavorite(rec.id) },
                onRename = { vm.rename(rec.id, it) },
                onDelete = { vm.delete(rec.id) },
                onCancelAnalysis = { vm.cancelAnalysis(rec.id) },
            )
        }
    }
}

@Composable
private fun SortButton(sort: LibrarySort, onSelect: (LibrarySort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        CircleButton("Ordenar: ${sort.label.lowercase()}", { open = true }) { Icon(painterResource(R.drawable.ic_sort), null) }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            LibrarySort.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.label, fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Normal) },
                    trailingIcon = { if (s == sort) Icon(Icons.Filled.Check, "Elegido") },
                    onClick = { open = false; onSelect(s) },
                )
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val box = MaterialTheme.colorScheme.surfaceContainerHigh
    TextField(
        value = query,
        onValueChange = onChange,
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Clear, "Borrar la búsqueda") }
            }
        },
        placeholder = { Text("Buscar en títulos y frases", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = box,
            unfocusedContainerColor = box,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = modifier,
    )
}

/** Fila compacta: título y metadatos. La flecha despliega el resumen. */
@Composable
private fun RecordingRow(
    rec: Recording,
    shape: Shape,
    match: PhraseRow?,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onCancelAnalysis: () -> Unit,
) {
    var expanded by rememberSaveable(rec.id) { mutableStateOf(false) }
    var renaming by rememberSaveable(rec.id) { mutableStateOf(false) }
    var deleting by rememberSaveable(rec.id) { mutableStateOf(false) }
    if (renaming) {
        RenameDialog(rec.title, onConfirm = { onRename(it); renaming = false }, onDismiss = { renaming = false })
    }
    if (deleting) {
        DeleteDialog(rec.title, onConfirm = { onDelete(); deleting = false }, onDismiss = { deleting = false })
    }
    val turn by animateFloatAsState(if (expanded) 180f else 0f, spring(dampingRatio = 0.55f, stiffness = 400f), label = "flecha")
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).clickable(onClick = onOpen).padding(start = 20.dp, top = 14.dp, bottom = 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            rec.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (rec.favorite) {
                            Icon(
                                Icons.Filled.Favorite,
                                contentDescription = "Favorita",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(start = 8.dp).size(16.dp),
                            )
                        }
                    }
                    Text(
                        meta(rec),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (match != null) {
                        Text(
                            "${formatDuration(match.startMs)} · «${match.text}»",
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.padding(horizontal = 6.dp)
                        .semantics { contentDescription = if (expanded) "Ocultar detalle" else "Ver detalle" },
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.rotate(turn))
                }
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                    Text(
                        rec.summary ?: "Sin resumen todavía.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (rec.status == AnalysisStatus.PROCESSING) {
                        CancelAnalysisButton(onCancelAnalysis, Modifier.fillMaxWidth().padding(top = 14.dp))
                    }
                    ActionRow(
                        listOf(
                            (if (rec.favorite) "Quitar favorita" else "Favorita") to onFavorite,
                            "Renombrar" to { renaming = true },
                            "Borrar" to { deleting = true },
                        ),
                        Modifier.padding(top = 14.dp),
                    )
                }
            }
        }
    }
}

/** Explica la papelera y permite vaciarla. */
@Composable
private fun TrashHeader(onEmpty: () -> Unit) {
    var emptying by rememberSaveable { mutableStateOf(false) }
    if (emptying) {
        DeleteForeverDialog("todo lo que hay en la papelera", onConfirm = { onEmpty(); emptying = false }, onDismiss = { emptying = false })
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Se borran solas a los ${RecordingRepository.TRASH_DAYS} días. Mientras tanto ocupan espacio.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        BouncyButton({ emptying = true }) { ButtonText("Vaciar", Modifier.padding(horizontal = 14.dp)) }
    }
}

/** Una grabación de la papelera: solo se puede restaurar o borrar. */
@Composable
private fun TrashRow(rec: Recording, shape: Shape, onRestore: () -> Unit, onDelete: () -> Unit) {
    var deleting by rememberSaveable(rec.id) { mutableStateOf(false) }
    if (deleting) {
        DeleteForeverDialog("«${rec.title}»", onConfirm = { onDelete(); deleting = false }, onDismiss = { deleting = false })
    }
    val days = RecordingRepository.daysLeft(rec.deletedAt ?: 0)
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 16.dp)) {
            Text(rec.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "${formatDuration(rec.durationMs)} · " + when (days) {
                    0 -> "se borra hoy"
                    1 -> "se borra en 1 día"
                    else -> "se borra en $days días"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ActionRow(listOf("Restaurar" to onRestore, "Borrar" to { deleting = true }), Modifier.padding(top = 12.dp))
        }
    }
}

/** Acciones de la fila desplegada, como un grupo de botones unidos. */
@Composable
private fun ActionRow(actions: List<Pair<String, () -> Unit>>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GroupGap)) {
        actions.forEachIndexed { i, (label, run) ->
            val start = if (i == 0) 24.dp else 10.dp
            val end = if (i == actions.lastIndex) 24.dp else 10.dp
            BouncyButton(run, Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(start, end, end, start)) {
                ButtonText(label)
            }
        }
    }
}

private fun meta(rec: Recording): String {
    val base = "${formatDate(rec.createdAt)} · ${formatDuration(rec.durationMs)}"
    // Falló o se interrumpió al volver a transcribir: la transcripción anterior sigue ahí.
    if (rec.summary != null && rec.status != AnalysisStatus.PROCESSING) return base
    return when (rec.status) {
        AnalysisStatus.PROCESSING -> "$base · procesando ${rec.progress}%"
        AnalysisStatus.DONE -> base
        AnalysisStatus.FAILED -> "$base · error al transcribir"
        AnalysisStatus.NEEDS_MODEL, AnalysisStatus.PENDING -> "$base · sin transcribir"
    }
}
