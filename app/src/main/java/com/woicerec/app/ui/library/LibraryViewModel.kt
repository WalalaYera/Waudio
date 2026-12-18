package com.woicerec.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.woicerec.app.data.Recording
import com.woicerec.app.data.RecordingRepository
import com.woicerec.app.ui.app
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) { ALL("Todas"), FAVORITES("Favoritas") }

data class LibraryState(
    val query: String = "",
    val filter: LibraryFilter = LibraryFilter.ALL,
    val items: List<Recording> = emptyList(),
)

class LibraryViewModel(private val repo: RecordingRepository) : ViewModel() {

    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(LibraryFilter.ALL)

    // Pendiente: buscar también dentro de las transcripciones (tabla FTS de Room).
    val state: StateFlow<LibraryState> =
        combine(repo.observeAll(), query, filter) { all, q, f ->
            val items = all
                .filter { f == LibraryFilter.ALL || it.favorite }
                .filter {
                    q.isBlank() ||
                        it.title.contains(q, ignoreCase = true) ||
                        it.summary?.contains(q, ignoreCase = true) == true
                }
            LibraryState(q, f, items)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState())

    fun setQuery(q: String) { query.value = q }
    fun setFilter(f: LibraryFilter) { filter.value = f }
    fun toggleFavorite(id: Long) = viewModelScope.launch { repo.toggleFavorite(id) }
    fun rename(id: Long, title: String) = viewModelScope.launch { repo.rename(id, title) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { LibraryViewModel(app().container.recordings) }
        }
    }
}
