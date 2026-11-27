package com.example.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.FileNode
import com.example.domain.SearchRepository
import com.example.domain.SearchScope
import com.example.domain.StorageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
  val query: String = "",
  val scope: SearchScope = SearchScope.ALL,
  val results: List<FileNode> = emptyList(),
  val recentSearches: List<String> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(
  private val searchRepository: SearchRepository,
  private val storageRepository: StorageRepository,
) : ViewModel() {

  private val queryState = MutableStateFlow("")
  private val scopeState = MutableStateFlow(SearchScope.ALL)

  private val resultsFlow =
    combine(queryState, scopeState) { q, s -> q to s }.flatMapLatest { (q, s) ->
      searchRepository.searchFiles(q, s)
    }

  val uiState: StateFlow<SearchUiState> =
    combine(
        queryState,
        scopeState,
        resultsFlow,
        searchRepository.observeRecentSearches(),
      ) { q, s, results, recents ->
        SearchUiState(
          query = q,
          scope = s,
          results = if (q.isBlank()) emptyList() else results,
          recentSearches = recents,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(),
      )

  fun updateQuery(newQuery: String) {
    queryState.value = newQuery
  }

  fun submitSearch() {
    val q = queryState.value.trim()
    if (q.length >= 2) {
      viewModelScope.launch { searchRepository.recordSearchQuery(q) }
    }
  }

  fun selectRecentQuery(query: String) {
    queryState.value = query
  }

  fun setScope(scope: SearchScope) {
    scopeState.value = scope
  }

  fun clearHistory() {
    viewModelScope.launch { searchRepository.clearSearchHistory() }
  }

  fun toggleFavorite(file: FileNode) {
    viewModelScope.launch { storageRepository.toggleFavorite(file) }
  }

  fun onOpenFile(file: FileNode) {
    viewModelScope.launch { storageRepository.recordRecentAccess(file) }
  }

  class Factory(
    private val searchRepository: SearchRepository,
    private val storageRepository: StorageRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      SearchViewModel(searchRepository, storageRepository) as T
  }
}
