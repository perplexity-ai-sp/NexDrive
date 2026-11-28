package com.nexdrive.telegram.tdlib

import java.lang.reflect.Proxy

/**
 * Dynamic runtime bridge to official `org.drinkless.tdlib.Client` and `org.drinkless.tdlib.TdApi`.
 *
 * When `libtdjni.so` and official `org.drinkless.tdlib` generated Java classes are packaged
 * into the app, this dispatcher instantiates the real TDLib Client and routes requests/updates
 * without needing compile-time hard-linking when building without NDK binaries.
 */
internal class TdLibJniDispatcher {

  private var clientInstance: Any? = null
  private var sendMethod: java.lang.reflect.Method? = null

  val isClientActive: Boolean
    get() = clientInstance != null

  fun startClient(
    onAuthStateChanged: (TdAuthorizationState) -> Unit,
    onConnectionStateChanged: (TdConnectionState) -> Unit,
    onError: (String) -> Unit,
  ): Boolean {
    if (clientInstance != null) return true
    return runCatching {
      val clientClass = Class.forName("org.drinkless.tdlib.Client")
      val resultHandlerInterface = Class.forName("org.drinkless.tdlib.Client\$ResultHandler")
      val exceptionHandlerInterface = Class.forName("org.drinkless.tdlib.Client\$ExceptionHandler")
      val tdObjectClass = Class.forName("org.drinkless.tdlib.TdApi\$Object")

      val updateHandler =
        Proxy.newProxyInstance(
          clientClass.classLoader,
          arrayOf(resultHandlerInterface),
        ) { _, method, args ->
          if (method.name == "onResult" && args != null && args.isNotEmpty()) {
            handleTdUpdate(args[0], onAuthStateChanged, onConnectionStateChanged)
          }
          null
        }

      val exceptionHandler =
        Proxy.newProxyInstance(
          clientClass.classLoader,
          arrayOf(exceptionHandlerInterface),
        ) { _, _, args ->
          val err = args?.firstOrNull() as? Throwable
          onError(err?.message ?: "TDLib runtime exception")
          null
        }

      val createMethod =
        clientClass.getMethod(
          "create",
          resultHandlerInterface,
          exceptionHandlerInterface,
          exceptionHandlerInterface,
        )
      val instance = createMethod.invoke(null, updateHandler, exceptionHandler, exceptionHandler)
      val functionClass = Class.forName("org.drinkless.tdlib.TdApi\$Function")
      sendMethod = clientClass.getMethod("send", functionClass, resultHandlerInterface, exceptionHandlerInterface)
      clientInstance = instance
      // Configure TDLib internal log verbosity = 1 (errors only) so no sensitive info is logged
      val setLogVerbosity = Class.forName("org.drinkless.tdlib.TdApi\$SetLogVerbosityLevel")
        .getConstructor(Int::class.javaPrimitiveType)
        .newInstance(1)
      sendRaw(setLogVerbosity) {}
      tdObjectClass.name.isNotEmpty()
    }.getOrDefault(false)
  }

  fun sendSetTdlibParameters(config: TdLibParametersConfig, onFailure: (String) -> Unit) {
    runCatching {
      val paramsClass = Class.forName("org.drinkless.tdlib.TdApi\$SetTdlibParameters")
      val ctor =
        paramsClass.getConstructor(
          Boolean::class.javaPrimitiveType,
          String::class.java,
          String::class.java,
          ByteArray::class.java,
          Boolean::class.javaPrimitiveType,
          Boolean::class.javaPrimitiveType,
          Boolean::class.javaPrimitiveType,
          Boolean::class.javaPrimitiveType,
          Int::class.javaPrimitiveType,
          String::class.java,
          String::class.java,
          String::class.java,
          String::class.java,
          String::class.java,
        )
      val fn =
        ctor.newInstance(
          false,
          config.databaseDirectory,
          config.filesDirectory,
          ByteArray(0),
          config.useFileDatabase,
          config.useChatInfoDatabase,
          config.useMessageDatabase,
          config.useSecretChats,
          config.apiId,
          config.apiHash,
          config.systemLanguageCode,
          config.deviceModel,
          config.systemVersion,
          config.applicationVersion,
        )
      sendRaw(fn, onFailure)
    }.onFailure { onFailure(it.message ?: "Failed to dispatch SetTdlibParameters") }
  }

  fun sendPhoneNumber(phone: String, onFailure: (String) -> Unit) {
    runCatching {
      val fnClass = Class.forName("org.drinkless.tdlib.TdApi\$SetAuthenticationPhoneNumber")
      val settingsClass = Class.forName("org.drinkless.tdlib.TdApi\$PhoneNumberAuthenticationSettings")
      val fn = fnClass.getConstructor(String::class.java, settingsClass).newInstance(phone, null)
      sendRaw(fn, onFailure)
    }.onFailure { onFailure(it.message ?: "Failed to dispatch SetAuthenticationPhoneNumber") }
  }

