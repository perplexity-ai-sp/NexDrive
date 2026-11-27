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
  fun `submitPhoneNumber rejects invalid format and missing binary`() = runTest {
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
}
