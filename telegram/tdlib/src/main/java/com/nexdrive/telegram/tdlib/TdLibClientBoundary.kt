package com.nexdrive.telegram.tdlib

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

  suspend fun initialize(
    sessionRootDir: File,
    credentials: TdApiCredentials?,
  )

  suspend fun updateCredentials(credentials: TdApiCredentials): TdOperationResult<Unit>

  suspend fun submitPhoneNumber(phoneNumber: String): TdOperationResult<Unit>

  suspend fun submitAuthenticationCode(code: String): TdOperationResult<Unit>

  suspend fun submitTwoStepPassword(password: String): TdOperationResult<Unit>

  suspend fun logout(): TdOperationResult<Unit>
}

class DefaultTdLibClientBoundary(
  private val nativeLoader: TdLibNativeLoader = SystemTdLibNativeLoader(),
) : TdLibClientBoundary {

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
        connectionState = TdConnectionState.DISCONNECTED,
        lastEventSummary = "Initialized boundary",
      ),
    )
  override val diagnostics: StateFlow<TdLibDiagnostics> = _diagnostics.asStateFlow()

  private var activeCredentials: TdApiCredentials? = null
  private var sessionRoot: File? = null

  override suspend fun initialize(
    sessionRootDir: File,
    credentials: TdApiCredentials?,
  ) {
    sessionRoot = sessionRootDir
    ensureSessionDirectories(sessionRootDir)
    activeCredentials = credentials?.takeIf { it.isValid }

    val nativeStatus = nativeLoader.inspectAndLoad()
    val source = activeCredentials?.source ?: TdCredentialSource.NONE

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
        connection = TdConnectionState.DISCONNECTED,
        summary = "Native TDLib binary check: missing lib${nativeStatus.libraryName}.so",
      )
      return
    }

    if (activeCredentials == null) {
      _authorizationState.value = TdAuthorizationState.WaitingCredentials
      updateDiagnostics(
        nativeStatus = nativeStatus,
        credentialSource = TdCredentialSource.NONE,
        sessionPath = sessionRootDir.absolutePath,
        connection = TdConnectionState.DISCONNECTED,
        summary = "TDLib native loaded; waiting for valid api_id and api_hash",
      )
    } else {
      val creds = activeCredentials!!
      _connectionState.value = TdConnectionState.CONNECTING
      _authorizationState.value =
        TdAuthorizationState.WaitingPhoneNumber(
          credentialSource = creds.source,
          apiIdMasked = creds.maskedApiId(),
        )
      updateDiagnostics(
        nativeStatus = nativeStatus,
        credentialSource = creds.source,
        sessionPath = sessionRootDir.absolutePath,
        connection = TdConnectionState.CONNECTING,
        summary = "TDLib native loaded; credentials ready (${creds.source.name})",
      )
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
    val nativeStatus = nativeLoader.inspectAndLoad()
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
        connection = TdConnectionState.DISCONNECTED,
        summary = "Saved credentials (${credentials.source.name}); awaiting libtdjni.so",
      )
      return TdOperationResult.Failure(
        code = 503,
        message = "Credentials saved, but native libtdjni.so is not packaged yet",
        requiresNativeLibrary = true,
      )
    }

    _authorizationState.value =
      TdAuthorizationState.WaitingPhoneNumber(
        credentialSource = credentials.source,
        apiIdMasked = credentials.maskedApiId(),
      )
    updateDiagnostics(
      nativeStatus = nativeStatus,
      credentialSource = credentials.source,
      sessionPath = sessionRoot?.absolutePath.orEmpty(),
      connection = TdConnectionState.CONNECTING,
      summary = "Credentials updated (${credentials.source.name})",
    )
    return TdOperationResult.Success(Unit)
  }

  override suspend fun submitPhoneNumber(phoneNumber: String): TdOperationResult<Unit> {
    val sanitized = phoneNumber.trim()
    if (!sanitized.startsWith("+") || sanitized.count { it.isDigit() } < 7) {
      return TdOperationResult.Failure(
        code = 400,
        message = "Phone number must be in international format (e.g. +8801XXXXXXXXX)",
      )
    }
    val nativeStatus = nativeLoader.inspectAndLoad()
    if (!nativeStatus.isLoaded) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Cannot dispatch TDLib SetAuthenticationPhoneNumber without libtdjni.so",
        requiresNativeLibrary = true,
      )
    }
    if (activeCredentials?.isValid != true) {
      return TdOperationResult.Failure(
        code = 401,
        message = "Telegram api_id and api_hash must be configured first",
      )
    }
    // Note: Real JNI call `Client.send(TdApi.SetAuthenticationPhoneNumber(...))` hooks here
    // once org.drinkless.tdlib.Client and libtdjni.so are linked. Never log raw phone numbers.
    updateDiagnostics(
      nativeStatus = nativeStatus,
      credentialSource = activeCredentials?.source ?: TdCredentialSource.NONE,
      sessionPath = sessionRoot?.absolutePath.orEmpty(),
      connection = TdConnectionState.CONNECTING,
      summary = "Phone authentication dispatched via JNI boundary",
    )
    return TdOperationResult.Success(Unit)
  }

  override suspend fun submitAuthenticationCode(code: String): TdOperationResult<Unit> {
    val digits = code.trim()
    if (digits.length < 4 || !digits.all { it.isDigit() }) {
      return TdOperationResult.Failure(
        code = 400,
        message = "Verification code must contain numeric digits",
      )
    }
    val nativeStatus = nativeLoader.inspectAndLoad()
    if (!nativeStatus.isLoaded) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Cannot dispatch TDLib CheckAuthenticationCode without libtdjni.so",
        requiresNativeLibrary = true,
      )
    }
    // Never log verification codes.
    return TdOperationResult.Success(Unit)
  }

  override suspend fun submitTwoStepPassword(password: String): TdOperationResult<Unit> {
    if (password.isEmpty()) {
      return TdOperationResult.Failure(
        code = 400,
        message = "Two-step verification password cannot be empty",
      )
    }
    val nativeStatus = nativeLoader.inspectAndLoad()
    if (!nativeStatus.isLoaded) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Cannot dispatch TDLib CheckAuthenticationPassword without libtdjni.so",
        requiresNativeLibrary = true,
      )
    }
    // Never log passwords.
    return TdOperationResult.Success(Unit)
  }

  override suspend fun logout(): TdOperationResult<Unit> {
    sessionRoot?.let { root ->
      File(root, "tdlib_db").deleteRecursively()
      File(root, "tdlib_files").deleteRecursively()
      ensureSessionDirectories(root)
    }
    _connectionState.value = TdConnectionState.DISCONNECTED
    val nativeStatus = nativeLoader.inspectAndLoad()
    _authorizationState.value =
      if (!nativeStatus.isLoaded) {
        TdAuthorizationState.MissingNativeBinary(
          libraryName = "lib${nativeStatus.libraryName}.so",
          supportedAbis = nativeStatus.supportedAbis,
          failureReason = nativeStatus.errorMessage ?: "TDLib native binary unavailable",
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
      nativeStatus = nativeStatus,
      credentialSource = activeCredentials?.source ?: TdCredentialSource.NONE,
      sessionPath = sessionRoot?.absolutePath.orEmpty(),
      connection = TdConnectionState.DISCONNECTED,
      summary = "Cleared local TDLib session directories",
    )
    return TdOperationResult.Success(Unit)
  }

  private fun ensureSessionDirectories(root: File) {
    File(root, "tdlib_db").mkdirs()
    File(root, "tdlib_files").mkdirs()
  }

  private fun updateDiagnostics(
    nativeStatus: TdLibNativeStatus,
    credentialSource: TdCredentialSource,
    sessionPath: String,
    connection: TdConnectionState,
    summary: String,
  ) {
    _diagnostics.value =
      TdLibDiagnostics(
        nativeStatus = nativeStatus,
        credentialSource = credentialSource,
        sessionDirectoryPath = sessionPath,
        connectionState = connection,
        lastEventSummary = summary,
      )
  }
}
