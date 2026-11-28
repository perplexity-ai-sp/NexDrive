package com.example

import com.example.data.CloudIndexValidator
import com.example.domain.CloudSyncStatus
import com.example.domain.TransferStatus
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdCredentialSource
import com.nexdrive.telegram.tdlib.TdLibParametersConfig
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3CloudUnitTest {

  @Test
  fun `cloud folder name validator enforces safety and limits`() {
    assertTrue(CloudIndexValidator.sanitizeFolderName("   ").isFailure)
    assertTrue(CloudIndexValidator.sanitizeFolderName("bad/name").isFailure)
    assertTrue(CloudIndexValidator.sanitizeFolderName("bad\\name").isFailure)
    assertTrue(CloudIndexValidator.sanitizeFolderName("a".repeat(65)).isFailure)

    val valid = CloudIndexValidator.sanitizeFolderName("  Tax Docs 2026  ")
    assertTrue(valid.isSuccess)
    assertEquals("Tax Docs 2026", valid.getOrThrow())
  }

  @Test
  fun `caption index json preserves logical drive and folder metadata`() {
    val json =
      CloudIndexValidator.buildCaptionIndexJson(
        folderId = "cf_work",
        driveType = TdLogicalDriveType.PRIVATE_CHANNEL,
        fileName = "report\"2026.pdf",
        sha256 = "abc123",
      )
    assertTrue(json.contains("\"drive\":\"PRIVATE_CHANNEL\""))
    assertTrue(json.contains("\"folderId\":\"cf_work\""))
    assertTrue(json.contains("report'2026.pdf"))
    assertTrue(json.contains("\"sha256\":\"abc123\""))
  }

  @Test
  fun `td api credentials validation and masking protect sensitive data`() {
    val unset = TdApiCredentials(0, "UNSET", TdCredentialSource.NONE)
    assertFalse(unset.isValid)
    assertEquals("—", unset.maskedApiId())

    val valid = TdApiCredentials(1234567, "0123456789abcdef0123456789abcdef", TdCredentialSource.USER_INPUT)
    assertTrue(valid.isValid)
    assertEquals("12***7", valid.maskedApiId())
  }

  @Test
  fun `tdlib parameters disable secret chats for cloud drive index and keep honest enums`() {
    val params =
      TdLibParametersConfig(
        databaseDirectory = "/tmp/db",
        filesDirectory = "/tmp/files",
        apiId = 12345,
        apiHash = "0123456789abcdef",
      )
    assertFalse(params.useSecretChats)
    assertTrue(params.useFileDatabase)
    assertEquals(CloudSyncStatus.AWAITING_TDLIB.name, "AWAITING_TDLIB")
    assertEquals(TransferStatus.FAILED.name, "FAILED")
  }
}
