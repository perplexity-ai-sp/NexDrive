package com.nexdrive.telegram.tdlib

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TdLibClientBoundaryTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun `missing native binary transitions honestly to MissingNativeBinary`() = runTest {
    val fakeLoader =
      object : TdLibNativeLoader {
        override fun inspectAndLoad() =
          TdLibNativeStatus(
            isLoaded = false,
            libraryName = "tdjni",
            supportedAbis = listOf("arm64-v8a"),
            errorMessage = "dlopen failed: libtdjni.so not found",
          )
      }
    val boundary = DefaultTdLibClientBoundary(fakeLoader)
    val sessionDir = File(tempFolder.root, "tdlib")

    boundary.initialize(
      sessionRootDir = sessionDir,
      credentials = TdApiCredentials(12345, "0123456789abcdef0123456789abcdef", TdCredentialSource.USER_INPUT),
    )

    val auth = boundary.authorizationState.value
    assertTrue(auth is TdAuthorizationState.MissingNativeBinary)
    assertEquals(TdConnectionState.DISCONNECTED, boundary.connectionState.value)
    assertFalse(boundary.diagnostics.value.nativeStatus.isLoaded)
  }

  @Test
  fun `submitPhoneNumber rejects invalid format and dispatches valid format when loaded`() = runTest {
    val loadedLoader =
      object : TdLibNativeLoader {
        override fun inspectAndLoad() =
          TdLibNativeStatus(isLoaded = true, libraryName = "tdjni", supportedAbis = listOf("arm64-v8a"))
      }
    val boundary = DefaultTdLibClientBoundary(loadedLoader)
    boundary.initialize(
      sessionRootDir = tempFolder.root,
      credentials = TdApiCredentials(12345, "0123456789abcdef0123456789abcdef", TdCredentialSource.USER_INPUT),
    )

    val invalidRes = boundary.submitPhoneNumber("01711")
    assertTrue(invalidRes is TdOperationResult.Failure)

    val validRes = boundary.submitPhoneNumber("+8801711000000")
    assertTrue(validRes is TdOperationResult.Success)
  }

  @Test
  fun `upload and download reject cleanly when native binary or ready session is absent`() = runTest {
    val fakeLoader =
      object : TdLibNativeLoader {
        override fun inspectAndLoad() =
          TdLibNativeStatus(isLoaded = false, libraryName = "tdjni", supportedAbis = listOf("arm64-v8a"))
      }
    val boundary = DefaultTdLibClientBoundary(fakeLoader)
    boundary.initialize(tempFolder.root, null)

    val uploadRes =
      boundary.dispatchUpload(
        TdUploadRequest(
          localPath = "/tmp/sample.txt",
          fileName = "sample.txt",
          targetChatId = 0L,
          folderId = "cf_1",
          captionIndexJson = "{}",
        ),
      )
    assertTrue(uploadRes is TdOperationResult.Failure)
    assertTrue((uploadRes as TdOperationResult.Failure).requiresNativeLibrary)

    val downloadRes =
      boundary.dispatchDownload(
        TdDownloadRequest(telegramFileId = 42, destinationPath = "/tmp/out.txt"),
      )
    assertTrue(downloadRes is TdOperationResult.Failure)
    assertTrue((downloadRes as TdOperationResult.Failure).requiresNativeLibrary)
  }

  @Test
  fun `session db detection and logout cleanup work accurately`() = runTest {
    val loadedLoader =
      object : TdLibNativeLoader {
        override fun inspectAndLoad() =
          TdLibNativeStatus(isLoaded = true, libraryName = "tdjni", supportedAbis = listOf("arm64-v8a"))
      }
    val sessionDir = File(tempFolder.root, "session_root")
    val binlog = File(sessionDir, "tdlib_db/td.binlog").apply {
      parentFile?.mkdirs()
      writeBytes(byteArrayOf(1, 2, 3, 4))
    }

    val boundary = DefaultTdLibClientBoundary(loadedLoader)
    boundary.initialize(
      sessionRootDir = sessionDir,
      credentials = TdApiCredentials(99999, "abcdef0123456789abcdef0123456789", TdCredentialSource.USER_INPUT),
    )

    assertTrue(boundary.diagnostics.value.hasPersistedSessionDb)

    boundary.logout()
    assertFalse(binlog.exists())
    assertFalse(boundary.diagnostics.value.hasPersistedSessionDb)
  }

  @Test
  fun `concurrent initialize stays consistent and channel actions guard on missing binary`() = runTest {
    val loadedLoader =
      object : TdLibNativeLoader {
        override fun inspectAndLoad() =
          TdLibNativeStatus(isLoaded = true, libraryName = "tdjni", supportedAbis = listOf("arm64-v8a"))
      }
    val boundary = DefaultTdLibClientBoundary(loadedLoader)
    val creds = TdApiCredentials(12345, "0123456789abcdef0123456789abcdef", TdCredentialSource.USER_INPUT)
    boundary.initialize(sessionRootDir = tempFolder.root, credentials = creds)
    boundary.initialize(sessionRootDir = tempFolder.root, credentials = creds)

    assertTrue(boundary.authorizationState.value is TdAuthorizationState.WaitingPhoneNumber)

    val missingLoader =
      object : TdLibNativeLoader {
        override fun inspectAndLoad() =
          TdLibNativeStatus(isLoaded = false, libraryName = "tdjni", supportedAbis = listOf("arm64-v8a"))
      }
    val unreadyBoundary = DefaultTdLibClientBoundary(missingLoader)
    unreadyBoundary.initialize(tempFolder.root, null)

    val createRes = unreadyBoundary.createPrivateChannel("My Cloud")
    assertTrue(createRes is TdOperationResult.Failure)
    assertTrue((createRes as TdOperationResult.Failure).requiresNativeLibrary)

    val listRes = unreadyBoundary.listPrivateChannels()
    assertTrue(listRes is TdOperationResult.Failure)
    assertTrue((listRes as TdOperationResult.Failure).requiresNativeLibrary)

    val convRes = unreadyBoundary.listAvailableConversations()
    assertTrue(convRes is TdOperationResult.Failure)
    assertTrue((convRes as TdOperationResult.Failure).requiresNativeLibrary)

    val syncRes = unreadyBoundary.syncChatHistory(targetChatId = 0L)
    assertTrue(syncRes is TdOperationResult.Failure)
    assertTrue((syncRes as TdOperationResult.Failure).requiresNativeLibrary)

    val thumbRes = unreadyBoundary.downloadThumbnail(telegramFileId = 1, destinationPath = "${tempFolder.root.absolutePath}/t.jpg")
    assertTrue(thumbRes is TdOperationResult.Failure)
    assertTrue((thumbRes as TdOperationResult.Failure).requiresNativeLibrary)
  }

  @Test
  fun `inactive client with java bindings returns failure instead of silent success`() = runTest {
    val bindingsLoader =
      object : TdLibNativeLoader {
        override fun inspectAndLoad() =
          TdLibNativeStatus(
            isLoaded = true,
            hasJavaBindings = true,
            libraryName = "tdjni",
            supportedAbis = listOf("arm64-v8a"),
          )
      }
    val boundary = DefaultTdLibClientBoundary(bindingsLoader)
    boundary.initialize(
      sessionRootDir = tempFolder.root,
      credentials = TdApiCredentials(12345, "0123456789abcdef0123456789abcdef", TdCredentialSource.USER_INPUT),
    )

    val phoneRes = boundary.submitPhoneNumber("+8801344871624")
    assertTrue(phoneRes is TdOperationResult.Failure)
    assertEquals(503, (phoneRes as TdOperationResult.Failure).code)

    val codeRes = boundary.submitAuthenticationCode("12345")
    assertTrue(codeRes is TdOperationResult.Failure)
    assertEquals(503, (codeRes as TdOperationResult.Failure).code)

    val passRes = boundary.submitTwoStepPassword("secret")
    assertTrue(passRes is TdOperationResult.Failure)
    assertEquals(503, (passRes as TdOperationResult.Failure).code)

    assertTrue(boundary.submitEmailAddress("invalid-email") is TdOperationResult.Failure)
    assertTrue(boundary.submitEmailCode("12") is TdOperationResult.Failure)
    assertTrue(boundary.registerUser("   ") is TdOperationResult.Failure)
  }

  @Test
  fun `reconnect handles uninitialized and missing binary honestly`() = runTest {
    val missingLoader =
      object : TdLibNativeLoader {
        override fun inspectAndLoad() =
          TdLibNativeStatus(isLoaded = false, libraryName = "tdjni", supportedAbis = listOf("arm64-v8a"))
      }
    val uninitialized = DefaultTdLibClientBoundary(missingLoader)
    val uninitRes = uninitialized.reconnect()
    assertTrue(uninitRes is TdOperationResult.Failure)

    uninitialized.initialize(tempFolder.root, null)
    val missingRes = uninitialized.reconnect()
    assertTrue(missingRes is TdOperationResult.Failure)
    assertTrue((missingRes as TdOperationResult.Failure).requiresNativeLibrary)
  }

  @Test
  fun `tdlib parameters config preserves device and language metadata cleanly`() {
    val cfg =
      TdLibParametersConfig(
        databaseDirectory = "/tmp/db",
        filesDirectory = "/tmp/files",
        apiId = 12345,
        apiHash = "0123456789abcdef0123456789abcdef",
        systemLanguageCode = "bn",
        deviceModel = "Pixel 9",
        systemVersion = "15",
        applicationVersion = "NexDrive 1.0",
      )
    assertEquals("bn", cfg.systemLanguageCode)
    assertEquals("Pixel 9", cfg.deviceModel)
    assertEquals("15", cfg.systemVersion)
    assertEquals("NexDrive 1.0", cfg.applicationVersion)
  }

  @Test
  fun `consumeLastClosedError returns none when unset and does not crash dispatcher`() {
    val dispatcher = TdLibJniDispatcher()
    val (code, msg) = dispatcher.consumeLastClosedError()
    assertEquals(0, code)
    assertEquals(null, msg)
    assertFalse(dispatcher.isClientActive)
  }
}
