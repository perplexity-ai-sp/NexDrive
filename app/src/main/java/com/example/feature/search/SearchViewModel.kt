package com.example.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.designsystem.isTextPreviewable
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.SearchRepository
import com.example.domain.SearchScope
import com.example.domain.SearchSizeFilter
import com.example.domain.SortField
import com.example.domain.StorageRepository
import com.example.feature.files.FilePreviewUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
  val query: String = "",
  val scope: SearchScope = SearchScope.ALL,
  val categoryFilter: FileCategory? = null,
  val sizeFilter: SearchSizeFilter = SearchSizeFilter.ANY,
  val sortField: SortField = SortField.DATE,
  val results: List<FileNode> = emptyList(),
  val recentSearches: List<String> = emptyList(),
  val previewState: FilePreviewUiState? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(
  private val searchRepository: SearchRepository,
  private val storageRepository: StorageRepository,
) : ViewModel() {

  private val queryState = MutableStateFlow("")
  private val scopeState = MutableStateFlow(SearchScope.ALL)
  private val categoryFilterState = MutableStateFlow<FileCategory?>(null)
  private val sizeFilterState = MutableStateFlow(SearchSizeFilter.ANY)
  private val sortFieldState = MutableStateFlow(SortField.DATE)
  private val previewUiState = MutableStateFlow<FilePreviewUiState?>(null)

  private val resultsFlow =
    combine(queryState, scopeState) { q, s -> q to s }.flatMapLatest { (q, s) ->
      searchRepository.searchFiles(q, s)
    }

  val uiState: StateFlow<SearchUiState> =
    combine(
        combine(queryState, scopeState, categoryFilterState, sizeFilterState, sortFieldState) {
          q,
          s,
          cat,
          size,
          sort ->
          FilterParams(q, s, cat, size, sort)
        },
        resultsFlow,
        searchRepository.observeRecentSearches(),
        previewUiState,
      ) { params, rawResults, recents, preview ->
        val filtered =
          if (params.query.isBlank() && params.category == null && params.size == SearchSizeFilter.ANY) {
            emptyList()
          } else {
            filterAndSortResults(rawResults, params.category, params.size, params.sort)
          }

        SearchUiState(
          query = params.query,
          scope = params.scope,
          categoryFilter = params.category,
          sizeFilter = params.size,
          sortField = params.sort,
          results = filtered,
          recentSearches = recents,
          previewState = preview,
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

  fun setCategoryFilter(category: FileCategory?) {
    categoryFilterState.value = category
  }

  fun setSizeFilter(sizeFilter: SearchSizeFilter) {
    sizeFilterState.value = sizeFilter
  }

  fun setSortField(sortField: SortField) {
    sortFieldState.value = sortField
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

  fun openPreview(file: FileNode) {
    if (file.isDirectory) return
    val isText = isTextPreviewable(file)
    previewUiState.value = FilePreviewUiState(file = file, isLoadingText = isText)
    if (isText) {
      viewModelScope.launch {
        val text = storageRepository.readTextPreview(file).getOrElse { it.message.orEmpty() }
        previewUiState.update { current ->
          if (current?.file?.id == file.id) current.copy(textContent = text, isLoadingText = false)
          else current
        }
      }
    }
  }

  fun dismissPreview() {
    previewUiState.value = null
  }

  private fun filterAndSortResults(
    items: List<FileNode>,
    category: FileCategory?,
    sizeFilter: SearchSizeFilter,
    sortField: SortField,
  ): List<FileNode> {
    return items
      .filter { node ->
        val catOk = category == null || node.category == category
        val sizeOk =
          when (sizeFilter) {
            SearchSizeFilter.ANY -> true
            SearchSizeFilter.UNDER_1MB -> node.sizeBytes < 1_048_576L
            SearchSizeFilter.BETWEEN_1_50MB -> node.sizeBytes in 1_048_576L..52_428_800L
            SearchSizeFilter.OVER_50MB -> node.sizeBytes > 52_428_800L
          }
        catOk && sizeOk
      }
      .let { list ->
        when (sortField) {
          SortField.NAME -> list.sortedBy { it.name.lowercase() }
          SortField.DATE -> list.sortedByDescending { it.lastModifiedMillis }
          SortField.SIZE -> list.sortedByDescending { it.sizeBytes }
          SortField.TYPE -> list.sortedWith(compareBy({ it.category.name }, { it.extension.lowercase() }, { it.name.lowercase() }))
        }
      }
  }

  private data class FilterParams(
    val query: String,
    val scope: SearchScope,
    val category: FileCategory?,
    val size: SearchSizeFilter,
    val sort: SortField,
  )

  class Factory(
    private val searchRepository: SearchRepository,
    private val storageRepository: StorageRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      SearchViewModel(searchRepository, storageRepository) as T
  }
}
