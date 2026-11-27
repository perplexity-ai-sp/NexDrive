package com.nexdrive.telegram.tdlib

/**
 * Represents the actual lifecycle state of Telegram TDLib authorization.
 * Never fabricates an authenticated state when the native TDLib binary is absent.
 */
sealed interface TdAuthorizationState {
  data object CheckingNativeLibrary : TdAuthorizationState

  data class MissingNativeBinary(
    val libraryName: String,
    val supportedAbis: List<String>,
    val failureReason: String,
  ) : TdAuthorizationState

  data object WaitingCredentials : TdAuthorizationState

  data class WaitingPhoneNumber(
    val credentialSource: TdCredentialSource,
    val apiIdMasked: String,
  ) : TdAuthorizationState

  data class WaitingCode(
    val phoneNumberMasked: String,
    val codeLength: Int = 5,
  ) : TdAuthorizationState

  data class WaitingPassword(
    val passwordHint: String,
  ) : TdAuthorizationState

  data class Ready(
    val userId: Long,
    val displayName: String,
    val username: String?,
    val phoneMasked: String,
  ) : TdAuthorizationState

  data object LoggingOut : TdAuthorizationState

  data object Closed : TdAuthorizationState

  data class Error(
    val message: String,
    val recoverable: Boolean = true,
  ) : TdAuthorizationState
}

enum class TdConnectionState {
  DISCONNECTED,
  WAITING_FOR_NETWORK,
  CONNECTING_TO_PROXY,
  CONNECTING,
  UPDATING,
  READY,
}

enum class TdCredentialSource {
  NONE,
  USER_INPUT,
  BUILD_CONFIG_FALLBACK,
}

data class TdApiCredentials(
  val apiId: Int,
  val apiHash: String,
  val source: TdCredentialSource,
) {
  val isValid: Boolean
    get() = apiId > 0 && apiHash.isNotBlank() && apiHash != "UNSET" && apiHash.length >= 16

  fun maskedApiId(): String =
    if (apiId <= 0) "—" else apiId.toString().let { if (it.length > 3) "${it.take(2)}***${it.takeLast(1)}" else "***" }
}

data class TdLibNativeStatus(
  val isLoaded: Boolean,
  val libraryName: String = "tdjni",
  val supportedAbis: List<String> = emptyList(),
  val errorMessage: String? = null,
)

data class TdLibDiagnostics(
  val nativeStatus: TdLibNativeStatus,
  val credentialSource: TdCredentialSource,
  val sessionDirectoryPath: String,
  val connectionState: TdConnectionState,
  val lastEventSummary: String,
)

sealed interface TdOperationResult<out T> {
  data class Success<T>(val data: T) : TdOperationResult<T>

  data class Failure(
    val code: Int,
    val message: String,
    val requiresNativeLibrary: Boolean = false,
  ) : TdOperationResult<Nothing>
}
