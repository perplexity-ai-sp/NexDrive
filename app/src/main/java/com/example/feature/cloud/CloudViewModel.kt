package com.example.feature.cloud

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.CloudFileItem
import com.example.domain.CloudFolderNode
import com.example.domain.CloudRepository
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdCredentialSource
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdOperationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CloudUiState(
  val authState: TdAuthorizationState = TdAuthorizationState.CheckingNativeLibrary,
  val connectionState: TdConnectionState = TdConnectionState.DISCONNECTED,
  val diagnostics: TdLibDiagnostics? = null,
  val credentialSource: TdCredentialSource = TdCredentialSource.NONE,
  val folders: List<CloudFolderNode> = emptyList(),
  val files: List<CloudFileItem> = emptyList(),
  val feedbackMessage: String? = null,
)

class CloudViewModel(
  private val cloudRepository: CloudRepository,
) : ViewModel() {

  private val feedbackState = MutableStateFlow<String?>(null)

  val uiState: StateFlow<CloudUiState> =
    combine(
        cloudRepository.authorizationState,
        cloudRepository.connectionState,
        cloudRepository.diagnostics,
        cloudRepository.observeCloudFolders(),
        cloudRepository.observeCloudFiles(),
        feedbackState,
      ) { args ->
        val auth = args[0] as TdAuthorizationState
        val conn = args[1] as TdConnectionState
        val diag = args[2] as TdLibDiagnostics
        @Suppress("UNCHECKED_CAST")
        val folders = args[3] as List<CloudFolderNode>
        @Suppress("UNCHECKED_CAST")
        val files = args[4] as List<CloudFileItem>
        val feedback = args[5] as String?

        CloudUiState(
          authState = auth,
          connectionState = conn,
          diagnostics = diag,
          credentialSource = diag.credentialSource,
          folders = folders,
          files = files,
          feedbackMessage = feedback,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CloudUiState(),
      )

  init {
    viewModelScope.launch { cloudRepository.initializeTdLib() }
  }

  fun saveCredentials(apiIdText: String, apiHash: String) {
    val parsedId = apiIdText.trim().toIntOrNull() ?: 0
    viewModelScope.launch {
      when (val res = cloudRepository.saveCredentials(parsedId, apiHash)) {
        is TdOperationResult.Success -> feedbackState.value = "Telegram API credentials saved securely"
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun submitPhone(phone: String) {
    viewModelScope.launch {
      when (val res = cloudRepository.submitPhoneNumber(phone)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun submitCode(code: String) {
    viewModelScope.launch {
      when (val res = cloudRepository.submitCode(code)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun submitPassword(password: String) {
    viewModelScope.launch {
      when (val res = cloudRepository.submitPassword(password)) {
        is TdOperationResult.Success -> feedbackState.value = null
        is TdOperationResult.Failure -> feedbackState.value = res.message
      }
    }
  }

  fun logout() {
    viewModelScope.launch {
      cloudRepository.logout()
      feedbackState.value = "Session cleared"
    }
  }

  fun clearFeedback() {
    feedbackState.value = null
  }

  class Factory(private val cloudRepository: CloudRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      CloudViewModel(cloudRepository) as T
  }
}
