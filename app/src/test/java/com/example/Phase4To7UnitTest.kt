package com.example

import com.example.core.security.FileVaultCryptoEngine
import com.example.data.BackupExclusionMatcher
import com.example.domain.DuplicateGroup
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.domain.TransferDirection
import com.example.domain.TransferStatus
import com.example.domain.TransferTaskItem
import com.example.feature.cloud.CountryCodeCatalog
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4To7UnitTest {

  @Test
  fun fileVaultEncryptAndDecryptRoundTripRestoresOriginalNameAndBytes() {
    val plaintext = "NexDrive AES-256-GCM confidential payload".repeat(24).toByteArray(Charsets.UTF_8)
    val encryptedOut = ByteArrayOutputStream()
    FileVaultCryptoEngine.encryptStream(
      input = ByteArrayInputStream(plaintext),
      output = encryptedOut,
      originalFileName = "secret_notes.txt",
      passphrase = "nexdrive-strong-pass".toCharArray(),
    )

    val encryptedBytes = encryptedOut.toByteArray()
    assertTrue(encryptedBytes.size > plaintext.size)

    val decryptedOut = ByteArrayOutputStream()
    val restoredName =
      FileVaultCryptoEngine.decryptStream(
        input = ByteArrayInputStream(encryptedBytes),
        output = decryptedOut,
        passphrase = "nexdrive-strong-pass".toCharArray(),
      )

    assertEquals("secret_notes.txt", restoredName)
    assertArrayEquals(plaintext, decryptedOut.toByteArray())
  }

  @Test
  fun fileVaultRejectsWrongPassphrase() {
    val plaintext = "Private key material".toByteArray(Charsets.UTF_8)
    val encryptedOut = ByteArrayOutputStream()
    FileVaultCryptoEngine.encryptStream(
      input = ByteArrayInputStream(plaintext),
      output = encryptedOut,
      originalFileName = "keys.txt",
      passphrase = "correct-password".toCharArray(),
    )

    var thrown: Throwable? = null
    try {
      FileVaultCryptoEngine.decryptStream(
        input = ByteArrayInputStream(encryptedOut.toByteArray()),
        output = ByteArrayOutputStream(),
        passphrase = "wrong-password".toCharArray(),
      )
    } catch (t: Throwable) {
      thrown = t
    }
    assertTrue(
      "Expected AEADBadTagException in cause chain",
      thrown is AEADBadTagException || thrown?.cause is AEADBadTagException,
    )
  }

  @Test
  fun backupExclusionMatcherParsesAndMatchesExtensions() {
    val excluded = BackupExclusionMatcher.parseExcludedExtensions(" tmp, .LOG , bak ")
    assertEquals(setOf("tmp", "log", "bak"), excluded)
    assertTrue(BackupExclusionMatcher.isExcluded("cache.TMP", excluded))
    assertTrue(BackupExclusionMatcher.isExcluded("app.log", excluded))
    assertFalse(BackupExclusionMatcher.isExcluded("report.pdf", excluded))
  }

  @Test
  fun transferProgressAndDuplicateReclaimableCalculationsAreAccurate() {
    val task =
      TransferTaskItem(
        id = "t1",
        direction = TransferDirection.UPLOAD,
        fileName = "archive.zip",
        localUriOrPath = "/tmp/archive.zip",
        cloudFolderId = "root",
        totalBytes = 1_000L,
        transferredBytes = 250L,
        status = TransferStatus.RUNNING,
        failureReason = null,
        updatedAtMillis = 0L,
      )
    assertEquals(0.25f, task.progressFraction, 0.001f)

    val node =
      FileNode(
        id = "1",
        name = "photo.jpg",
        uriOrPath = "/tmp/photo.jpg",
        parentUriOrPath = "/tmp",
        isDirectory = false,
        sizeBytes = 5_000L,
        lastModifiedMillis = 1L,
        mimeType = "image/jpeg",
        extension = "jpg",
        category = FileCategory.IMAGES,
        source = FileSource.LOCAL_WORKSPACE,
        isHidden = false,
      )
    val dupGroup = DuplicateGroup(sha256 = "abc", sizeBytes = 5_000L, files = listOf(node, node.copy(id = "2"), node.copy(id = "3")))
    assertEquals(10_000L, dupGroup.reclaimableBytes)
  }

  @Test
  fun zipRoundTripAndZipSlipCanonicalPathGuard() {
    val tempDir = Files.createTempDirectory("nexdrive_zip_test").toFile()
    try {
      val zipFile = File(tempDir, "bundle.zip")
      ZipOutputStream(zipFile.outputStream()).use { zos ->
        zos.putNextEntry(ZipEntry("docs/readme.txt"))
        zos.write("hello nexdrive".toByteArray())
        zos.closeEntry()
      }

      val destDir = File(tempDir, "out").apply { mkdirs() }
      val canonicalDest = destDir.canonicalPath
      ZipInputStream(zipFile.inputStream()).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          val target = File(destDir, entry.name)
          assertTrue(target.canonicalPath.startsWith(canonicalDest))
          target.parentFile?.mkdirs()
          target.outputStream().use { zis.copyTo(it) }
          entry = zis.nextEntry
        }
      }
      assertEquals("hello nexdrive", File(destDir, "docs/readme.txt").readText())
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun countryCodeCatalogSupportsWorldwideSearchAndE164Formatting() {
    assertTrue(CountryCodeCatalog.allCountries.size >= 190)

    val bdMatches = CountryCodeCatalog.filterCountries("Bangladesh")
    assertTrue(bdMatches.any { it.isoCode == "BD" && it.dialCode == "+880" })

    val plusOneMatches = CountryCodeCatalog.filterCountries("+1")
    assertTrue(plusOneMatches.any { it.isoCode == "US" })
    assertTrue(plusOneMatches.any { it.isoCode == "CA" })

    val bd = CountryCodeCatalog.allCountries.first { it.isoCode == "BD" }
    val us = CountryCodeCatalog.allCountries.first { it.isoCode == "US" }
    val jp = CountryCodeCatalog.allCountries.first { it.isoCode == "JP" }

    assertEquals("+8801712345678", CountryCodeCatalog.formatInternationalPhoneNumber(bd, "01712 345678"))
    assertEquals("+8801344871624", CountryCodeCatalog.formatInternationalPhoneNumber(bd, "1344871624"))
    assertEquals("+8801344871624", CountryCodeCatalog.formatInternationalPhoneNumber(bd, "+880+1344871624"))
    assertEquals("+8801712345678", CountryCodeCatalog.formatInternationalPhoneNumber(bd, "8801712345678"))
    assertEquals("+12025550143", CountryCodeCatalog.formatInternationalPhoneNumber(us, "(202) 555-0143"))
    assertEquals("+819012345678", CountryCodeCatalog.formatInternationalPhoneNumber(jp, "090 1234 5678"))
    assertEquals("+447700900123", CountryCodeCatalog.formatInternationalPhoneNumber(bd, "+447700900123"))
  }
}
