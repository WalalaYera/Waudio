package com.woicerec.app.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.woicerec.app.data.AnalysisStatus
import com.woicerec.app.data.Recording
import com.woicerec.app.ui.formatDate
import com.woicerec.app.ui.formatDuration

@Composable
fun LibraryScreen(
    onOpen: (Long) -> Unit,
    vm: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text("Biblioteca", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
        OutlinedTextField(
            value = state.query,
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
                Text("Sin grabaciones", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
                items(state.items, key = { it.id }) { rec ->
                    RecordingRow(rec, onOpen = { onOpen(rec.id) }, onFavorite = { vm.toggleFavorite(rec.id) })
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Fila compacta: título y metadatos. La flecha despliega el resumen. */
@Composable
private fun RecordingRow(rec: Recording, onOpen: () -> Unit, onFavorite: () -> Unit) {
    var expanded by rememberSaveable(rec.id) { mutableStateOf(false) }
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
            Text(
                rec.summary ?: "Sin resumen todavía.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 10.dp),
            )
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
