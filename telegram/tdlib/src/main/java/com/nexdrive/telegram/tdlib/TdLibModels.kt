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

  data object WaitingEmailAddress : TdAuthorizationState

  data class WaitingEmailCode(
    val emailPattern: String,
    val codeLength: Int = 6,
  ) : TdAuthorizationState

  data class WaitingCode(
    val phoneNumberMasked: String,
    val codeLength: Int = 5,
  ) : TdAuthorizationState

  data class WaitingPassword(
    val passwordHint: String,
  ) : TdAuthorizationState

  data object WaitingRegistration : TdAuthorizationState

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

enum class TdLogicalDriveType {
  SAVED_MESSAGES,
  PRIVATE_CHANNEL,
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

data class TdLibParametersConfig(
  val databaseDirectory: String,
  val filesDirectory: String,
  val apiId: Int,
  val apiHash: String,
  val systemLanguageCode: String = "en",
  val deviceModel: String = "Android",
  val systemVersion: String = "14",
  val applicationVersion: String = "1.0",
  val useFileDatabase: Boolean = true,
  val useChatInfoDatabase: Boolean = true,
  val useMessageDatabase: Boolean = true,
  val useSecretChats: Boolean = false,
)

data class TdLibNativeStatus(
  val isLoaded: Boolean,
  val hasJavaBindings: Boolean = false,
  val libraryName: String = "tdjni",
  val supportedAbis: List<String> = emptyList(),
  val errorMessage: String? = null,
)

data class TdLibDiagnostics(
  val nativeStatus: TdLibNativeStatus,
  val credentialSource: TdCredentialSource,
  val sessionDirectoryPath: String,
  val hasPersistedSessionDb: Boolean,
  val connectionState: TdConnectionState,
  val lastEventSummary: String,
)

data class TdUploadRequest(
  val localPath: String,
  val fileName: String,
  val targetChatId: Long,
  val folderId: String,
  val captionIndexJson: String,
  val thumbnailPath: String? = null,
  val thumbnailWidth: Int = 0,
  val thumbnailHeight: Int = 0,
)

data class TdDownloadRequest(
  val telegramFileId: Int,
  val destinationPath: String,
  val chatId: Long = 0L,
  val messageId: Long = 0L,
)

data class TdUploadResult(
  val messageKey: String,
  val chatId: Long,
  val messageId: Long,
  val telegramFileId: Int,
  val isUploadAlreadyCompleted: Boolean = false,
)

data class TdUploadProgressEvent(
  val telegramFileId: Int,
  val uploadedBytes: Long,
  val totalBytes: Long,
  val isUploadingCompleted: Boolean,
)

data class TdMessageSendEvent(
  val chatId: Long,
  val oldMessageId: Long,
  val newMessageId: Long,
  val telegramFileId: Int,
  val succeeded: Boolean,
  val errorMessage: String? = null,
)

data class TdChannelInfo(
  val chatId: Long,
  val title: String,
  val isPrivate: Boolean,
)

data class TdChatSummary(
  val chatId: Long,
  val title: String,
  val kindLabel: String,
  val isSavedMessages: Boolean = false,
  val isChannel: Boolean = false,
  val isGroup: Boolean = false,
)

data class TdSyncedCloudMessage(
  val chatId: Long,
  val messageId: Long,
  val telegramFileId: Int,
  val thumbnailFileId: Int,
  val fileName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val dateMillis: Long,
  val caption: String,
)

sealed interface TdOperationResult<out T> {
  data class Success<T>(val data: T) : TdOperationResult<T>

  data class Failure(
    val code: Int,
    val message: String,
    val requiresNativeLibrary: Boolean = false,
  ) : TdOperationResult<Nothing>
}
