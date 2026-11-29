package com.example.feature.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.ActivityRecord
import com.example.domain.CloudRepository
import com.example.domain.CloudSummary
import com.example.domain.DeviceStorageOverview
import com.example.domain.FileNode
import com.example.domain.PreferencesRepository
import com.example.domain.StorageRepository
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdOperationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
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
  val activeCloudDrive: TdLogicalDriveType = TdLogicalDriveType.SAVED_MESSAGES,
  val privateChannelTitle: String = "",
  val privateChannelChatId: Long = 0L,
  val isUploadingQuick: Boolean = false,
  val feedbackMessage: String? = null,
)

class HomeViewModel(
  private val storageRepository: StorageRepository,
  private val cloudRepository: CloudRepository,
  private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

  private val uploadingState = MutableStateFlow(false)
  private val feedbackState = MutableStateFlow<String?>(null)

  val uiState: StateFlow<HomeUiState> =
    combine(
        combine(
          storageRepository.observeDeviceOverview(),
          cloudRepository.observeCloudSummary(),
          storageRepository.observeRecentFiles(limit = 6),
          storageRepository.observeFavorites(),
          storageRepository.observeRecentActivities(limit = 6),
        ) { overview, cloudSummary, recents, favorites, activities ->
          BaseData(overview, cloudSummary, recents, favorites, activities)
        },
        preferencesRepository.preferences,
        uploadingState,
        feedbackState,
      ) { base, prefs, isUploading, feedback ->
        HomeUiState(
          isLoading = false,
          storageOverview = base.overview,
          cloudSummary = base.cloudSummary,
          recentFiles = base.recents,
          favoriteFiles = base.favorites.take(6),
          recentActivities = base.activities,
          activeCloudDrive = prefs.activeCloudDrive,
          privateChannelTitle = prefs.privateChannelTitle,
          privateChannelChatId = prefs.privateChannelChatId,
          isUploadingQuick = isUploading,
          feedbackMessage = feedback,
        )
      }
      .flowOn(Dispatchers.Default)
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = HomeUiState(),
      )

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      runCatching { storageRepository.refreshStorageIndex() }
      runCatching { cloudRepository.initializeTdLib() }
    }
  }

  fun toggleFavorite(file: FileNode) {
    viewModelScope.launch { storageRepository.toggleFavorite(file) }
  }

  fun clearFeedback() {
    feedbackState.value = null
  }

  fun uploadPickedUris(uris: List<Uri>, successTemplate: String) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      uploadingState.value = true
      val prefs = preferencesRepository.preferences.first()
      val drive = prefs.activeCloudDrive
      val folderId =
        if (drive == TdLogicalDriveType.PRIVATE_CHANNEL) "root_channel"
        else "root"
      when (val res = cloudRepository.uploadContentUris(uris, folderId, drive)) {
        is TdOperationResult.Success -> {
          feedbackState.value = String.format(successTemplate, res.data)
        }
        is TdOperationResult.Failure -> {
          feedbackState.value = res.message
        }
      }
      uploadingState.value = false
    }
  }

  private data class BaseData(
    val overview: DeviceStorageOverview,
    val cloudSummary: CloudSummary,
    val recents: List<FileNode>,
    val favorites: List<FileNode>,
    val activities: List<ActivityRecord>,
  )

  class Factory(
    private val storageRepository: StorageRepository,
    private val cloudRepository: CloudRepository,
    private val preferencesRepository: PreferencesRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      HomeViewModel(storageRepository, cloudRepository, preferencesRepository) as T
  }
}
