package com.example.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.ActivityRecord
import com.example.domain.CloudRepository
import com.example.domain.CloudSummary
import com.example.domain.DeviceStorageOverview
import com.example.domain.FileNode
import com.example.domain.StorageRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
  val isLoading: Boolean = true,
  val storageOverview: DeviceStorageOverview? = null,
  val cloudSummary: CloudSummary =
    CloudSummary(
      totalCloudFiles = 0,
      totalCloudFolders = 0,
      isNativeBinaryPresent = false,
      isAuthenticated = false,
    ),
  val recentFiles: List<FileNode> = emptyList(),
  val favoriteFiles: List<FileNode> = emptyList(),
  val recentActivities: List<ActivityRecord> = emptyList(),
)

class HomeViewModel(
  private val storageRepository: StorageRepository,
  private val cloudRepository: CloudRepository,
) : ViewModel() {

  val uiState: StateFlow<HomeUiState> =
    combine(
        storageRepository.observeDeviceOverview(),
        cloudRepository.observeCloudSummary(),
        storageRepository.observeRecentFiles(limit = 6),
        storageRepository.observeFavorites(),
        storageRepository.observeRecentActivities(limit = 6),
      ) { overview, cloudSummary, recents, favorites, activities ->
        HomeUiState(
          isLoading = false,
          storageOverview = overview,
          cloudSummary = cloudSummary,
          recentFiles = recents,
          favoriteFiles = favorites.take(6),
          recentActivities = activities,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
      )

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      storageRepository.refreshStorageIndex()
      cloudRepository.initializeTdLib()
    }
  }

  fun toggleFavorite(file: FileNode) {
    viewModelScope.launch { storageRepository.toggleFavorite(file) }
  }

  class Factory(
    private val storageRepository: StorageRepository,
    private val cloudRepository: CloudRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      HomeViewModel(storageRepository, cloudRepository) as T
  }
}