  fun sendAuthCode(code: String, onFailure: (String) -> Unit) {
    runCatching {
      val fnClass = Class.forName("org.drinkless.tdlib.TdApi\$CheckAuthenticationCode")
      val fn = fnClass.getConstructor(String::class.java).newInstance(code)
      sendRaw(fn, onFailure)
    }.onFailure { onFailure(it.message ?: "Failed to dispatch CheckAuthenticationCode") }
  }

  fun sendPassword(password: String, onFailure: (String) -> Unit) {
    runCatching {
      val fnClass = Class.forName("org.drinkless.tdlib.TdApi\$CheckAuthenticationPassword")
      val fn = fnClass.getConstructor(String::class.java).newInstance(password)
      sendRaw(fn, onFailure)
    }.onFailure { onFailure(it.message ?: "Failed to dispatch CheckAuthenticationPassword") }
  }

  fun sendLogout(onFailure: (String) -> Unit) {
    runCatching {
      val fnClass = Class.forName("org.drinkless.tdlib.TdApi\$LogOut")
      val fn = fnClass.getConstructor().newInstance()
      sendRaw(fn, onFailure)
    }.onFailure { onFailure(it.message ?: "Failed to dispatch LogOut") }
  }

  private fun sendRaw(tdFunction: Any, onFailure: (String) -> Unit) {
    val client = clientInstance ?: return
    val send = sendMethod ?: return
    val clientClass = client.javaClass
    val resultHandlerInterface = Class.forName("org.drinkless.tdlib.Client\$ResultHandler")
    val handler =
      Proxy.newProxyInstance(clientClass.classLoader, arrayOf(resultHandlerInterface)) { _, _, args ->
        val res = args?.firstOrNull()
        if (res != null && res.javaClass.simpleName == "Error") {
          val msg = runCatching { res.javaClass.getField("message").get(res) as? String }.getOrNull()
          onFailure(msg ?: "TDLib request error")
        }
        null
      }
    send.invoke(client, tdFunction, handler, null)
  }

  private fun handleTdUpdate(
    updateObj: Any?,
    onAuthStateChanged: (TdAuthorizationState) -> Unit,
    onConnectionStateChanged: (TdConnectionState) -> Unit,
  ) {
    if (updateObj == null) return
    when (updateObj.javaClass.simpleName) {
      "UpdateAuthorizationState" -> {
        val state = runCatching { updateObj.javaClass.getField("authorizationState").get(updateObj) }.getOrNull()
        when (state?.javaClass?.simpleName) {
          "AuthorizationStateWaitPhoneNumber" ->
            onAuthStateChanged(TdAuthorizationState.WaitingPhoneNumber(TdCredentialSource.USER_INPUT, "Configured"))
          "AuthorizationStateWaitCode" ->
            onAuthStateChanged(TdAuthorizationState.WaitingCode(phoneNumberMasked = "Telegram OTP"))
          "AuthorizationStateWaitPassword" -> {
            val hint = runCatching { state.javaClass.getField("passwordHint").get(state) as? String }.getOrNull().orEmpty()
            onAuthStateChanged(TdAuthorizationState.WaitingPassword(passwordHint = hint))
          }
          "AuthorizationStateReady" ->
            onAuthStateChanged(
              TdAuthorizationState.Ready(
                userId = 0L,
                displayName = "Telegram User",
                username = null,
                phoneMasked = "Connected",
              ),
            )
          "AuthorizationStateLoggingOut" -> onAuthStateChanged(TdAuthorizationState.LoggingOut)
          "AuthorizationStateClosed" -> onAuthStateChanged(TdAuthorizationState.Closed)
        }
      }
      "UpdateConnectionState" -> {
        val conn = runCatching { updateObj.javaClass.getField("state").get(updateObj) }.getOrNull()
        when (conn?.javaClass?.simpleName) {
          "ConnectionStateWaitingForNetwork" -> onConnectionStateChanged(TdConnectionState.WAITING_FOR_NETWORK)
          "ConnectionStateConnectingToProxy" -> onConnectionStateChanged(TdConnectionState.CONNECTING_TO_PROXY)
          "ConnectionStateConnecting" -> onConnectionStateChanged(TdConnectionState.CONNECTING)
          "ConnectionStateUpdating" -> onConnectionStateChanged(TdConnectionState.UPDATING)
          "ConnectionStateReady" -> onConnectionStateChanged(TdConnectionState.READY)
        }
      }
    }
  }
}
