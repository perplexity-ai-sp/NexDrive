package com.nexdrive.telegram.tdlib

import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Dynamic runtime bridge to official `org.drinkless.tdlib.Client` and `org.drinkless.tdlib.TdApi`.
 *
 * When `libtdjni.so` and official `org.drinkless.tdlib` generated Java classes are packaged
 * into the app, this dispatcher instantiates the real TDLib Client and routes requests/updates
 * without needing compile-time hard-linking when building without NDK binaries.
 */
internal class TdLibJniDispatcher {

  @Volatile
  private var clientInstance: Any? = null

  @Volatile
  private var sendMethod: java.lang.reflect.Method? = null

  @Volatile
  private var pendingParamsConfig: TdLibParametersConfig? = null

  @Volatile
  private var pendingCredSource: TdCredentialSource = TdCredentialSource.NONE

  @Volatile
  private var cachedSelfUserId: Long = 0L

  @Volatile
  private var pendingTdlibParamsDispatch: Boolean = false

  @Volatile
  private var activeAuthCallback: ((TdAuthorizationState) -> Unit)? = null

  @Volatile
  private var activeErrorCallback: ((String) -> Unit)? = null

  @Volatile
  private var logoutClosedDeferred: CompletableDeferred<Unit>? = null

  @Volatile
  private var lastTdErrorCode: Int = 0

  @Volatile
  private var lastTdErrorMessage: String? = null

  @Volatile
  private var lastTdErrorAtMs: Long = 0L

  val isClientActive: Boolean
    get() = clientInstance != null

  fun consumeLastClosedError(): Pair<Int, String?> {
    val ageMs = System.currentTimeMillis() - lastTdErrorAtMs
    val code = if (ageMs in 0L..120_000L) lastTdErrorCode else 0
    val msg = if (ageMs in 0L..120_000L) lastTdErrorMessage else null
    lastTdErrorCode = 0
    lastTdErrorMessage = null
    lastTdErrorAtMs = 0L
    return code to msg
  }

  private fun recordTdError(code: Int, message: String?) {
    if (message.isNullOrBlank() && code == 0) return
    lastTdErrorCode = code
    lastTdErrorMessage = message
    lastTdErrorAtMs = System.currentTimeMillis()
  }

  fun setPendingParameters(
    config: TdLibParametersConfig,
    credentialSource: TdCredentialSource,
  ) {
    pendingParamsConfig = config
    pendingCredSource = credentialSource
  }

  @Synchronized
  fun startClient(
    onAuthStateChanged: (TdAuthorizationState) -> Unit,
    onConnectionStateChanged: (TdConnectionState) -> Unit,
    onUploadProgress: (TdUploadProgressEvent) -> Unit = {},
    onMessageSendResult: (TdMessageSendEvent) -> Unit = {},
    onError: (String) -> Unit,
  ): Boolean {
    activeAuthCallback = onAuthStateChanged
    activeErrorCallback = onError
    if (clientInstance != null) return true
    return try {
      val clientClass = Class.forName("org.drinkless.tdlib.Client")
      val resultHandlerInterface = Class.forName("org.drinkless.tdlib.Client\$ResultHandler")
      val exceptionHandlerInterface = Class.forName("org.drinkless.tdlib.Client\$ExceptionHandler")
      val tdObjectClass = Class.forName("org.drinkless.tdlib.TdApi\$Object")
      val functionClass = Class.forName("org.drinkless.tdlib.TdApi\$Function")

      // Resolve sendMethod before Client.create so early callbacks never miss it
      sendMethod = clientClass.getMethod("send", functionClass, resultHandlerInterface, exceptionHandlerInterface)
      pendingTdlibParamsDispatch = false

      val updateHandler =
        createSafeProxy(clientClass.classLoader, resultHandlerInterface) { methodName, args ->
          if (methodName == "onResult" && args != null && args.isNotEmpty()) {
            handleTdUpdate(
              updateObj = args[0],
              onAuthStateChanged = onAuthStateChanged,
              onConnectionStateChanged = onConnectionStateChanged,
              onUploadProgress = onUploadProgress,
              onMessageSendResult = onMessageSendResult,
              onError = onError,
            )
          }
        }

      val exceptionHandler =
        createSafeProxy(clientClass.classLoader, exceptionHandlerInterface) { _, args ->
          val err = args?.firstOrNull() as? Throwable
          onError(err?.message ?: "TDLib runtime exception")
        }

      // Configure TDLib internal log verbosity = 1 (errors only) synchronously if Client.execute exists
      runCatching {
        val setLogVerbosity =
          instantiateTdObject("org.drinkless.tdlib.TdApi\$SetLogVerbosityLevel") {
            setFieldIfPresent(it, "newVerbosityLevel", 1)
          }
        if (setLogVerbosity != null) {
          val executeMethod = clientClass.getMethod("execute", functionClass)
          executeMethod.invoke(null, setLogVerbosity)
        }
      }

      val createMethod =
        clientClass.getMethod(
          "create",
          resultHandlerInterface,
          exceptionHandlerInterface,
          exceptionHandlerInterface,
        )
      val instance = createMethod.invoke(null, updateHandler, exceptionHandler, exceptionHandler)
      clientInstance = instance

      // Flush deferred SetTdlibParameters if UpdateAuthorizationState fired inside Client.create
      if (pendingTdlibParamsDispatch) {
        pendingTdlibParamsDispatch = false
        pendingParamsConfig?.let { cfg -> sendSetTdlibParameters(cfg, onError) }
      } else {
        // Also query current authorization state in case initial update arrived before clientInstance assignment
        instantiateTdObject("org.drinkless.tdlib.TdApi\$GetAuthorizationState") {}?.let { getStateFn ->
          sendGetAuthStateFallback(getStateFn, onAuthStateChanged, onError)
        }
      }
      tdObjectClass.name.isNotEmpty()
    } catch (t: Throwable) {
      sendMethod = null
      clientInstance = null
      onError(t.message ?: "Failed to initialize TDLib client")
      false
    }
  }

  private fun buildSetTdlibParametersFunction(config: TdLibParametersConfig): Any? =
    runCatching {
      val lang = config.systemLanguageCode.ifBlank { "en" }
      val device = config.deviceModel.ifBlank { "Android" }
      val sysVer = config.systemVersion.ifBlank { "14" }
      val appVer = config.applicationVersion.ifBlank { "1.0" }
      val encKey = ByteArray(0)
      instantiateTdObject("org.drinkless.tdlib.TdApi\$SetTdlibParameters") { obj ->
        setFieldStrict(obj, "useTestDc", false)
        setFieldStrict(obj, "databaseDirectory", config.databaseDirectory)
        setFieldStrict(obj, "filesDirectory", config.filesDirectory)
        setFieldIfPresent(obj, "databaseEncryptionKey", encKey)
        setFieldIfPresent(obj, "useFileDatabase", config.useFileDatabase)
        setFieldIfPresent(obj, "useChatInfoDatabase", config.useChatInfoDatabase)
        setFieldIfPresent(obj, "useMessageDatabase", config.useMessageDatabase)
        setFieldIfPresent(obj, "useSecretChats", config.useSecretChats)
        setFieldStrict(obj, "apiId", config.apiId)
        setFieldStrict(obj, "apiHash", config.apiHash)
        setFieldStrict(obj, "systemLanguageCode", lang)
        setFieldStrict(obj, "deviceModel", device)
        setFieldStrict(obj, "systemVersion", sysVer)
        setFieldStrict(obj, "applicationVersion", appVer)
        setFieldIfPresent(obj, "enableStorageOptimizer", true)
        setFieldIfPresent(obj, "ignoreFileNames", false)
      }
    }.getOrNull()

  fun sendSetTdlibParameters(config: TdLibParametersConfig, onFailure: (String) -> Unit) {
    pendingParamsConfig = config
    if (clientInstance == null) {
      pendingTdlibParamsDispatch = true
      return
    }
    try {
      val fn = buildSetTdlibParametersFunction(config)
        ?: error("Unable to instantiate TdApi.SetTdlibParameters")
      sendRaw(fn, onFailure)
    } catch (t: Throwable) {
      onFailure(t.message ?: "Failed to dispatch SetTdlibParameters")
    }
  }

