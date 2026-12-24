package com.woicerec.app.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.woicerec.app.data.PhraseRow
import com.woicerec.app.data.Recording
import com.woicerec.app.data.RecordingRepository
import com.woicerec.app.data.SearchablePhrase
import com.woicerec.app.data.TextSearch
import com.woicerec.app.ui.app
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) { ALL("Todas"), FAVORITES("Favoritas"), TRASH("Papelera") }

data class LibraryState(
    val query: String = "",
    val filter: LibraryFilter = LibraryFilter.ALL,
    val items: List<Recording> = emptyList(),
    /** Primera frase que coincide con la búsqueda, por grabación. */
    val matches: Map<Long, PhraseRow> = emptyMap(),
)

class LibraryViewModel(
    private val repo: RecordingRepository,
    private val importAudio: (List<Uri>) -> Unit,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    /** Va aparte de [state] para que el cursor no salte mientras se filtra en otro hilo. */
    val query: StateFlow<String> = _query.asStateFlow()
    private val filter = MutableStateFlow(LibraryFilter.ALL)

    /** Las frases se cargan solo mientras hay algo escrito en el buscador. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val phrases: Flow<List<SearchablePhrase>> =
        query.map { it.isNotBlank() }.distinctUntilChanged().flatMapLatest { searching ->
            if (searching) {
                repo.observePhrases().map { rows -> rows.map(::SearchablePhrase) }.onStart { emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
        }

    val state: StateFlow<LibraryState> =
        combine(repo.observeAll(), repo.observeTrash(), query, filter, phrases) { all, trash, q, f, ph ->
            val matches = TextSearch.firstMatches(ph, q)
            val nq = TextSearch.normalize(q)
            val items = (if (f == LibraryFilter.TRASH) trash else all)
                .filter { f != LibraryFilter.FAVORITES || it.favorite }
                .filter {
                    nq.isEmpty() || it.id in matches || nq in TextSearch.normalize(it.title)
                }
            LibraryState(q, f, items, matches)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState())

    fun setQuery(q: String) { _query.value = q }
    fun import(uris: List<Uri>) = importAudio(uris)
    fun setFilter(f: LibraryFilter) { filter.value = f }
    fun toggleFavorite(id: Long) = viewModelScope.launch { repo.toggleFavorite(id) }
    fun rename(id: Long, title: String) = viewModelScope.launch { repo.rename(id, title) }
    fun delete(id: Long) = viewModelScope.launch { repo.moveToTrash(id) }
    fun restore(id: Long) = viewModelScope.launch { repo.restore(id) }
    fun deleteForever(id: Long) = viewModelScope.launch { repo.deleteForever(id) }
    fun emptyTrash() = viewModelScope.launch { repo.emptyTrash() }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { app().container.let { LibraryViewModel(it.recordings, it::importAudio) } }
        }
    }
}
