package com.example.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.DiagnosticLogEntry
import com.example.core.common.DiagnosticLogger
import com.example.domain.AppLanguage
import com.example.domain.AppThemeMode
import com.example.domain.PreferencesRepository
import com.example.domain.SafRootInfo
import com.example.domain.StorageRepository
import com.example.domain.UserPreferences
import com.example.domain.ViewLayoutMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
  val preferences: UserPreferences = UserPreferences(),
  val safRoots: List<SafRootInfo> = emptyList(),
  val appCacheBytes: Long = 0L,
  val diagnosticLogs: List<DiagnosticLogEntry> = emptyList(),
)

class SettingsViewModel(
  private val preferencesRepository: PreferencesRepository,
  private val storageRepository: StorageRepository,
  private val diagnosticLogger: DiagnosticLogger,
) : ViewModel() {

  val uiState: StateFlow<SettingsUiState> =
    combine(
        preferencesRepository.preferences,
        preferencesRepository.safRoots,
        storageRepository.observeDeviceOverview(),
        diagnosticLogger.entries,
      ) { prefs, roots, overview, logs ->
        SettingsUiState(
          preferences = prefs,
          safRoots = roots,
          appCacheBytes = overview.appCacheBytes,
          diagnosticLogs = logs,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
      )

  fun setThemeMode(mode: AppThemeMode) {
    viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
  }

  fun setDynamicColor(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setDynamicColor(enabled) }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { preferencesRepository.setLanguage(language) }
  }

  fun setDefaultViewMode(mode: ViewLayoutMode) {
    viewModelScope.launch { preferencesRepository.setDefaultViewMode(mode) }
  }

  fun removeSafRoot(context: Context, uriString: String) {
    viewModelScope.launch {
      runCatching {
        context.contentResolver.releasePersistableUriPermission(
          Uri.parse(uriString),
          Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
      }
      preferencesRepository.removeSafRoot(uriString)
      storageRepository.refreshStorageIndex()
    }
  }

  fun clearCache() {
    viewModelScope.launch { storageRepository.clearAppCache() }
  }

  fun clearLogs() {
    diagnosticLogger.clear()
  }

  class Factory(
    private val preferencesRepository: PreferencesRepository,
    private val storageRepository: StorageRepository,
    private val diagnosticLogger: DiagnosticLogger,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      SettingsViewModel(preferencesRepository, storageRepository, diagnosticLogger) as T
  }
}
