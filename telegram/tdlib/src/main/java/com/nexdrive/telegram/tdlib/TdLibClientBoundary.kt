package com.nexdrive.telegram.tdlib

import android.os.Build
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Integration boundary between NexDrive's domain/data layers and official Telegram TDLib.
 *
 * Security guarantees:
 * - Verification codes, 2FA passwords, api_hash, and session tokens are NEVER logged.
 * - Never fabricates Ready/Authenticated states if `libtdjni.so` is not packaged.
 */
interface TdLibClientBoundary {
  val authorizationState: StateFlow<TdAuthorizationState>
  val connectionState: StateFlow<TdConnectionState>
  val diagnostics: StateFlow<TdLibDiagnostics>
  val uploadProgressEvents: Flow<TdUploadProgressEvent>
  val messageSendEvents: Flow<TdMessageSendEvent>

  suspend fun initialize(
    sessionRootDir: File,
    credentials: TdApiCredentials?,
  )

  suspend fun reconnect(): TdOperationResult<Unit>

  fun resetRecoverableError()

  suspend fun updateCredentials(credentials: TdApiCredentials): TdOperationResult<Unit>

  suspend fun submitPhoneNumber(phoneNumber: String): TdOperationResult<Unit>

  suspend fun submitEmailAddress(email: String): TdOperationResult<Unit>

  suspend fun submitEmailCode(code: String): TdOperationResult<Unit>

  suspend fun submitAuthenticationCode(code: String): TdOperationResult<Unit>

  suspend fun submitTwoStepPassword(password: String): TdOperationResult<Unit>

  suspend fun registerUser(firstName: String, lastName: String = ""): TdOperationResult<Unit>

  suspend fun createPrivateChannel(
    title: String,
    description: String = "NexDrive Private Cloud Storage",
  ): TdOperationResult<TdChannelInfo>

  suspend fun listPrivateChannels(): TdOperationResult<List<TdChannelInfo>>

  suspend fun listAvailableConversations(): TdOperationResult<List<TdChatSummary>>

  suspend fun syncChatHistory(
    targetChatId: Long,
    limit: Int = 100,
  ): TdOperationResult<List<TdSyncedCloudMessage>>

  suspend fun downloadThumbnail(
    telegramFileId: Int,
    destinationPath: String,
  ): TdOperationResult<String>

  suspend fun dispatchUpload(request: TdUploadRequest): TdOperationResult<String>

  suspend fun dispatchUploadDetailed(request: TdUploadRequest): TdOperationResult<TdUploadResult>

  suspend fun dispatchDownload(request: TdDownloadRequest): TdOperationResult<String>

  suspend fun logout(): TdOperationResult<Unit>
}

