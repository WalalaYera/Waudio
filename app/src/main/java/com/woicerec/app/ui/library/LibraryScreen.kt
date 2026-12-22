package com.woicerec.app.ui.library

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.woicerec.app.data.AnalysisStatus
import com.woicerec.app.data.PhraseRow
import com.woicerec.app.data.Recording
import com.woicerec.app.ui.DeleteDialog
import com.woicerec.app.ui.RenameDialog
import com.woicerec.app.ui.formatDate
import com.woicerec.app.ui.formatDuration

@Composable
fun LibraryScreen(
    /** Abre una grabación; el segundo valor es el momento donde empezar. */
    onOpen: (Long, Long) -> Unit,
    vm: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.import(it) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Biblioteca", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                // Falla si el teléfono no tiene un selector de archivos.
                runCatching { picker.launch(arrayOf("audio/*", "video/*", "application/ogg")) }.onFailure {
                    Toast.makeText(context, "No se pudo abrir el selector de archivos", Toast.LENGTH_LONG).show()
                }
            }) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                Text("Importar", Modifier.padding(start = 6.dp))
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = vm::setQuery,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text("Buscar en títulos y transcripciones") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryFilter.entries.forEach { f ->
                FilterChip(
                    selected = state.filter == f,
                    onClick = { vm.setFilter(f) },
                    label = { Text(f.label) },
                )
            }
        }
        if (state.items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (state.query.isBlank() && state.filter == LibraryFilter.ALL) {
                        "Sin grabaciones.\nToca Grabar para empezar."
                    } else {
                        "Nada coincide con la búsqueda."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
                items(state.items, key = { it.id }) { rec ->
                    RecordingRow(
                        rec,
                        match = state.matches[rec.id],
                        onOpen = { onOpen(rec.id, state.matches[rec.id]?.startMs ?: 0L) },
                        onFavorite = { vm.toggleFavorite(rec.id) },
                        onRename = { vm.rename(rec.id, it) },
                        onDelete = { vm.delete(rec.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Fila compacta: título y metadatos. La flecha despliega el resumen. */
@Composable
private fun RecordingRow(
    rec: Recording,
    match: PhraseRow?,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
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
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).clickable(onClick = onOpen).padding(vertical = 10.dp),
            ) {
                Text(rec.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(
                    meta(rec),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (match != null) {
                    Text(
                        "${formatDuration(match.startMs)} · «${match.text}»",
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = onFavorite) {
                Icon(
                    if (rec.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (rec.favorite) "Quitar de favoritas" else "Marcar favorita",
                )
            }
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.semantics { contentDescription = if (expanded) "Ocultar detalle" else "Ver detalle" },
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.rotate(if (expanded) 180f else 0f))
            }
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(
                    rec.summary ?: "Sin resumen todavía.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { renaming = true }) {
                        Icon(Icons.Filled.Edit, null, Modifier.size(18.dp))
                        Text("Renombrar", Modifier.padding(start = 6.dp))
                    }
                    TextButton(onClick = { deleting = true }) {
                        Icon(Icons.Filled.Delete, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                        Text("Borrar", Modifier.padding(start = 6.dp), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

private fun meta(rec: Recording): String {
    val base = "${formatDate(rec.createdAt)} · ${formatDuration(rec.durationMs)}"
    return when (rec.status) {
        AnalysisStatus.PROCESSING -> "$base · procesando ${rec.progress}%"
        AnalysisStatus.FAILED -> "$base · error al analizar"
        AnalysisStatus.NEEDS_MODEL -> "$base · sin transcribir"
        else -> base
    }
}
