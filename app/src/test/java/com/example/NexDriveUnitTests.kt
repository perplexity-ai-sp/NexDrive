package com.example

import com.example.core.common.ByteFormatter
import com.example.core.common.DiagnosticLogger
import com.example.core.common.FileCategoryClassifier
import com.example.domain.CategoryStats
import com.example.domain.DeviceStorageOverview
import com.example.domain.FileCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NexDriveUnitTests {

  @Test
  fun `diagnostic logger redacts phone numbers codes and hashes`() {
    val logger = DiagnosticLogger()
    logger.log("Auth", "phone=+8801711223344 code=54321 api_hash=0123456789abcdef0123456789abcdef")
    val logged = logger.entries.value.first().message
    assertFalse(logged.contains("8801711223344"))
    assertFalse(logged.contains("54321"))
    assertFalse(logged.contains("0123456789abcdef0123456789abcdef"))
  }

  @Test
  fun `byte formatter and category classifier work accurately`() {
    assertEquals("0 B", ByteFormatter.format(0L))
    assertEquals("1 KB", ByteFormatter.format(1024L))
    assertEquals("1 MB", ByteFormatter.format(1024L * 1024L))
    assertEquals(FileCategory.IMAGES, FileCategoryClassifier.classify("photo.webp"))
    assertEquals(FileCategory.VIDEOS, FileCategoryClassifier.classify("clip.mp4"))
    assertEquals(FileCategory.AUDIO, FileCategoryClassifier.classify("track.flac"))
    assertEquals(FileCategory.APK, FileCategoryClassifier.classify("nexdrive.apk"))
    assertEquals(FileCategory.ARCHIVES, FileCategoryClassifier.classify("backup.7z"))
    assertEquals(FileCategory.DOCUMENTS, FileCategoryClassifier.classify("notes.pdf"))
    assertEquals(FileCategory.OTHER, FileCategoryClassifier.classify("binary.bin"))
  }

  @Test
  fun `device storage overview computes fraction safely`() {
    val overview =
      DeviceStorageOverview(
        totalBytes = 1000L,
        usedBytes = 250L,
        availableBytes = 750L,
        appCacheBytes = 50L,
        indexedLocalBytes = 100L,
        categoryCounts = mapOf(FileCategory.DOCUMENTS to CategoryStats(FileCategory.DOCUMENTS, 2, 100L)),
      )
    assertEquals(0.25f, overview.usedFraction, 0.001f)
  }
}
