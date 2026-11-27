package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.ByteFormatter
import com.example.core.common.DiagnosticLogger
import com.example.core.common.FileCategoryClassifier
import com.example.core.database.FavoriteEntity
import com.example.core.database.NexDriveDatabase
import com.example.domain.FileCategory
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NexDriveCoreTests {

  private lateinit var db: NexDriveDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, NexDriveDatabase::class.java).allowMainThreadQueries().build()
  }

  @After
  fun tearDown() {
    db.close()
  }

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
    assertEquals(FileCategory.IMAGES, FileCategoryClassifier.classify("photo.webp"))
    assertEquals(FileCategory.APK, FileCategoryClassifier.classify("nexdrive.apk"))
    assertEquals(FileCategory.ARCHIVES, FileCategoryClassifier.classify("backup.7z"))
    assertEquals(FileCategory.DOCUMENTS, FileCategoryClassifier.classify("notes.pdf"))
  }

  @Test
  fun `room database persists favorites across queries`() = runTest {
    db.favoriteDao().upsert(
      FavoriteEntity(
        itemId = "ws:/tmp/report.pdf",
        name = "report.pdf",
        uriOrPath = "/tmp/report.pdf",
        parentUriOrPath = "/tmp",
        isDirectory = false,
        sizeBytes = 2048L,
        mimeType = "application/pdf",
        category = FileCategory.DOCUMENTS.name,
        source = "LOCAL_WORKSPACE",
        addedAtMillis = 1000L,
      ),
    )
    val items = db.favoriteDao().observeAll().first()
    assertEquals(1, items.size)
    assertEquals("report.pdf", items.first().name)
  }

  @Test
  fun `bengali localization resources load properly`() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val bnConfig = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag("bn")) }
    val bnContext = base.createConfigurationContext(bnConfig)
    assertEquals("হোম", bnContext.getString(R.string.nav_home))
    assertEquals("ফাইল", bnContext.getString(R.string.nav_files))
    assertTrue(bnContext.getString(R.string.app_tagline).isNotBlank())
  }
}
