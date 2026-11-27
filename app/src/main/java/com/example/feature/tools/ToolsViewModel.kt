package com.example.feature.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.DeviceStorageOverview
import com.example.domain.StorageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ToolsUiState(
  val storageOverview: DeviceStorageOverview? = null,
  val recycleBinCount: Int = 0,
  val lastFreedCacheBytes: Long? = null,
)

class ToolsViewModel(
  private val storageRepository: StorageRepository,
) : ViewModel() {

  private val lastFreedCache = MutableStateFlow<Long?>(null)

  val uiState: StateFlow<ToolsUiState> =
    combine(
        storageRepository.observeDeviceOverview(),
        storageRepository.observeRecycleBinCount(),
        lastFreedCache,
      ) { overview, trashCount, freed ->
        ToolsUiState(
          storageOverview = overview,
          recycleBinCount = trashCount,
          lastFreedCacheBytes = freed,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ToolsUiState(),
      )

  fun clearAppCache() {
    viewModelScope.launch {
      val freed = storageRepository.clearAppCache()
      lastFreedCache.value = freed
    }
  }

  class Factory(private val storageRepository: StorageRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      ToolsViewModel(storageRepository) as T
  }
}
