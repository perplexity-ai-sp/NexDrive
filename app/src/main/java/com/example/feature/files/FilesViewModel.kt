package com.example.feature.files

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.BreadcrumbNode
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.PreferencesRepository
import com.example.domain.SafRootInfo
import com.example.domain.SortDirection
import com.example.domain.SortField
import com.example.domain.StorageRepository
import com.example.domain.ViewLayoutMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FilesUiState(
  val isLoading: Boolean = true,
  val errorMessage: String? = null,
  val isPermissionDenied: Boolean = false,
  val safRoots: List<SafRootInfo> = emptyList(),
  val activeRootUri: String? = null,
  val breadcrumbs: List<BreadcrumbNode> = emptyList(),
  val items: List<FileNode> = emptyList(),
  val selectedCategory: FileCategory? = null,
  val searchQuery: String = "",
  val viewMode: ViewLayoutMode = ViewLayoutMode.LIST,
  val showHidden: Boolean = false,
  val sortField: SortField = SortField.NAME,
  val sortDirection: SortDirection = SortDirection.ASC,
)

class FilesViewModel(
  private val storageRepository: StorageRepository,
  private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

  private val rawItems = MutableStateFlow<List<FileNode>>(emptyList())
  private val loadingState = MutableStateFlow(true)
  private val errorState = MutableStateFlow<String?>(null)
  private val permissionDeniedState = MutableStateFlow(false)
  private val activeRootState = MutableStateFlow<String?>(null)
  private val breadcrumbsState = MutableStateFlow<List<BreadcrumbNode>>(emptyList())
  private val categoryFilterState = MutableStateFlow<FileCategory?>(null)
  private val searchQueryState = MutableStateFlow("")

  private val _uiState = MutableStateFlow(FilesUiState())
  val uiState: StateFlow<FilesUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      combine(
          preferencesRepository.preferences,
          preferencesRepository.safRoots,
          rawItems,
          loadingState,
          errorState,
          permissionDeniedState,
          activeRootState,
          breadcrumbsState,
          categoryFilterState,
          searchQueryState,
        ) { args ->
          val prefs = args[0] as com.example.domain.UserPreferences
          val roots = args[1] as List<SafRootInfo>
          val items = args[2] as List<FileNode>
          val loading = args[3] as Boolean
          val error = args[4] as String?
          val permDenied = args[5] as Boolean
          val activeRoot = args[6] as String?
          val crumbs = args[7] as List<BreadcrumbNode>
          val catFilter = args[8] as FileCategory?
          val query = args[9] as String

          val filtered =
            items
              .filter { node ->
                (catFilter == null || node.isDirectory || node.category == catFilter) &&
                  (query.isBlank() || node.name.contains(query.trim(), ignoreCase = true))
              }
              .sortedWith(buildComparator(prefs.sortField, prefs.sortDirection))

          FilesUiState(
            isLoading = loading,
            errorMessage = error,
            isPermissionDenied = permDenied,
            safRoots = roots,
            activeRootUri = activeRoot,
            breadcrumbs = crumbs,
            items = filtered,
            selectedCategory = catFilter,
            searchQuery = query,
            viewMode = prefs.defaultViewMode,
            showHidden = prefs.showHiddenFiles,
            sortField = prefs.sortField,
            sortDirection = prefs.sortDirection,
          )
        }
        .collect { _uiState.value = it }
    }
    loadDirectory(null, rootLabel = "Workspace")
  }

  fun applyCategoryFilter(category: FileCategory?) {
    categoryFilterState.value = category
  }

  fun updateSearchQuery(query: String) {
    searchQueryState.value = query
  }

  fun toggleViewMode() {
    viewModelScope.launch {
      val next =
        if (_uiState.value.viewMode == ViewLayoutMode.LIST) ViewLayoutMode.GRID
        else ViewLayoutMode.LIST
      preferencesRepository.setDefaultViewMode(next)
    }
  }

  fun toggleShowHidden() {
    viewModelScope.launch {
      val next = !_uiState.value.showHidden
      preferencesRepository.setShowHiddenFiles(next)
      reloadCurrentDirectory(next)
    }
  }

  fun setSort(field: SortField) {
    viewModelScope.launch {
      val currentField = _uiState.value.sortField
      val nextDirection =
        if (currentField == field && _uiState.value.sortDirection == SortDirection.ASC) {
          SortDirection.DESC
        } else {
          SortDirection.ASC
        }
      preferencesRepository.setSort(field, nextDirection)
    }
  }

  fun selectSafRoot(root: SafRootInfo) {
    activeRootState.value = root.uriString
    breadcrumbsState.value = listOf(BreadcrumbNode(root.displayName, root.uriString))
    loadDirectory(root.uriString, resetCrumbs = false)
  }

  fun selectWorkspace(label: String) {
    activeRootState.value = null
    breadcrumbsState.value = listOf(BreadcrumbNode(label, ""))
    loadDirectory(null, resetCrumbs = false)
  }

  fun openFolder(folder: FileNode) {
    val updated = breadcrumbsState.value + BreadcrumbNode(folder.name, folder.uriOrPath)
    breadcrumbsState.value = updated
    loadDirectory(folder.uriOrPath, resetCrumbs = false)
  }

  fun navigateBreadcrumb(index: Int) {
    val current = breadcrumbsState.value
    if (index !in current.indices) return
    val target = current[index]
    breadcrumbsState.value = current.take(index + 1)
    loadDirectory(target.uriOrPath.ifBlank { null }, resetCrumbs = false)
  }

  fun navigateUp(): Boolean {
    val current = breadcrumbsState.value
    if (current.size <= 1) return false
    navigateBreadcrumb(current.lastIndex - 1)
    return true
  }

  fun registerSafRoot(uri: Uri, displayName: String) {
    viewModelScope.launch {
      val root =
        SafRootInfo(
          uriString = uri.toString(),
          displayName = displayName,
          addedAtMillis = System.currentTimeMillis(),
        )
      preferencesRepository.addSafRoot(root)
      selectSafRoot(root)
      storageRepository.refreshStorageIndex()
    }
  }

  fun createFolder(name: String) {
    viewModelScope.launch {
      val currentPath = breadcrumbsState.value.lastOrNull()?.uriOrPath?.ifBlank { null }
      val result = storageRepository.createFolder(currentPath, name)
      if (result.isSuccess) {
        reloadCurrentDirectory(_uiState.value.showHidden)
      } else {
        errorState.value = result.exceptionOrNull()?.message ?: "Failed to create folder"
      }
    }
  }

  fun importMedia(uri: Uri) {
    viewModelScope.launch {
      val currentPath = breadcrumbsState.value.lastOrNull()?.uriOrPath?.ifBlank { null }
      val result = storageRepository.importMediaUri(currentPath, uri)
      if (result.isSuccess) {
        reloadCurrentDirectory(_uiState.value.showHidden)
      } else {
        errorState.value = result.exceptionOrNull()?.message ?: "Failed to import media"
      }
    }
  }

  fun onFileOpened(file: FileNode) {
    viewModelScope.launch { storageRepository.recordRecentAccess(file) }
  }

  fun toggleFavorite(file: FileNode) {
    viewModelScope.launch {
      storageRepository.toggleFavorite(file)
      rawItems.update { list ->
        list.map { if (it.id == file.id) it.copy(isFavorite = !it.isFavorite) else it }
      }
    }
  }

  fun reloadCurrentDirectory(showHidden: Boolean = _uiState.value.showHidden) {
    val currentPath = breadcrumbsState.value.lastOrNull()?.uriOrPath?.ifBlank { null }
    loadDirectory(currentPath, resetCrumbs = false, showHiddenOverride = showHidden)
  }

  private fun loadDirectory(
    uriOrPath: String?,
    rootLabel: String = "Workspace",
    resetCrumbs: Boolean = true,
    showHiddenOverride: Boolean? = null,
  ) {
    if (resetCrumbs) {
      breadcrumbsState.value = listOf(BreadcrumbNode(rootLabel, uriOrPath.orEmpty()))
    }
    viewModelScope.launch {
      loadingState.value = true
      errorState.value = null
      permissionDeniedState.value = false
      val showHidden = showHiddenOverride ?: _uiState.value.showHidden
      val result = storageRepository.listDirectory(uriOrPath, showHidden)
      loadingState.value = false
      result
        .onSuccess { list -> rawItems.value = list }
        .onFailure { err ->
          val msg = err.message.orEmpty()
          if (msg.contains("Permission", ignoreCase = true)) {
            permissionDeniedState.value = true
          } else {
            errorState.value = msg.ifBlank { "Unable to read folder" }
          }
        }
    }
  }

  private fun buildComparator(field: SortField, direction: SortDirection): Comparator<FileNode> {
    return Comparator { a, b ->
      if (a.isDirectory != b.isDirectory) {
        return@Comparator if (a.isDirectory) -1 else 1
      }
      val base =
        when (field) {
          SortField.NAME -> a.name.lowercase().compareTo(b.name.lowercase())
          SortField.DATE -> a.lastModifiedMillis.compareTo(b.lastModifiedMillis)
          SortField.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
        }
      if (direction == SortDirection.ASC) base else -base
    }
  }

  class Factory(
    private val storageRepository: StorageRepository,
    private val preferencesRepository: PreferencesRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      FilesViewModel(storageRepository, preferencesRepository) as T
  }
}
