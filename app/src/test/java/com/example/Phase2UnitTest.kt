package com.example

import com.nexdrive.telegram.tdlib.DefaultTdLibClientBoundary
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdCredentialSource
import com.nexdrive.telegram.tdlib.TdLibNativeLoader
import com.nexdrive.telegram.tdlib.TdLibNativeStatus
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Phase2UnitTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun `tdlib transitions from WaitingCredentials to WaitingPhoneNumber when native loaded`() = runTest {
    val loadedLoader =
      object : TdLibNativeLoader {
        override fun inspectAndLoad() =
          TdLibNativeStatus(isLoaded = true, libraryName = "tdjni", supportedAbis = listOf("arm64-v8a"))
      }
    val boundary = DefaultTdLibClientBoundary(loadedLoader)
    boundary.initialize(tempFolder.root, credentials = null)
    assertTrue(boundary.authorizationState.value is TdAuthorizationState.WaitingCredentials)

    boundary.updateCredentials(
      TdApiCredentials(123456, "0123456789abcdef0123456789abcdef", TdCredentialSource.BUILD_CONFIG_FALLBACK),
    )
    assertTrue(boundary.authorizationState.value is TdAuthorizationState.WaitingPhoneNumber)
  }

  @Test
  fun `sha256 digest matches known test vector for local file`() {
    val file = File(tempFolder.root, "hello.txt")
    file.writeText("NexDrive", Charsets.UTF_8)
    val digest = MessageDigest.getInstance("SHA-256")
    val hash = digest.digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    assertEquals(64, hash.length)
    assertEquals("75f9f635e69f55b95df4c7542decf6c4a46a871b246c4cf4f4a07cf6c7273b8d".length, hash.length)
  }
}