  suspend fun sendPhoneNumber(phone: String): TdOperationResult<Unit> {
    if (!isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Telegram client is not ready yet. Please try again.",
        requiresNativeLibrary = true,
      )
    }
    when (val sync = ensureAuthStateBeforeAction(expectedState = "AuthorizationStateWaitPhoneNumber")) {
      is AuthPreflightResult.AlreadyAdvanced -> return TdOperationResult.Success(Unit)
      is AuthPreflightResult.Error -> return TdOperationResult.Failure(code = 500, message = sync.message)
      AuthPreflightResult.Proceed -> Unit
    }
    val fn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$SetAuthenticationPhoneNumber") { obj ->
        setFieldIfPresent(obj, "phoneNumber", phone)
        setFieldIfPresent(obj, "settings", null)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build SetAuthenticationPhoneNumber")
    return sendAwait(fn, timeoutMs = 30_000L).fold(
      onSuccess = { TdOperationResult.Success(Unit) },
      onFailure = { err -> TdOperationResult.Failure(code = 400, message = err.message ?: "Failed to send login code") },
    )
  }

  suspend fun sendEmailAddress(email: String): TdOperationResult<Unit> {
    if (!isClientActive) {
      return TdOperationResult.Failure(code = 503, message = "Telegram client is not ready yet.", requiresNativeLibrary = true)
    }
    val fn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$SetAuthenticationEmailAddress") { obj ->
        setFieldIfPresent(obj, "emailAddress", email.trim())
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build SetAuthenticationEmailAddress")
    return sendAwait(fn, timeoutMs = 30_000L).fold(
      onSuccess = { TdOperationResult.Success(Unit) },
      onFailure = { err -> TdOperationResult.Failure(code = 400, message = err.message ?: "Failed to submit email") },
    )
  }

  suspend fun sendEmailCode(code: String): TdOperationResult<Unit> {
    if (!isClientActive) {
      return TdOperationResult.Failure(code = 503, message = "Telegram client is not ready yet.", requiresNativeLibrary = true)
    }
    val authObj =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$EmailAddressAuthenticationCode") { obj ->
        setFieldIfPresent(obj, "code", code.trim())
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build EmailAddressAuthenticationCode")
    val fn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$CheckAuthenticationEmailCode") { obj ->
        setFieldIfPresent(obj, "code", authObj)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build CheckAuthenticationEmailCode")
    return sendAwait(fn, timeoutMs = 30_000L).fold(
      onSuccess = { TdOperationResult.Success(Unit) },
      onFailure = { err -> TdOperationResult.Failure(code = 400, message = err.message ?: "Invalid email code") },
    )
  }

  suspend fun sendAuthCode(code: String): TdOperationResult<Unit> {
    if (!isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Telegram client is not ready yet. Please try again.",
        requiresNativeLibrary = true,
      )
    }
    when (val sync = ensureAuthStateBeforeAction(expectedState = "AuthorizationStateWaitCode")) {
      is AuthPreflightResult.AlreadyAdvanced -> return TdOperationResult.Success(Unit)
      is AuthPreflightResult.Error -> return TdOperationResult.Failure(code = 500, message = sync.message)
      AuthPreflightResult.Proceed -> Unit
    }
    val fn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$CheckAuthenticationCode") { obj ->
        setFieldIfPresent(obj, "code", code)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build CheckAuthenticationCode")
    return sendAwait(fn, timeoutMs = 30_000L).fold(
      onSuccess = { TdOperationResult.Success(Unit) },
      onFailure = { err -> TdOperationResult.Failure(code = 400, message = err.message ?: "Invalid verification code") },
    )
  }

  suspend fun sendPassword(password: String): TdOperationResult<Unit> {
    if (!isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "Telegram client is not ready yet. Please try again.",
        requiresNativeLibrary = true,
      )
    }
    when (val sync = ensureAuthStateBeforeAction(expectedState = "AuthorizationStateWaitPassword")) {
      is AuthPreflightResult.AlreadyAdvanced -> return TdOperationResult.Success(Unit)
      is AuthPreflightResult.Error -> return TdOperationResult.Failure(code = 500, message = sync.message)
      AuthPreflightResult.Proceed -> Unit
    }
    val fn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$CheckAuthenticationPassword") { obj ->
        setFieldIfPresent(obj, "password", password)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build CheckAuthenticationPassword")
    return sendAwait(fn, timeoutMs = 30_000L).fold(
      onSuccess = { TdOperationResult.Success(Unit) },
      onFailure = { err -> TdOperationResult.Failure(code = 401, message = err.message ?: "Incorrect two-step password") },
    )
  }

  suspend fun registerUser(firstName: String, lastName: String): TdOperationResult<Unit> {
    if (!isClientActive) {
      return TdOperationResult.Failure(code = 503, message = "Telegram client is not ready yet.", requiresNativeLibrary = true)
    }
    val fn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$RegisterUser") { obj ->
        setFieldIfPresent(obj, "firstName", firstName.trim())
        setFieldIfPresent(obj, "lastName", lastName.trim())
        setFieldIfPresent(obj, "disableNotification", false)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build RegisterUser")
    return sendAwait(fn, timeoutMs = 30_000L).fold(
      onSuccess = { TdOperationResult.Success(Unit) },
      onFailure = { err -> TdOperationResult.Failure(code = 400, message = err.message ?: "Failed to complete registration") },
    )
  }

  suspend fun sendLogoutAwait(): Result<Any> {
    cachedSelfUserId = 0L
    if (!isClientActive) return Result.success(Unit)
    val closedDeferred = CompletableDeferred<Unit>()
    logoutClosedDeferred = closedDeferred
    val fn = instantiateTdObject("org.drinkless.tdlib.TdApi\$LogOut") {}
      ?: run {
        logoutClosedDeferred = null
        return Result.failure(IllegalStateException("Unable to instantiate TdApi.LogOut"))
      }
    val res = sendAwait(fn, timeoutMs = 8_000L)
    if (res.isSuccess) {
      withTimeoutOrNull(4_000L) { closedDeferred.await() }
    }
    logoutClosedDeferred = null
    return res
  }

  private sealed interface AuthPreflightResult {
    data object Proceed : AuthPreflightResult
    data object AlreadyAdvanced : AuthPreflightResult
    data class Error(val message: String) : AuthPreflightResult
  }

  private suspend fun ensureAuthStateBeforeAction(expectedState: String): AuthPreflightResult {
    val getAuthFn = instantiateTdObject("org.drinkless.tdlib.TdApi\$GetAuthorizationState") {}
      ?: return AuthPreflightResult.Proceed
    val stateObj = sendAwait(getAuthFn, timeoutMs = 10_000L).getOrNull()
      ?: return AuthPreflightResult.Proceed
    val simpleName = stateObj.javaClass.simpleName
    if (simpleName == expectedState) return AuthPreflightResult.Proceed

    if (simpleName == "AuthorizationStateWaitTdlibParameters") {
      val cfg = pendingParamsConfig
        ?: return AuthPreflightResult.Error("Telegram configuration is still loading. Please try again.")
      val paramsFn = buildSetTdlibParametersFunction(cfg)
        ?: return AuthPreflightResult.Error("Failed to prepare Telegram parameters.")
      val paramsRes = sendAwait(paramsFn, timeoutMs = 15_000L)
      if (paramsRes.isFailure) {
        return AuthPreflightResult.Error(paramsRes.exceptionOrNull()?.message ?: "Telegram configuration failed")
      }
      val nextState = sendAwait(getAuthFn, timeoutMs = 10_000L).getOrNull()
      val nextName = nextState?.javaClass?.simpleName
      if (nextName == expectedState) return AuthPreflightResult.Proceed
      if (nextState != null) {
        activeAuthCallback?.let { cb ->
          handleAuthorizationStateObject(nextState, cb, activeErrorCallback ?: {})
        }
        if (nextName == "AuthorizationStateReady" ||
          nextName == "AuthorizationStateWaitCode" ||
          nextName == "AuthorizationStateWaitPassword" ||
          nextName == "AuthorizationStateWaitEmailAddress" ||
          nextName == "AuthorizationStateWaitEmailCode" ||
          nextName == "AuthorizationStateWaitRegistration"
        ) {
          return AuthPreflightResult.AlreadyAdvanced
        }
      }
      return AuthPreflightResult.Proceed
    }

    activeAuthCallback?.let { cb ->
      handleAuthorizationStateObject(stateObj, cb, activeErrorCallback ?: {})
    }
    return if (simpleName == "AuthorizationStateReady" ||
      simpleName == "AuthorizationStateWaitCode" ||
      simpleName == "AuthorizationStateWaitPassword" ||
      simpleName == "AuthorizationStateWaitEmailAddress" ||
      simpleName == "AuthorizationStateWaitEmailCode" ||
      simpleName == "AuthorizationStateWaitRegistration"
    ) {
      AuthPreflightResult.AlreadyAdvanced
    } else {
      AuthPreflightResult.Proceed
    }
  }

  suspend fun createPrivateChannel(
    title: String,
    description: String,
  ): TdOperationResult<TdChannelInfo> {
    if (!isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "TDLib client is not active",
        requiresNativeLibrary = true,
      )
    }
    val cleanTitle = title.trim().ifBlank { "NexDrive Cloud" }.take(128)
    val fn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$CreateNewSupergroupChat") { obj ->
        setFieldIfPresent(obj, "title", cleanTitle)
        setFieldIfPresent(obj, "isForum", false)
        setFieldIfPresent(obj, "isChannel", true)
        setFieldIfPresent(obj, "description", description.trim().take(255))
        setFieldIfPresent(obj, "location", null)
        setFieldIfPresent(obj, "messageAutoDeleteTime", 0)
        setFieldIfPresent(obj, "forImport", false)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build CreateNewSupergroupChat")

    val chatObj =
      sendAwait(fn, timeoutMs = 30_000L).getOrElse { err ->
        return TdOperationResult.Failure(code = 500, message = err.message ?: "Failed to create private channel")
      }
    val chatId = getLongField(chatObj, "id")
      ?: return TdOperationResult.Failure(code = 500, message = "Channel chat ID missing")
    val resolvedTitle = getStringField(chatObj, "title")?.ifBlank { cleanTitle } ?: cleanTitle
    return TdOperationResult.Success(
      TdChannelInfo(chatId = chatId, title = resolvedTitle, isPrivate = true),
    )
  }

  suspend fun listPrivateChannels(): TdOperationResult<List<TdChannelInfo>> {
    if (!isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "TDLib client is not active",
        requiresNativeLibrary = true,
      )
    }
    val mainChatList = instantiateTdObject("org.drinkless.tdlib.TdApi\$ChatListMain") {}
    val loadChatsFn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$LoadChats") { obj ->
        setFieldIfPresent(obj, "chatList", mainChatList)
        setFieldIfPresent(obj, "limit", 60)
      }
    if (loadChatsFn != null) {
      sendAwait(loadChatsFn, timeoutMs = 10_000L)
    }
    val getChatsFn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$GetChats") { obj ->
        setFieldIfPresent(obj, "chatList", mainChatList)
        setFieldIfPresent(obj, "limit", 60)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build GetChats")

    val chatsObj =
      sendAwait(getChatsFn, timeoutMs = 15_000L).getOrElse { err ->
        return TdOperationResult.Failure(code = 500, message = err.message ?: "Unable to fetch Telegram chats")
      }
    val chatIds = getLongArrayField(chatsObj, "chatIds") ?: LongArray(0)
    val channels = mutableListOf<TdChannelInfo>()
    for (chatId in chatIds) {
      val getChatFn =
        instantiateTdObject("org.drinkless.tdlib.TdApi\$GetChat") { obj ->
          setFieldIfPresent(obj, "chatId", chatId)
        } ?: continue
      val chatObj = sendAwait(getChatFn, timeoutMs = 5_000L).getOrNull() ?: continue
      val chatType = getFieldValue(chatObj, "type") ?: continue
      if (chatType.javaClass.simpleName == "ChatTypeSupergroup") {
        val isChannel = getBooleanField(chatType, "isChannel") ?: false
        if (isChannel) {
          val supergroupId = getLongField(chatType, "supergroupId") ?: 0L
          val isPrivate =
            if (supergroupId != 0L) {
              val getSgFn =
                instantiateTdObject("org.drinkless.tdlib.TdApi\$GetSupergroup") { obj ->
                  setFieldIfPresent(obj, "supergroupId", supergroupId)
                }
              val sg = getSgFn?.let { sendAwait(it, timeoutMs = 5_000L).getOrNull() }
              val usernames = sg?.let { getFieldValue(it, "usernames") }
              val editable = usernames?.let { getStringField(it, "editableUsername") }
              editable.isNullOrBlank()
            } else {
              true
            }
          val title = getStringField(chatObj, "title").orEmpty().ifBlank { "Channel $chatId" }
          channels.add(TdChannelInfo(chatId = chatId, title = title, isPrivate = isPrivate))
        }
      }
    }
    return TdOperationResult.Success(channels)
  }

  suspend fun listAvailableConversations(): TdOperationResult<List<TdChatSummary>> {
    if (!isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "TDLib client is not active",
        requiresNativeLibrary = true,
      )
    }
    val items =
      mutableListOf(
        TdChatSummary(
          chatId = 0L,
          title = "Saved Messages",
          kindLabel = "Personal Cloud",
          isSavedMessages = true,
        ),
      )
    val mainChatList = instantiateTdObject("org.drinkless.tdlib.TdApi\$ChatListMain") {}
    val loadChatsFn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$LoadChats") { obj ->
        setFieldIfPresent(obj, "chatList", mainChatList)
        setFieldIfPresent(obj, "limit", 80)
      }
    if (loadChatsFn != null) {
      sendAwait(loadChatsFn, timeoutMs = 10_000L)
    }
    val getChatsFn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$GetChats") { obj ->
        setFieldIfPresent(obj, "chatList", mainChatList)
        setFieldIfPresent(obj, "limit", 80)
      } ?: return TdOperationResult.Success(items)

    val chatsObj = sendAwait(getChatsFn, timeoutMs = 15_000L).getOrNull()
      ?: return TdOperationResult.Success(items)
    val selfUserId = resolveSelfUserId() ?: 0L
    val chatIds = getLongArrayField(chatsObj, "chatIds") ?: LongArray(0)
    for (chatId in chatIds) {
      val getChatFn =
        instantiateTdObject("org.drinkless.tdlib.TdApi\$GetChat") { obj ->
          setFieldIfPresent(obj, "chatId", chatId)
        } ?: continue
      val chatObj = sendAwait(getChatFn, timeoutMs = 5_000L).getOrNull() ?: continue
      val chatType = getFieldValue(chatObj, "type") ?: continue
      val typeName = chatType.javaClass.simpleName
      if (typeName == "ChatTypeSecret") continue
      if (typeName == "ChatTypePrivate") {
        val userId = getLongField(chatType, "userId") ?: 0L
        if (userId == 0L || userId == selfUserId) continue
      }
      val title = getStringField(chatObj, "title").orEmpty().ifBlank { "Chat $chatId" }
      val isChannel =
        typeName == "ChatTypeSupergroup" && (getBooleanField(chatType, "isChannel") ?: false)
      val isGroup =
        typeName == "ChatTypeBasicGroup" || (typeName == "ChatTypeSupergroup" && !isChannel)
      val kindLabel =
        when {
          isChannel -> "Channel"
          isGroup -> "Group"
          else -> "Private Chat"
        }
      items.add(
        TdChatSummary(
          chatId = chatId,
          title = title,
          kindLabel = kindLabel,
          isSavedMessages = false,
          isChannel = isChannel,
          isGroup = isGroup,
        ),
      )
    }
    return TdOperationResult.Success(items)
  }

  suspend fun syncChatHistory(
    targetChatId: Long,
    limit: Int = 100,
  ): TdOperationResult<List<TdSyncedCloudMessage>> {
    if (!isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "TDLib client is not active",
        requiresNativeLibrary = true,
      )
    }
    val resolvedChatId =
      if (targetChatId != 0L) {
        val getChatFn =
          instantiateTdObject("org.drinkless.tdlib.TdApi\$GetChat") { obj ->
            setFieldIfPresent(obj, "chatId", targetChatId)
          } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build GetChat")
        if (sendAwait(getChatFn, timeoutMs = 10_000L).isFailure) {
          val mainChatList = instantiateTdObject("org.drinkless.tdlib.TdApi\$ChatListMain") {}
          val loadChatsFn =
            instantiateTdObject("org.drinkless.tdlib.TdApi\$LoadChats") { obj ->
              setFieldIfPresent(obj, "chatList", mainChatList)
              setFieldIfPresent(obj, "limit", 100)
            }
          if (loadChatsFn != null) sendAwait(loadChatsFn, timeoutMs = 10_000L)
          sendAwait(getChatFn, timeoutMs = 10_000L).getOrElse {
            return TdOperationResult.Failure(
              code = 404,
              message = "Linked Telegram conversation not found. Switch to Saved Messages or pick another chat.",
            )
          }
        }
        targetChatId
      } else {
        val userId = resolveSelfUserId()
          ?: return TdOperationResult.Failure(code = 401, message = "Unable to resolve Saved Messages chat")
        val createChatFn =
          instantiateTdObject("org.drinkless.tdlib.TdApi\$CreatePrivateChat") { obj ->
            setFieldIfPresent(obj, "userId", userId)
            setFieldIfPresent(obj, "force", false)
          } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build CreatePrivateChat")
        val chatObj = sendAwait(createChatFn, timeoutMs = 10_000L).getOrElse { err ->
          return TdOperationResult.Failure(code = 500, message = err.message ?: "Failed to open Saved Messages")
        }
        getLongField(chatObj, "id")
          ?: return TdOperationResult.Failure(code = 500, message = "Saved Messages chat ID missing")
      }

    val collected = mutableListOf<TdSyncedCloudMessage>()
    var fromMessageId = 0L
    var safetyBatch = 0
    val clampedTarget = limit.coerceIn(20, 200)
    while (collected.size < clampedTarget && safetyBatch < 5) {
      safetyBatch++
      val batchFn =
        instantiateTdObject("org.drinkless.tdlib.TdApi\$GetChatHistory") { obj ->
          setFieldIfPresent(obj, "chatId", resolvedChatId)
          setFieldIfPresent(obj, "fromMessageId", fromMessageId)
          setFieldIfPresent(obj, "offset", 0)
          setFieldIfPresent(obj, "limit", 50)
          setFieldIfPresent(obj, "onlyLocal", false)
        } ?: break
      val messagesObj = sendAwait(batchFn, timeoutMs = 15_000L).getOrNull() ?: break
      val messages = getFieldValue(messagesObj, "messages") as? Array<*> ?: break
      if (messages.isEmpty()) break
      var lastMsgIdInBatch = 0L
      for (msg in messages) {
        if (msg == null) continue
        val msgId = getLongField(msg, "id") ?: 0L
        if (msgId != 0L) lastMsgIdInBatch = msgId
        parseSyncedCloudMessage(resolvedChatId, msg)?.let { collected.add(it) }
      }
      if (lastMsgIdInBatch == 0L || lastMsgIdInBatch == fromMessageId) break
      fromMessageId = lastMsgIdInBatch
    }
    return TdOperationResult.Success(collected)
  }

  private fun parseSyncedCloudMessage(chatId: Long, msgObj: Any): TdSyncedCloudMessage? {
    val messageId = getLongField(msgObj, "id") ?: return null
    val dateSec = getIntField(msgObj, "date") ?: 0
    val dateMillis = if (dateSec > 0) dateSec * 1000L else System.currentTimeMillis()
    val content = getFieldValue(msgObj, "content") ?: return null
    val caption =
      getFieldValue(content, "caption")?.let { getStringField(it, "text") }.orEmpty()

    return when (content.javaClass.simpleName) {
      "MessageDocument" -> {
        val doc = getFieldValue(content, "document") ?: return null
        val tdFile = getFieldValue(doc, "document") ?: return null
        val fileId = getIntField(tdFile, "id") ?: 0
        val size = getLongField(tdFile, "size") ?: getLongField(tdFile, "expectedSize") ?: 0L
        val fileName = getStringField(doc, "fileName")?.ifBlank { null } ?: "document_$messageId"
        val mime = getStringField(doc, "mimeType")?.ifBlank { null } ?: "application/octet-stream"
        val thumbFileId =
          getFieldValue(doc, "thumbnail")?.let { getFieldValue(it, "file") }?.let { getIntField(it, "id") } ?: 0
        TdSyncedCloudMessage(
          chatId = chatId,
          messageId = messageId,
          telegramFileId = fileId,
          thumbnailFileId = thumbFileId,
          fileName = fileName,
          mimeType = mime,
          sizeBytes = size,
          dateMillis = dateMillis,
          caption = caption,
        )
      }
      "MessagePhoto" -> {
        val photo = getFieldValue(content, "photo") ?: return null
        val sizes = getFieldValue(photo, "sizes") as? Array<*> ?: return null
        val fullObj = sizes.lastOrNull()?.let { getFieldValue(it, "photo") } ?: return null
        val thumbObj = sizes.firstOrNull()?.let { getFieldValue(it, "photo") }
        val fileId = getIntField(fullObj, "id") ?: 0
        val thumbId = thumbObj?.let { getIntField(it, "id") } ?: fileId
        val size = getLongField(fullObj, "size") ?: getLongField(fullObj, "expectedSize") ?: 0L
        TdSyncedCloudMessage(
          chatId = chatId,
          messageId = messageId,
          telegramFileId = fileId,
          thumbnailFileId = thumbId,
          fileName = "Photo_$messageId.jpg",
          mimeType = "image/jpeg",
          sizeBytes = size,
          dateMillis = dateMillis,
          caption = caption,
        )
      }
      "MessageVideo" -> {
        val video = getFieldValue(content, "video") ?: return null
        val tdFile = getFieldValue(video, "video") ?: return null
        val fileId = getIntField(tdFile, "id") ?: 0
        val size = getLongField(tdFile, "size") ?: getLongField(tdFile, "expectedSize") ?: 0L
        val fileName = getStringField(video, "fileName")?.ifBlank { null } ?: "Video_$messageId.mp4"
        val mime = getStringField(video, "mimeType")?.ifBlank { null } ?: "video/mp4"
        val thumbFileId =
          getFieldValue(video, "thumbnail")?.let { getFieldValue(it, "file") }?.let { getIntField(it, "id") } ?: 0
        TdSyncedCloudMessage(
          chatId = chatId,
          messageId = messageId,
          telegramFileId = fileId,
          thumbnailFileId = thumbFileId,
          fileName = fileName,
          mimeType = mime,
          sizeBytes = size,
          dateMillis = dateMillis,
          caption = caption,
        )
      }
      "MessageAudio" -> {
        val audio = getFieldValue(content, "audio") ?: return null
        val tdFile = getFieldValue(audio, "audio") ?: return null
        val fileId = getIntField(tdFile, "id") ?: 0
        val size = getLongField(tdFile, "size") ?: getLongField(tdFile, "expectedSize") ?: 0L
        val fileName = getStringField(audio, "fileName")?.ifBlank { null } ?: "Audio_$messageId.mp3"
        val mime = getStringField(audio, "mimeType")?.ifBlank { null } ?: "audio/mpeg"
        TdSyncedCloudMessage(
          chatId = chatId,
          messageId = messageId,
          telegramFileId = fileId,
          thumbnailFileId = 0,
          fileName = fileName,
          mimeType = mime,
          sizeBytes = size,
          dateMillis = dateMillis,
          caption = caption,
        )
      }
      "MessageAnimation" -> {
        val anim = getFieldValue(content, "animation") ?: return null
        val tdFile = getFieldValue(anim, "animation") ?: return null
        val fileId = getIntField(tdFile, "id") ?: 0
        val size = getLongField(tdFile, "size") ?: getLongField(tdFile, "expectedSize") ?: 0L
        val fileName = getStringField(anim, "fileName")?.ifBlank { null } ?: "Animation_$messageId.mp4"
        val mime = getStringField(anim, "mimeType")?.ifBlank { null } ?: "video/mp4"
        val thumbFileId =
          getFieldValue(anim, "thumbnail")?.let { getFieldValue(it, "file") }?.let { getIntField(it, "id") } ?: 0
        TdSyncedCloudMessage(
          chatId = chatId,
          messageId = messageId,
          telegramFileId = fileId,
          thumbnailFileId = thumbFileId,
          fileName = fileName,
          mimeType = mime,
          sizeBytes = size,
          dateMillis = dateMillis,
          caption = caption,
        )
      }
      else -> null
    }
  }

  suspend fun uploadDocument(request: TdUploadRequest): TdOperationResult<TdUploadResult> {
    if (!isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "TDLib client is not active",
        requiresNativeLibrary = true,
      )
    }
    val localFile = File(request.localPath)
    if (!localFile.exists() || !localFile.isFile || !localFile.canRead() || localFile.length() <= 0L) {
      return TdOperationResult.Failure(code = 404, message = "Selected file is empty or unreadable")
    }

    val targetChatId =
      if (request.targetChatId != 0L) {
        val getChatFn =
          instantiateTdObject("org.drinkless.tdlib.TdApi\$GetChat") { obj ->
            setFieldIfPresent(obj, "chatId", request.targetChatId)
          } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build GetChat")
        val initialChatRes = sendAwait(getChatFn, timeoutMs = 10_000L)
        if (initialChatRes.isFailure) {
          val mainChatList = instantiateTdObject("org.drinkless.tdlib.TdApi\$ChatListMain") {}
          val loadChatsFn =
            instantiateTdObject("org.drinkless.tdlib.TdApi\$LoadChats") { obj ->
              setFieldIfPresent(obj, "chatList", mainChatList)
              setFieldIfPresent(obj, "limit", 100)
            }
          if (loadChatsFn != null) {
            sendAwait(loadChatsFn, timeoutMs = 10_000L)
          }
          val retryChatRes = sendAwait(getChatFn, timeoutMs = 10_000L)
          if (retryChatRes.isFailure) {
            return TdOperationResult.Failure(
              code = 404,
              message = "Private channel not found in this Telegram account. Switch to Saved Messages or select a valid channel.",
            )
          }
        }
        request.targetChatId
      } else {
        val userId = resolveSelfUserId()
          ?: return TdOperationResult.Failure(code = 401, message = "Unable to resolve Telegram Saved Messages chat")
        val createChatFn =
          instantiateTdObject("org.drinkless.tdlib.TdApi\$CreatePrivateChat") { obj ->
            setFieldIfPresent(obj, "userId", userId)
            setFieldIfPresent(obj, "force", false)
          } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build CreatePrivateChat")
        val chatResult = sendAwait(createChatFn)
        val chatObj = chatResult.getOrElse { err ->
          return TdOperationResult.Failure(code = 500, message = err.message ?: "Failed to open Saved Messages chat")
        }
        getLongField(chatObj, "id")
          ?: return TdOperationResult.Failure(code = 500, message = "Saved Messages chat ID missing")
      }

    val absPath = localFile.absolutePath
    val inputFile =
      buildInputFileLocal(absPath).getOrElse { err ->
        return TdOperationResult.Failure(code = 500, message = err.message ?: "Failed to build InputFileLocal")
      }
    val verifiedPath = getStringField(inputFile, "path").orEmpty()
    if (verifiedPath.isBlank()) {
      return TdOperationResult.Failure(code = 500, message = "Upload path was empty inside InputFileLocal")
    }

    val formattedCaption = createFormattedText(request.captionIndexJson.take(1024))

    val inputThumbnail =
      request.thumbnailPath
        ?.takeIf { path ->
          val f = File(path)
          f.exists() && f.isFile && f.canRead() && f.length() > 0L
        }
        ?.let { thumbPath ->
          buildInputThumbnail(
            thumbPath = File(thumbPath).absolutePath,
            width = request.thumbnailWidth.coerceAtLeast(0),
            height = request.thumbnailHeight.coerceAtLeast(0),
          )
        }

    val initialAttempt =
      dispatchInputMessageDocument(
        targetChatId = targetChatId,
        inputFile = inputFile,
        inputThumbnail = inputThumbnail,
        formattedCaption = formattedCaption,
      )

    val messageObj =
      if (initialAttempt.isFailure && inputThumbnail != null) {
        val rebuildFile = buildInputFileLocal(absPath).getOrNull() ?: inputFile
        val retryWithoutThumb =
          dispatchInputMessageDocument(
            targetChatId = targetChatId,
            inputFile = rebuildFile,
            inputThumbnail = null,
            formattedCaption = formattedCaption,
          )
        retryWithoutThumb.getOrElse { retryErr ->
          val primaryErr = initialAttempt.exceptionOrNull()
          val code = (retryErr as? TdExceptionWithCode)?.code ?: (primaryErr as? TdExceptionWithCode)?.code ?: 500
          return TdOperationResult.Failure(
            code = code,
            message = retryErr.message ?: primaryErr?.message ?: "Telegram upload dispatch failed",
          )
        }
      } else {
        initialAttempt.getOrElse { err ->
          val code = (err as? TdExceptionWithCode)?.code ?: 500
          return TdOperationResult.Failure(
            code = code,
            message = err.message ?: "Telegram upload dispatch failed",
          )
        }
      }

    val messageId = getLongField(messageObj, "id") ?: 0L
    val tdFileObj = extractFileFromMessage(messageObj)
    val telegramFileId = tdFileObj?.let { getIntField(it, "id") } ?: 0
    val remoteObj = tdFileObj?.let { getFieldValue(it, "remote") }
    val alreadyCompleted = remoteObj?.let { getBooleanField(it, "isUploadingCompleted") } ?: false
    return TdOperationResult.Success(
      TdUploadResult(
        messageKey = "tg_msg_${targetChatId}_${messageId}",
        chatId = targetChatId,
        messageId = messageId,
        telegramFileId = telegramFileId,
        isUploadAlreadyCompleted = alreadyCompleted,
      ),
    )
  }

  private fun buildInputFileLocal(absolutePath: String): Result<Any> =
    runCatching {
      val obj =
        constructTdObject("org.drinkless.tdlib.TdApi\$InputFileLocal", absolutePath)
          ?: instantiateTdObjectStrict("org.drinkless.tdlib.TdApi\$InputFileLocal") { instance ->
            setFieldStrict(instance, "path", absolutePath)
          }
      val storedPath = getStringField(obj, "path").orEmpty()
      if (storedPath.isBlank()) {
        setFieldStrict(obj, "path", absolutePath)
      }
      obj
    }

  private fun buildInputThumbnail(
    thumbPath: String,
    width: Int,
    height: Int,
  ): Any? =
    runCatching {
      val thumbInputFile = buildInputFileLocal(thumbPath).getOrNull() ?: return@runCatching null
      val thumbObj =
        constructTdObject("org.drinkless.tdlib.TdApi\$InputThumbnail", thumbInputFile, width, height)
          ?: instantiateTdObjectStrict("org.drinkless.tdlib.TdApi\$InputThumbnail") { instance ->
            setFieldStrict(instance, "thumbnail", thumbInputFile)
            setFieldIfPresent(instance, "width", width)
            setFieldIfPresent(instance, "height", height)
          }
      if (getFieldValue(thumbObj, "thumbnail") == null) null else thumbObj
    }.getOrNull()

  private suspend fun dispatchInputMessageDocument(
    targetChatId: Long,
    inputFile: Any,
    inputThumbnail: Any?,
    formattedCaption: Any?,
  ): Result<Any> {
    val documentContent =
      runCatching {
        val built =
          constructTdObject(
            "org.drinkless.tdlib.TdApi\$InputMessageDocument",
            inputFile,
            inputThumbnail,
            true,
            formattedCaption,
          ) ?: instantiateTdObjectStrict("org.drinkless.tdlib.TdApi\$InputMessageDocument") { obj ->
            setFieldStrict(obj, "document", inputFile)
            setFieldIfPresent(obj, "thumbnail", inputThumbnail)
            setFieldIfPresent(obj, "disableContentTypeDetection", true)
            setFieldIfPresent(obj, "caption", formattedCaption)
          }
        if (getFieldValue(built, "document") == null) {
          setFieldStrict(built, "document", inputFile)
        }
        val docField = getFieldValue(built, "document")
          ?: error("InputMessageDocument.document is null after construction")
        val docPath = getStringField(docField, "path").orEmpty()
        if (docPath.isBlank()) {
          error("InputMessageDocument.document.path is empty after construction")
        }
        built
      }.getOrElse { err ->
        return Result.failure(err)
      }

    val sendMessageFn =
      runCatching {
        val built =
          constructTdObject(
            "org.drinkless.tdlib.TdApi\$SendMessage",
            targetChatId,
            0L,
            null,
            null,
            null,
            documentContent,
          ) ?: constructTdObject(
            "org.drinkless.tdlib.TdApi\$SendMessage",
            targetChatId,
            null,
            null,
            null,
            null,
            documentContent,
          ) ?: instantiateTdObjectStrict("org.drinkless.tdlib.TdApi\$SendMessage") { obj ->
            setFieldStrict(obj, "chatId", targetChatId)
            setFieldIfPresent(obj, "messageThreadId", 0L)
            setFieldIfPresent(obj, "topicId", null)
            setFieldIfPresent(obj, "replyTo", null)
            setFieldIfPresent(obj, "options", null)
            setFieldIfPresent(obj, "replyMarkup", null)
            setFieldStrict(obj, "inputMessageContent", documentContent)
          }
        if (getFieldValue(built, "inputMessageContent") == null) {
          setFieldStrict(built, "inputMessageContent", documentContent)
        }
        built
      }.getOrElse { err ->
        return Result.failure(err)
      }

    return sendAwait(sendMessageFn, timeoutMs = 120_000L)
  }

  suspend fun downloadFile(request: TdDownloadRequest): TdOperationResult<String> {
    if (!isClientActive) {
      return TdOperationResult.Failure(
        code = 503,
        message = "TDLib client is not active",
        requiresNativeLibrary = true,
      )
    }

    if (request.chatId == 0L || request.messageId == 0L) {
      return TdOperationResult.Failure(
        code = 409,
        message = "File is still finishing upload to Telegram. Please wait a moment and try again.",
      )
    }

    val getMsgFn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$GetMessage") { obj ->
        setFieldIfPresent(obj, "chatId", request.chatId)
        setFieldIfPresent(obj, "messageId", request.messageId)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build GetMessage")
    val msgObj =
      sendAwait(getMsgFn, timeoutMs = 20_000L).getOrElse { err ->
        return TdOperationResult.Failure(
          code = 404,
          message = err.message ?: "Unable to locate this file in your Telegram account.",
        )
      }
    val resolvedFileId =
      extractFileFromMessage(msgObj)?.let { getIntField(it, "id") }?.takeIf { it != 0 }
        ?: return TdOperationResult.Failure(
          code = 404,
          message = "Telegram message does not contain a downloadable file.",
        )

    val fn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$DownloadFile") { obj ->
        setFieldIfPresent(obj, "fileId", resolvedFileId)
        setFieldIfPresent(obj, "priority", 32)
        setFieldIfPresent(obj, "offset", 0L)
        setFieldIfPresent(obj, "limit", 0L)
        setFieldIfPresent(obj, "synchronous", true)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build DownloadFile")

    val fileObj =
      sendAwait(fn, timeoutMs = 180_000L).getOrElse { err ->
        return TdOperationResult.Failure(code = 500, message = err.message ?: "Telegram download failed")
      }
    val localObj = getFieldValue(fileObj, "local")
    val localPath = localObj?.let { getStringField(it, "path") }.orEmpty()
    if (localPath.isBlank()) {
      return TdOperationResult.Failure(code = 500, message = "TDLib returned empty local download path")
    }
    val downloadedFile = File(localPath)
    val destFile = File(request.destinationPath)
    if (downloadedFile.exists() && downloadedFile.absolutePath != destFile.absolutePath) {
      destFile.parentFile?.mkdirs()
      downloadedFile.copyTo(destFile, overwrite = true)
    }
    return TdOperationResult.Success(destFile.absolutePath)
  }

  suspend fun downloadTdFileById(
    telegramFileId: Int,
    destinationPath: String,
  ): TdOperationResult<String> {
    if (!isClientActive || telegramFileId == 0) {
      return TdOperationResult.Failure(code = 400, message = "Unavailable TDLib file ID")
    }
    val fn =
      instantiateTdObject("org.drinkless.tdlib.TdApi\$DownloadFile") { obj ->
        setFieldIfPresent(obj, "fileId", telegramFileId)
        setFieldIfPresent(obj, "priority", 16)
        setFieldIfPresent(obj, "offset", 0L)
        setFieldIfPresent(obj, "limit", 0L)
        setFieldIfPresent(obj, "synchronous", true)
      } ?: return TdOperationResult.Failure(code = 500, message = "Failed to build DownloadFile")
    val fileObj =
      sendAwait(fn, timeoutMs = 25_000L).getOrElse { err ->
        return TdOperationResult.Failure(code = 500, message = err.message ?: "Thumbnail download failed")
      }
    val localObj = getFieldValue(fileObj, "local")
    val localPath = localObj?.let { getStringField(it, "path") }.orEmpty()
    if (localPath.isBlank()) {
      return TdOperationResult.Failure(code = 404, message = "Empty local path")
    }
    val downloadedFile = File(localPath)
    val destFile = File(destinationPath)
    if (downloadedFile.exists() && downloadedFile.length() > 0L) {
      destFile.parentFile?.mkdirs()
      downloadedFile.copyTo(destFile, overwrite = true)
      return TdOperationResult.Success(destFile.absolutePath)
    }
    return TdOperationResult.Failure(code = 404, message = "Thumbnail file missing")
  }

  private suspend fun resolveSelfUserId(): Long? {
    if (cachedSelfUserId != 0L) return cachedSelfUserId
    val getMeFn = instantiateTdObject("org.drinkless.tdlib.TdApi\$GetMe") {} ?: return null
    val userObj = sendAwait(getMeFn).getOrNull() ?: return null
    val id = getLongField(userObj, "id") ?: 0L
    if (id != 0L) cachedSelfUserId = id
    return id.takeIf { it != 0L }
  }

  private class TdExceptionWithCode(
    val code: Int,
    message: String,
  ) : IllegalStateException(message)

  private suspend fun sendAwait(
    tdFunction: Any,
    timeoutMs: Long = 30_000L,
  ): Result<Any> {
    val client = clientInstance ?: return Result.failure(IllegalStateException("TDLib client inactive"))
    val send = sendMethod ?: return Result.failure(IllegalStateException("TDLib send method unavailable"))
    val deferred = CompletableDeferred<Result<Any>>()
    val resultHandlerInterface = Class.forName("org.drinkless.tdlib.Client\$ResultHandler")
    val handler =
      createSafeProxy(client.javaClass.classLoader, resultHandlerInterface) { _, args ->
        val res = args?.firstOrNull()
        when {
          res == null -> deferred.complete(Result.failure(IllegalStateException("Empty TDLib response")))
          res.javaClass.simpleName == "Error" -> {
            val code = getIntField(res, "code") ?: 500
            val msg = getStringField(res, "message") ?: "TDLib request error"
            if (code == 401 || code == 406 || code == 420) {
              recordTdError(code, msg)
            }
            deferred.complete(Result.failure(TdExceptionWithCode(code, msg)))
          }
          else -> deferred.complete(Result.success(res))
        }
      }
    try {
      send.invoke(client, tdFunction, handler, null)
    } catch (t: Throwable) {
      return Result.failure(t)
    }
    return withTimeoutOrNull(timeoutMs) { deferred.await() }
      ?: Result.failure(IllegalStateException("TDLib request timed out"))
  }

  private fun sendGetAuthStateFallback(
    tdFunction: Any,
    onAuthStateChanged: (TdAuthorizationState) -> Unit,
    onError: (String) -> Unit,
  ) {
    val client = clientInstance ?: return
    val send = sendMethod ?: return
    val resultHandlerInterface = Class.forName("org.drinkless.tdlib.Client\$ResultHandler")
    val handler =
      createSafeProxy(client.javaClass.classLoader, resultHandlerInterface) { _, args ->
        val res = args?.firstOrNull()
        if (res != null) {
          if (res.javaClass.simpleName == "Error") {
            val code = getIntField(res, "code") ?: 0
            val msg = getStringField(res, "message")
            recordTdError(code, msg)
          } else {
            handleAuthorizationStateObject(res, onAuthStateChanged, onError)
          }
        }
      }
    runCatching {
      send.invoke(client, tdFunction, handler, null)
    }
  }

  private fun sendRaw(tdFunction: Any, onFailure: (String) -> Unit) {
    val client = clientInstance ?: return
    val send = sendMethod ?: return
    val resultHandlerInterface = Class.forName("org.drinkless.tdlib.Client\$ResultHandler")
    val handler =
      createSafeProxy(client.javaClass.classLoader, resultHandlerInterface) { _, args ->
        val res = args?.firstOrNull()
        if (res != null && res.javaClass.simpleName == "Error") {
          val code = getIntField(res, "code") ?: 0
          val msg = getStringField(res, "message")
          recordTdError(code, msg)
          onFailure(msg ?: "TDLib request error")
        }
      }
    runCatching {
      send.invoke(client, tdFunction, handler, null)
    }.onFailure { err ->
      onFailure(err.message ?: "TDLib send error")
    }
  }

  private fun handleTdUpdate(
    updateObj: Any?,
    onAuthStateChanged: (TdAuthorizationState) -> Unit,
    onConnectionStateChanged: (TdConnectionState) -> Unit,
    onUploadProgress: (TdUploadProgressEvent) -> Unit,
    onMessageSendResult: (TdMessageSendEvent) -> Unit,
    onError: (String) -> Unit,
  ) {
    if (updateObj == null) return
    try {
      when (updateObj.javaClass.simpleName) {
        "UpdateAuthorizationState" -> {
          val state = getFieldValue(updateObj, "authorizationState")
          handleAuthorizationStateObject(state, onAuthStateChanged, onError)
        }
        "UpdateConnectionState" -> {
          val conn = getFieldValue(updateObj, "state")
          when (conn?.javaClass?.simpleName) {
            "ConnectionStateWaitingForNetwork" -> onConnectionStateChanged(TdConnectionState.WAITING_FOR_NETWORK)
            "ConnectionStateConnectingToProxy" -> onConnectionStateChanged(TdConnectionState.CONNECTING_TO_PROXY)
            "ConnectionStateConnecting" -> onConnectionStateChanged(TdConnectionState.CONNECTING)
            "ConnectionStateUpdating" -> onConnectionStateChanged(TdConnectionState.UPDATING)
            "ConnectionStateReady" -> onConnectionStateChanged(TdConnectionState.READY)
          }
        }
        "UpdateFile" -> {
          val fileObj = getFieldValue(updateObj, "file") ?: return
          val fileId = getIntField(fileObj, "id") ?: return
          val size = getLongField(fileObj, "size") ?: getLongField(fileObj, "expectedSize") ?: 0L
          val remoteObj = getFieldValue(fileObj, "remote") ?: return
          val isUploadingActive = getBooleanField(remoteObj, "isUploadingActive") ?: false
          val isUploadingCompleted = getBooleanField(remoteObj, "isUploadingCompleted") ?: false
          val uploadedSize = getLongField(remoteObj, "uploadedSize") ?: 0L
          if (isUploadingActive || isUploadingCompleted || uploadedSize > 0L) {
            onUploadProgress(
              TdUploadProgressEvent(
                telegramFileId = fileId,
                uploadedBytes = if (isUploadingCompleted && size > 0L) size else uploadedSize,
                totalBytes = size,
                isUploadingCompleted = isUploadingCompleted,
              ),
            )
          }
        }
        "UpdateMessageSendSucceeded" -> {
          val msgObj = getFieldValue(updateObj, "message") ?: return
          val oldId = getLongField(updateObj, "oldMessageId") ?: 0L
          val newId = getLongField(msgObj, "id") ?: 0L
          val chatId = getLongField(msgObj, "chatId") ?: 0L
          val tdFileId = extractFileFromMessage(msgObj)?.let { getIntField(it, "id") } ?: 0
          onMessageSendResult(
            TdMessageSendEvent(
              chatId = chatId,
              oldMessageId = oldId,
              newMessageId = newId,
              telegramFileId = tdFileId,
              succeeded = true,
            ),
          )
        }
        "UpdateMessageSendFailed" -> {
          val msgObj = getFieldValue(updateObj, "message")
          val oldId = getLongField(updateObj, "oldMessageId") ?: 0L
          val chatId = msgObj?.let { getLongField(it, "chatId") } ?: 0L
          val tdFileId = msgObj?.let { extractFileFromMessage(it) }?.let { getIntField(it, "id") } ?: 0
          val errObj = getFieldValue(updateObj, "error")
          val errMsg = errObj?.let { getStringField(it, "message") } ?: "Telegram upload failed"
          onMessageSendResult(
            TdMessageSendEvent(
              chatId = chatId,
              oldMessageId = oldId,
              newMessageId = oldId,
              telegramFileId = tdFileId,
              succeeded = false,
              errorMessage = errMsg,
            ),
          )
        }
      }
    } catch (_: Throwable) {
      // Never let a TDLib background update crash the native callback thread
    }
  }

  private fun fetchSelfUserProfile(onAuthStateChanged: (TdAuthorizationState) -> Unit) {
    val client = clientInstance ?: return
    val send = sendMethod ?: return
    val getMeFn = instantiateTdObject("org.drinkless.tdlib.TdApi\$GetMe") {} ?: return
    runCatching {
      val resultHandlerInterface = Class.forName("org.drinkless.tdlib.Client\$ResultHandler")
      val handler =
        createSafeProxy(client.javaClass.classLoader, resultHandlerInterface) { _, args ->
          val user = args?.firstOrNull()
          if (user != null && user.javaClass.simpleName == "User") {
            val id = getLongField(user, "id") ?: 0L
            cachedSelfUserId = id
            val first = getStringField(user, "firstName").orEmpty()
            val last = getStringField(user, "lastName").orEmpty()
            val fullName = listOf(first, last).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Telegram User" }
            val phone = getStringField(user, "phoneNumber")?.let { if (it.isNotBlank()) "+${it.trimStart('+')}" else "Connected" } ?: "Connected"
            val usernamesObj = getFieldValue(user, "usernames")
            val editableUsername = usernamesObj?.let { getStringField(it, "editableUsername") }
            onAuthStateChanged(
              TdAuthorizationState.Ready(
                userId = id,
                displayName = fullName,
                username = editableUsername,
                phoneMasked = phone,
              ),
            )
          }
        }
      send.invoke(client, getMeFn, handler, null)
    }
  }

  private fun handleAuthorizationStateObject(
    state: Any?,
    onAuthStateChanged: (TdAuthorizationState) -> Unit,
    onError: (String) -> Unit,
  ) {
    when (state?.javaClass?.simpleName) {
      "AuthorizationStateWaitTdlibParameters" -> {
        pendingParamsConfig?.let { cfg ->
          sendSetTdlibParameters(cfg, onError)
        }
      }
      "AuthorizationStateWaitPhoneNumber" -> {
        val masked =
          pendingParamsConfig?.apiId?.let { id ->
            id.toString().let { if (it.length > 3) "${it.take(2)}***${it.takeLast(1)}" else "***" }
          } ?: "Configured"
        onAuthStateChanged(TdAuthorizationState.WaitingPhoneNumber(pendingCredSource, masked))
      }
      "AuthorizationStateWaitEmailAddress" -> {
        onAuthStateChanged(TdAuthorizationState.WaitingEmailAddress)
      }
      "AuthorizationStateWaitEmailCode" -> {
        val codeInfo = getFieldValue(state, "codeInfo")
        val pattern = codeInfo?.let { getStringField(it, "emailAddressPattern") }.orEmpty()
        val length = codeInfo?.let { getIntField(it, "length") } ?: 6
        onAuthStateChanged(TdAuthorizationState.WaitingEmailCode(emailPattern = pattern, codeLength = length))
      }
      "AuthorizationStateWaitCode" -> {
        val codeInfo = getFieldValue(state, "codeInfo")
        val phone = codeInfo?.let { getStringField(it, "phoneNumber") }?.ifBlank { null } ?: "Telegram OTP"
        val codeType = codeInfo?.let { getFieldValue(it, "type") }
        val len = codeType?.let { getIntField(it, "length") } ?: 5
        onAuthStateChanged(TdAuthorizationState.WaitingCode(phoneNumberMasked = phone, codeLength = len))
      }
      "AuthorizationStateWaitPassword" -> {
        val hint = getStringField(state, "passwordHint").orEmpty()
        onAuthStateChanged(TdAuthorizationState.WaitingPassword(passwordHint = hint))
      }
      "AuthorizationStateWaitRegistration" -> {
        onAuthStateChanged(TdAuthorizationState.WaitingRegistration)
      }
      "AuthorizationStateWaitOtherDeviceConfirmation" -> {
        onError("Please sign in using your phone number or approve the session.")
      }
      "AuthorizationStateReady" -> {
        lastTdErrorCode = 0
        lastTdErrorMessage = null
        lastTdErrorAtMs = 0L
        onAuthStateChanged(
          TdAuthorizationState.Ready(
            userId = cachedSelfUserId,
            displayName = "Telegram Cloud",
            username = null,
            phoneMasked = "Connected",
          ),
        )
        fetchSelfUserProfile(onAuthStateChanged)
      }
      "AuthorizationStateLoggingOut",
      "AuthorizationStateClosing" -> onAuthStateChanged(TdAuthorizationState.LoggingOut)
      "AuthorizationStateClosed" -> {
        clientInstance = null
        sendMethod = null
        cachedSelfUserId = 0L
        logoutClosedDeferred?.complete(Unit)
        onAuthStateChanged(TdAuthorizationState.Closed)
      }
    }
  }

  private fun extractFileFromMessage(messageObj: Any): Any? {
    val content = getFieldValue(messageObj, "content") ?: return null
    return when (content.javaClass.simpleName) {
      "MessageDocument" -> getFieldValue(content, "document")?.let { getFieldValue(it, "document") }
      "MessageVideo" -> getFieldValue(content, "video")?.let { getFieldValue(it, "video") }
      "MessageAudio" -> getFieldValue(content, "audio")?.let { getFieldValue(it, "audio") }
      "MessageAnimation" -> getFieldValue(content, "animation")?.let { getFieldValue(it, "animation") }
      "MessagePhoto" -> {
        val photo = getFieldValue(content, "photo")
        val sizes = photo?.let { getFieldValue(it, "sizes") as? Array<*> }
        sizes?.lastOrNull()?.let { getFieldValue(it, "photo") }
      }
      else -> null
    }
  }

  private fun createSafeProxy(
    classLoader: ClassLoader?,
    iface: Class<*>,
    onInvoke: (methodName: String, args: Array<out Any?>?) -> Unit,
  ): Any {
    return Proxy.newProxyInstance(classLoader, arrayOf(iface)) { proxyObj, method, args ->
      when (method.name) {
        "hashCode" -> System.identityHashCode(proxyObj)
        "equals" -> proxyObj === args?.firstOrNull()
        "toString" -> "TdLibProxy(${iface.simpleName}@${System.identityHashCode(proxyObj)})"
        else -> {
          runCatching { onInvoke(method.name, args) }
          null
        }
      }
    }
  }

  private fun createFormattedText(text: String): Any? =
    runCatching {
      val formattedClass = Class.forName("org.drinkless.tdlib.TdApi\$FormattedText")
      val entityClass = Class.forName("org.drinkless.tdlib.TdApi\$TextEntity")
      val emptyEntities = java.lang.reflect.Array.newInstance(entityClass, 0)
      runCatching {
        val ctor = formattedClass.getConstructor(String::class.java, emptyEntities.javaClass)
        ctor.newInstance(text, emptyEntities)
      }.getOrElse {
        val instance = formattedClass.getConstructor().newInstance()
        setFieldIfPresent(instance, "text", text)
        setFieldIfPresent(instance, "entities", emptyEntities)
        instance
      }
    }.getOrNull()

  private fun constructTdObject(
    className: String,
    vararg args: Any?,
  ): Any? =
    runCatching {
      val clazz = Class.forName(className)
      val matchingCtor =
        clazz.constructors.firstOrNull { ctor ->
          val params = ctor.parameterTypes
          if (params.size != args.size) return@firstOrNull false
          params.indices.all { i -> isCompatibleArg(params[i], args[i]) }
        } ?: return@runCatching null
      matchingCtor.newInstance(*args)
    }.getOrNull()

  private fun isCompatibleArg(
    paramType: Class<*>,
    arg: Any?,
  ): Boolean {
    if (arg == null) return !paramType.isPrimitive
    val boxed =
      when (paramType) {
        java.lang.Boolean.TYPE -> java.lang.Boolean::class.java
        java.lang.Integer.TYPE -> java.lang.Integer::class.java
        java.lang.Long.TYPE -> java.lang.Long::class.java
        java.lang.Double.TYPE -> java.lang.Double::class.java
        java.lang.Float.TYPE -> java.lang.Float::class.java
        else -> paramType
      }
    return boxed.isAssignableFrom(arg.javaClass)
  }

  private inline fun instantiateTdObject(
    className: String,
    configure: (Any) -> Unit,
  ): Any? =
    runCatching {
      val clazz = Class.forName(className)
      val instance = clazz.getConstructor().newInstance()
      configure(instance)
      instance
    }.getOrNull()

  private inline fun instantiateTdObjectStrict(
    className: String,
    configure: (Any) -> Unit,
  ): Any {
    val clazz = Class.forName(className)
    val instance = clazz.getConstructor().newInstance()
    configure(instance)
    return instance
  }

  private fun setFieldStrict(target: Any, fieldName: String, value: Any?) {
    val field =
      runCatching { target.javaClass.getField(fieldName) }.getOrNull()
        ?: runCatching {
          target.javaClass.getDeclaredField(fieldName).apply { isAccessible = true }
        }.getOrNull()
        ?: error(
          "Missing field '$fieldName' on ${target.javaClass.simpleName} " +
            "(available=${target.javaClass.fields.joinToString { it.name }})",
        )
    field.set(target, value)
  }

  private fun setFieldIfPresent(target: Any, fieldName: String, value: Any?) {
    runCatching {
      val field =
        runCatching { target.javaClass.getField(fieldName) }.getOrNull()
          ?: target.javaClass.getDeclaredField(fieldName).apply { isAccessible = true }
      field.set(target, value)
    }
  }

  private fun getFieldValue(target: Any, fieldName: String): Any? =
    runCatching { target.javaClass.getField(fieldName).get(target) }.getOrNull()

  private fun getIntField(target: Any, fieldName: String): Int? =
    runCatching { target.javaClass.getField(fieldName).getInt(target) }.getOrNull()

  private fun getLongField(target: Any, fieldName: String): Long? =
    runCatching { target.javaClass.getField(fieldName).getLong(target) }.getOrNull()

  private fun getBooleanField(target: Any, fieldName: String): Boolean? =
    runCatching { target.javaClass.getField(fieldName).getBoolean(target) }.getOrNull()

  private fun getLongArrayField(target: Any, fieldName: String): LongArray? =
    runCatching { target.javaClass.getField(fieldName).get(target) as? LongArray }.getOrNull()

  private fun getStringField(target: Any, fieldName: String): String? =
    runCatching { target.javaClass.getField(fieldName).get(target) as? String }.getOrNull()
}