class DefaultTdLibClientBoundary(
  private val nativeLoader: TdLibNativeLoader = SystemTdLibNativeLoader(),
) : TdLibClientBoundary {

  private val jniDispatcher = TdLibJniDispatcher()
  private val initMutex = Mutex()

  private val _authorizationState =
    MutableStateFlow<TdAuthorizationState>(TdAuthorizationState.CheckingNativeLibrary)
  override val authorizationState: StateFlow<TdAuthorizationState> =
    _authorizationState.asStateFlow()

  private val _connectionState = MutableStateFlow(TdConnectionState.DISCONNECTED)
  override val connectionState: StateFlow<TdConnectionState> = _connectionState.asStateFlow()

  private val _diagnostics =
    MutableStateFlow(
      TdLibDiagnostics(
        nativeStatus = TdLibNativeStatus(isLoaded = false),
        credentialSource = TdCredentialSource.NONE,
        sessionDirectoryPath = "",
        hasPersistedSessionDb = false,
        connectionState = TdConnectionState.DISCONNECTED,
        lastEventSummary = "Initialized boundary",
      ),
    )
  override val diagnostics: StateFlow<TdLibDiagnostics> = _diagnostics.asStateFlow()

  private val _uploadProgressEvents = MutableSharedFlow<TdUploadProgressEvent>(extraBufferCapacity = 64)
  override val uploadProgressEvents: Flow<TdUploadProgressEvent> = _uploadProgressEvents.asSharedFlow()

  private val _messageSendEvents = MutableSharedFlow<TdMessageSendEvent>(extraBufferCapacity = 64)
  override val messageSendEvents: Flow<TdMessageSendEvent> = _messageSendEvents.asSharedFlow()

  @Volatile
  private var activeCredentials: TdApiCredentials? = null

  @Volatile
  private var sessionRoot: File? = null

  @Volatile
  private var isUserLogoutInProgress: Boolean = false

  override suspend fun initialize(
    sessionRootDir: File,
    credentials: TdApiCredentials?,
  ) {
    withContext(Dispatchers.IO) {
      initMutex.withLock {
        sessionRoot = sessionRootDir
        ensureSessionDirectories(sessionRootDir)
        activeCredentials = credentials?.takeIf { it.isValid }

        val nativeStatus = nativeLoader.inspectAndLoad()
        val source = activeCredentials?.source ?: TdCredentialSource.NONE
        val hasSessionDb = File(sessionRootDir, "tdlib_db/td.binlog").exists()

        if (!nativeStatus.isLoaded) {
          _connectionState.value = TdConnectionState.DISCONNECTED
          _authorizationState.value =
            TdAuthorizationState.MissingNativeBinary(
              libraryName = "lib${nativeStatus.libraryName}.so",
              supportedAbis = nativeStatus.supportedAbis,
              failureReason = nativeStatus.errorMessage ?: "TDLib native binary unavailable",
            )
          updateDiagnostics(
            nativeStatus = nativeStatus,
            credentialSource = source,
            sessionPath = sessionRootDir.absolutePath,
            hasSessionDb = hasSessionDb,
            connection = TdConnectionState.DISCONNECTED,
            summary = "Native TDLib binary check: missing lib${nativeStatus.libraryName}.so",
          )
          return@withLock
        }

        if (activeCredentials == null) {
          _authorizationState.value = TdAuthorizationState.WaitingCredentials
          updateDiagnostics(
            nativeStatus = nativeStatus,
            credentialSource = TdCredentialSource.NONE,
            sessionPath = sessionRootDir.absolutePath,
            hasSessionDb = hasSessionDb,
            connection = TdConnectionState.DISCONNECTED,
            summary = "TDLib native loaded; waiting for valid api_id and api_hash",
          )
          return@withLock
        }

        val creds = activeCredentials!!
        val systemLang = Locale.getDefault().toLanguageTag().takeIf { it.isNotBlank() } ?: "en"
        val rawManufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val rawModel = Build.MODEL?.trim().orEmpty()
        val fullDeviceModel =
          when {
            rawModel.isNotEmpty() && rawManufacturer.isNotEmpty() &&
              !rawModel.startsWith(rawManufacturer, ignoreCase = true) -> "$rawManufacturer $rawModel"
            rawModel.isNotEmpty() -> rawModel
            rawManufacturer.isNotEmpty() -> rawManufacturer
            else -> "Android"
          }
        val paramsConfig =
          TdLibParametersConfig(
            databaseDirectory = File(sessionRootDir, "tdlib_db").absolutePath,
            filesDirectory = File(sessionRootDir, "tdlib_files").absolutePath,
            apiId = creds.apiId,
            apiHash = creds.apiHash,
            systemLanguageCode = systemLang,
            deviceModel = fullDeviceModel,
            systemVersion = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "14",
            applicationVersion = "NexDrive 1.0",
          )

        // Idempotent guard: if TDLib client is already running, never re-create or clobber live state
        if (jniDispatcher.isClientActive) {
          jniDispatcher.setPendingParameters(paramsConfig, creds.source)
          updateDiagnostics(
            nativeStatus = nativeStatus,
            credentialSource = creds.source,
            sessionPath = sessionRootDir.absolutePath,
            hasSessionDb = hasSessionDb,
            connection = _connectionState.value,
            summary = "TDLib session already active (${creds.source.name}, sessionRecovery=$hasSessionDb)",
          )
          return@withLock
        }

        var started = false
        if (nativeStatus.hasJavaBindings) {
          jniDispatcher.setPendingParameters(paramsConfig, creds.source)
          started =
            jniDispatcher.startClient(
              onAuthStateChanged = { nextState ->
                if (nextState is TdAuthorizationState.Closed && !isUserLogoutInProgress) {
                  val (errCode, errMsg) = jniDispatcher.consumeLastClosedError()
                  val msgUpper = errMsg.orEmpty().uppercase(Locale.US)
                  val isSessionRevoked =
                    errCode == 401 ||
                      errCode == 406 ||
                      msgUpper.contains("SESSION_REVOKED") ||
                      msgUpper.contains("AUTH_KEY_UNREGISTERED") ||
                      msgUpper.contains("AUTH_KEY_DUPLICATED") ||
                      msgUpper.contains("USER_DEACTIVATED") ||
                      msgUpper.contains("SESSION_EXPIRED")
                  if (isSessionRevoked) {
                    runCatching {
                      File(sessionRootDir, "tdlib_db").deleteRecursively()
                      ensureSessionDirectories(sessionRootDir)
                    }
                  }
                  _connectionState.value = TdConnectionState.DISCONNECTED
                  val uiMessage =
                    when {
                      isSessionRevoked && !errMsg.isNullOrBlank() ->
                        "Telegram ended this session ($errMsg). Please sign in again."
                      isSessionRevoked ->
                        "Telegram ended this session. Please sign in again."
                      !errMsg.isNullOrBlank() ->
                        "Telegram connection closed ($errMsg). Tap Reconnect to resume."
                      else ->
                        "Telegram connection closed. Tap Reconnect to resume."
                    }
                  _authorizationState.value =
                    TdAuthorizationState.Error(
                      message = uiMessage,
                      recoverable = true,
                    )
                  _diagnostics.value =
                    _diagnostics.value.copy(
                      connectionState = TdConnectionState.DISCONNECTED,
                      hasPersistedSessionDb = File(sessionRootDir, "tdlib_db/td.binlog").exists(),
                      lastEventSummary =
                        "TDLib session closed (revoked=$isSessionRevoked, code=$errCode, reason=${errMsg ?: "none"})",
                    )
                } else {
                  _authorizationState.value = nextState
                }
              },
              onConnectionStateChanged = { _connectionState.value = it },
              onUploadProgress = { _uploadProgressEvents.tryEmit(it) },
              onMessageSendResult = { _messageSendEvents.tryEmit(it) },
              onError = { err ->
                val current = _authorizationState.value
                if (current is TdAuthorizationState.CheckingNativeLibrary ||
                  current is TdAuthorizationState.WaitingPhoneNumber ||
                  current is TdAuthorizationState.Closed ||
                  current is TdAuthorizationState.Error
                ) {
                  _authorizationState.value = TdAuthorizationState.Error(err)
                }
                _diagnostics.value = _diagnostics.value.copy(lastEventSummary = "TDLib notice: $err")
              },
            )
        }

        if (_connectionState.value == TdConnectionState.DISCONNECTED) {
          _connectionState.value = TdConnectionState.CONNECTING
        }
        if (!started &&
          _authorizationState.value !is TdAuthorizationState.Error &&
          _authorizationState.value !is TdAuthorizationState.Ready
        ) {
          _authorizationState.value =
            TdAuthorizationState.WaitingPhoneNumber(
              credentialSource = creds.source,
              apiIdMasked = creds.maskedApiId(),
            )
        }
        updateDiagnostics(
          nativeStatus = nativeStatus,
          credentialSource = creds.source,
          sessionPath = sessionRootDir.absolutePath,
          hasSessionDb = hasSessionDb,
          connection = _connectionState.value,
          summary = "TDLib native ready (${creds.source.name}, sessionRecovery=$hasSessionDb, started=$started)",
        )
      }
    }
  }

  override suspend fun reconnect(): TdOperationResult<Unit> {
    val root =
      sessionRoot
        ?: return TdOperationResult.Failure(code = 500, message = "Session storage is not initialized yet")
    initialize(root, activeCredentials)
    val state = _authorizationState.value
    return if (state is TdAuthorizationState.MissingNativeBinary) {
      TdOperationResult.Failure(code = 503, message = state.failureReason, requiresNativeLibrary = true)
    } else if (state is TdAuthorizationState.Error) {
      TdOperationResult.Failure(code = 500, message = state.message)
    } else {
      TdOperationResult.Success(Unit)
    }
  }

  override fun resetRecoverableError() {
    val current = _authorizationState.value
    if (current is TdAuthorizationState.Error && current.recoverable) {
      val creds = activeCredentials
      if (creds?.isValid == true) {
        _authorizationState.value =
          TdAuthorizationState.WaitingPhoneNumber(
            credentialSource = creds.source,
            apiIdMasked = creds.maskedApiId(),
          )
      }
    }
  }

  override suspend fun updateCredentials(credentials: TdApiCredentials): TdOperationResult<Unit> {
    if (!credentials.isValid) {
      return TdOperationResult.Failure(
        code = 400,
        message = "Valid numeric api_id and 16+ char api_hash are required",
      )
    }
    activeCredentials = credentials
    val nativeStatus = withContext(Dispatchers.IO) { nativeLoader.inspectAndLoad() }
    val hasSessionDb = sessionRoot?.let { File(it, "tdlib_db/td.binlog").exists() } ?: false

    if (!nativeStatus.isLoaded) {
      _authorizationState.value =
        TdAuthorizationState.MissingNativeBinary(
          libraryName = "lib${nativeStatus.libraryName}.so",
          supportedAbis = nativeStatus.supportedAbis,
          failureReason = nativeStatus.errorMessage ?: "TDLib native binary unavailable",
        )
      updateDiagnostics(
        nativeStatus = nativeStatus,
        credentialSource = credentials.source,
        sessionPath = sessionRoot?.absolutePath.orEmpty(),
        hasSessionDb = hasSessionDb,
        connection = TdConnectionState.DISCONNECTED,
        summary = "Saved credentials (${credentials.source.name}); awaiting libtdjni.so",
      )
      return TdOperationResult.Failure(
        code = 503,
        message = "Credentials saved, but native libtdjni.so is not packaged yet",
        requiresNativeLibrary = true,
      )
    }

    sessionRoot?.let { initialize(it, credentials) }
    return TdOperationResult.Success(Unit)
  }

  private suspend fun ensureClientStartedForAction(): TdLibNativeStatus {
    val status = withContext(Dispatchers.IO) { nativeLoader.inspectAndLoad() }
    if (status.isLoaded && status.hasJavaBindings && !jniDispatcher.isClientActive) {
      sessionRoot?.let { root ->
        initialize(root, activeCredentials)
      }
      return withContext(Dispatchers.IO) { nativeLoader.inspectAndLoad() }
    }
    return status
  }

  override suspend fun submitPhoneNumber(phoneNumber: String): TdOperationResult<Unit> {
    val sanitized = phoneNumber.trim()
    if (!sanitized.startsWith("+") || sanitized.count { it.isDigit() } < 7) {
      return TdOperationResult.Failure(
        code = 400,
        message = "Phone number must be in international format (e.g. +8801XXXXXXXXX)",
      )
    }
    if (activeCredentials?.isValid != true) {
      return TdOperationResult.Failure(
        code = 401,
        message = "Telegram api_id and api_hash must be configured first",
      )
    }
    val nativeStatus = ensureClientStartedForAction()
    if (!nativeStatus.isLoaded) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Cannot dispatch TDLib SetAuthenticationPhoneNumber without libtdjni.so",
        requiresNativeLibrary = true,
      )
    }
    if (nativeStatus.hasJavaBindings && !jniDispatcher.isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Telegram client is not ready yet. Please try again.",
        requiresNativeLibrary = true,
      )
    }
    if (jniDispatcher.isClientActive) {
      val dispatchResult = withContext(Dispatchers.IO) { jniDispatcher.sendPhoneNumber(sanitized) }
      if (dispatchResult is TdOperationResult.Failure) {
        return dispatchResult
      }
    }
    updateDiagnostics(
      nativeStatus = nativeStatus,
      credentialSource = activeCredentials?.source ?: TdCredentialSource.NONE,
      sessionPath = sessionRoot?.absolutePath.orEmpty(),
      hasSessionDb = sessionRoot?.let { File(it, "tdlib_db/td.binlog").exists() } ?: false,
      connection = TdConnectionState.CONNECTING,
      summary = "Phone authentication dispatched via JNI boundary",
    )
    return TdOperationResult.Success(Unit)
  }

  override suspend fun submitEmailAddress(email: String): TdOperationResult<Unit> {
    val cleanEmail = email.trim()
    if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
      return TdOperationResult.Failure(code = 400, message = "Enter a valid email address")
    }
    val nativeStatus = ensureClientStartedForAction()
    if (!nativeStatus.isLoaded) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Telegram service is not available",
        requiresNativeLibrary = true,
      )
    }
    if (nativeStatus.hasJavaBindings && !jniDispatcher.isClientActive) {
      return TdOperationResult.Failure(code = 503, message = "Telegram client is not ready yet. Please try again.")
    }
    return if (jniDispatcher.isClientActive) {
      withContext(Dispatchers.IO) { jniDispatcher.sendEmailAddress(cleanEmail) }
    } else {
      TdOperationResult.Success(Unit)
    }
  }

  override suspend fun submitEmailCode(code: String): TdOperationResult<Unit> {
    val cleanCode = code.trim()
    if (cleanCode.length < 4) {
      return TdOperationResult.Failure(code = 400, message = "Enter the verification code sent to your email")
    }
    val nativeStatus = ensureClientStartedForAction()
    if (!nativeStatus.isLoaded) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Telegram service is not available",
        requiresNativeLibrary = true,
      )
    }
    if (nativeStatus.hasJavaBindings && !jniDispatcher.isClientActive) {
      return TdOperationResult.Failure(code = 503, message = "Telegram client is not ready yet. Please try again.")
    }
    return if (jniDispatcher.isClientActive) {
      withContext(Dispatchers.IO) { jniDispatcher.sendEmailCode(cleanCode) }
    } else {
      TdOperationResult.Success(Unit)
    }
  }

  override suspend fun submitAuthenticationCode(code: String): TdOperationResult<Unit> {
    val digits = code.trim()
    if (digits.length < 4 || !digits.all { it.isDigit() }) {
      return TdOperationResult.Failure(
        code = 400,
        message = "Verification code must contain numeric digits",
      )
    }
    val nativeStatus = ensureClientStartedForAction()
    if (!nativeStatus.isLoaded) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Cannot dispatch TDLib CheckAuthenticationCode without libtdjni.so",
        requiresNativeLibrary = true,
      )
    }
    if (nativeStatus.hasJavaBindings && !jniDispatcher.isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Telegram client is not ready yet. Please try again.",
        requiresNativeLibrary = true,
      )
    }
    return if (jniDispatcher.isClientActive) {
      withContext(Dispatchers.IO) { jniDispatcher.sendAuthCode(digits) }
    } else {
      TdOperationResult.Success(Unit)
    }
  }

  override suspend fun submitTwoStepPassword(password: String): TdOperationResult<Unit> {
    if (password.isEmpty()) {
      return TdOperationResult.Failure(
        code = 400,
        message = "Two-step verification password cannot be empty",
      )
    }
    val nativeStatus = ensureClientStartedForAction()
    if (!nativeStatus.isLoaded) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Cannot dispatch TDLib CheckAuthenticationPassword without libtdjni.so",
        requiresNativeLibrary = true,
      )
    }
    if (nativeStatus.hasJavaBindings && !jniDispatcher.isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Telegram client is not ready yet. Please try again.",
        requiresNativeLibrary = true,
      )
    }
    return if (jniDispatcher.isClientActive) {
      withContext(Dispatchers.IO) { jniDispatcher.sendPassword(password) }
    } else {
      TdOperationResult.Success(Unit)
    }
  }

  override suspend fun registerUser(firstName: String, lastName: String): TdOperationResult<Unit> {
    val cleanFirst = firstName.trim()
    if (cleanFirst.isEmpty()) {
      return TdOperationResult.Failure(code = 400, message = "First name is required")
    }
    val nativeStatus = ensureClientStartedForAction()
    if (!nativeStatus.isLoaded) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Telegram service is not available",
        requiresNativeLibrary = true,
      )
    }
    if (nativeStatus.hasJavaBindings && !jniDispatcher.isClientActive) {
      return TdOperationResult.Failure(code = 503, message = "Telegram client is not ready yet. Please try again.")
    }
    return if (jniDispatcher.isClientActive) {
      withContext(Dispatchers.IO) { jniDispatcher.registerUser(cleanFirst, lastName.trim()) }
    } else {
      TdOperationResult.Success(Unit)
    }
  }

  override suspend fun createPrivateChannel(
    title: String,
    description: String,
  ): TdOperationResult<TdChannelInfo> =
    withContext(Dispatchers.IO) {
      val nativeStatus = nativeLoader.inspectAndLoad()
      if (!nativeStatus.isLoaded || _authorizationState.value !is TdAuthorizationState.Ready) {
        return@withContext TdOperationResult.Failure(
          code = 503,
          message = "Connect Telegram first to create a Private Cloud Channel",
          requiresNativeLibrary = !nativeStatus.isLoaded,
        )
      }
      if (!nativeStatus.hasJavaBindings || !jniDispatcher.isClientActive) {
        return@withContext TdOperationResult.Failure(
          code = 501,
          message = "TDLib client is not active",
          requiresNativeLibrary = !nativeStatus.hasJavaBindings,
        )
      }
      jniDispatcher.createPrivateChannel(title, description)
    }

  override suspend fun listPrivateChannels(): TdOperationResult<List<TdChannelInfo>> =
    withContext(Dispatchers.IO) {
      val nativeStatus = nativeLoader.inspectAndLoad()
      if (!nativeStatus.isLoaded || _authorizationState.value !is TdAuthorizationState.Ready) {
        return@withContext TdOperationResult.Failure(
          code = 503,
          message = "Connect Telegram first to browse Private Channels",
          requiresNativeLibrary = !nativeStatus.isLoaded,
        )
      }
      if (!nativeStatus.hasJavaBindings || !jniDispatcher.isClientActive) {
        return@withContext TdOperationResult.Failure(
          code = 501,
          message = "TDLib client is not active",
          requiresNativeLibrary = !nativeStatus.hasJavaBindings,
        )
      }
      jniDispatcher.listPrivateChannels()
    }

  override suspend fun listAvailableConversations(): TdOperationResult<List<TdChatSummary>> =
    withContext(Dispatchers.IO) {
      val nativeStatus = nativeLoader.inspectAndLoad()
      if (!nativeStatus.isLoaded || _authorizationState.value !is TdAuthorizationState.Ready) {
        return@withContext TdOperationResult.Failure(
          code = 503,
          message = "Connect Telegram first to browse conversations",
          requiresNativeLibrary = !nativeStatus.isLoaded,
        )
      }
      if (!nativeStatus.hasJavaBindings || !jniDispatcher.isClientActive) {
        return@withContext TdOperationResult.Failure(
          code = 501,
          message = "TDLib client is not active",
          requiresNativeLibrary = !nativeStatus.hasJavaBindings,
        )
      }
      jniDispatcher.listAvailableConversations()
    }

  override suspend fun syncChatHistory(
    targetChatId: Long,
    limit: Int,
  ): TdOperationResult<List<TdSyncedCloudMessage>> =
    withContext(Dispatchers.IO) {
      val nativeStatus = nativeLoader.inspectAndLoad()
      if (!nativeStatus.isLoaded || _authorizationState.value !is TdAuthorizationState.Ready) {
        return@withContext TdOperationResult.Failure(
          code = 503,
          message = "Connect Telegram first to sync cloud files",
          requiresNativeLibrary = !nativeStatus.isLoaded,
        )
      }
      if (!nativeStatus.hasJavaBindings || !jniDispatcher.isClientActive) {
        return@withContext TdOperationResult.Failure(
          code = 501,
          message = "TDLib client is not active",
          requiresNativeLibrary = !nativeStatus.hasJavaBindings,
        )
      }
      jniDispatcher.syncChatHistory(targetChatId = targetChatId, limit = limit)
    }

  override suspend fun downloadThumbnail(
    telegramFileId: Int,
    destinationPath: String,
  ): TdOperationResult<String> =
    withContext(Dispatchers.IO) {
      val nativeStatus = nativeLoader.inspectAndLoad()
      if (!nativeStatus.isLoaded || !nativeStatus.hasJavaBindings || !jniDispatcher.isClientActive) {
        return@withContext TdOperationResult.Failure(
          code = 503,
          message = "TDLib client is not active",
          requiresNativeLibrary = !nativeStatus.isLoaded || !nativeStatus.hasJavaBindings,
        )
      }
      jniDispatcher.downloadTdFileById(telegramFileId = telegramFileId, destinationPath = destinationPath)
    }

  override suspend fun dispatchUpload(request: TdUploadRequest): TdOperationResult<String> {
    return when (val res = dispatchUploadDetailed(request)) {
      is TdOperationResult.Success -> TdOperationResult.Success(res.data.messageKey)
      is TdOperationResult.Failure -> res
    }
  }

  override suspend fun dispatchUploadDetailed(request: TdUploadRequest): TdOperationResult<TdUploadResult> =
    withContext(Dispatchers.IO) {
      val nativeStatus = nativeLoader.inspectAndLoad()
      if (!nativeStatus.isLoaded || _authorizationState.value !is TdAuthorizationState.Ready) {
        return@withContext TdOperationResult.Failure(
          code = 503,
          message = "Telegram session must be connected with libtdjni.so to upload files",
          requiresNativeLibrary = !nativeStatus.isLoaded,
        )
      }
      if (!nativeStatus.hasJavaBindings || !jniDispatcher.isClientActive) {
        return@withContext TdOperationResult.Failure(
          code = 501,
          message = "Live SendMessage document upload requires org.drinkless.tdlib bindings",
          requiresNativeLibrary = !nativeStatus.hasJavaBindings,
        )
      }
      jniDispatcher.uploadDocument(request)
    }

  override suspend fun dispatchDownload(request: TdDownloadRequest): TdOperationResult<String> =
    withContext(Dispatchers.IO) {
      val nativeStatus = nativeLoader.inspectAndLoad()
      if (!nativeStatus.isLoaded || _authorizationState.value !is TdAuthorizationState.Ready) {
        return@withContext TdOperationResult.Failure(
          code = 503,
          message = "Telegram session must be connected with libtdjni.so to download files",
          requiresNativeLibrary = !nativeStatus.isLoaded,
        )
      }
      if (!nativeStatus.hasJavaBindings || !jniDispatcher.isClientActive) {
        return@withContext TdOperationResult.Failure(
          code = 501,
          message = "Live DownloadFile stream requires org.drinkless.tdlib bindings",
          requiresNativeLibrary = !nativeStatus.hasJavaBindings,
        )
      }
      jniDispatcher.downloadFile(request)
    }

  override suspend fun logout(): TdOperationResult<Unit> {
    isUserLogoutInProgress = true
    return try {
      val nativeStatus =
        withContext(Dispatchers.IO) {
          if (jniDispatcher.isClientActive) {
            jniDispatcher.sendLogoutAwait()
          }
          sessionRoot?.let { root ->
            File(root, "tdlib_db").deleteRecursively()
            File(root, "tdlib_files").deleteRecursively()
            ensureSessionDirectories(root)
          }
          _connectionState.value = TdConnectionState.DISCONNECTED
          val status = nativeLoader.inspectAndLoad()
          _authorizationState.value =
            if (!status.isLoaded) {
              TdAuthorizationState.MissingNativeBinary(
                libraryName = "lib${status.libraryName}.so",
                supportedAbis = status.supportedAbis,
                failureReason = status.errorMessage ?: "TDLib native binary unavailable",
              )
            } else if (activeCredentials?.isValid == true) {
              TdAuthorizationState.WaitingPhoneNumber(
                credentialSource = activeCredentials!!.source,
                apiIdMasked = activeCredentials!!.maskedApiId(),
              )
            } else {
              TdAuthorizationState.WaitingCredentials
            }
          updateDiagnostics(
            nativeStatus = status,
            credentialSource = activeCredentials?.source ?: TdCredentialSource.NONE,
            sessionPath = sessionRoot?.absolutePath.orEmpty(),
            hasSessionDb = false,
            connection = TdConnectionState.DISCONNECTED,
            summary = "Cleared local TDLib session directories",
          )
          status
        }
      if (nativeStatus.isLoaded && nativeStatus.hasJavaBindings && activeCredentials?.isValid == true) {
        sessionRoot?.let { initialize(it, activeCredentials) }
      }
      TdOperationResult.Success(Unit)
    } finally {
      isUserLogoutInProgress = false
    }
  }

  private fun ensureSessionDirectories(root: File) {
    File(root, "tdlib_db").mkdirs()
    File(root, "tdlib_files").mkdirs()
  }

  private fun updateDiagnostics(
    nativeStatus: TdLibNativeStatus,
    credentialSource: TdCredentialSource,
    sessionPath: String,
    hasSessionDb: Boolean,
    connection: TdConnectionState,
    summary: String,
  ) {
    _diagnostics.value =
      TdLibDiagnostics(
        nativeStatus = nativeStatus,
        credentialSource = credentialSource,
        sessionDirectoryPath = sessionPath,
        hasPersistedSessionDb = hasSessionDb,
        connectionState = connection,
        lastEventSummary = summary,
      )
  }
}
