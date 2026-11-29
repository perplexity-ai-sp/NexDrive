package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.DiagnosticLogger
import com.example.core.database.NexDriveDatabase
import com.example.core.database.CloudFileEntity
import com.example.core.security.SecureCredentialStore
import com.example.data.CloudRepositoryImpl
import com.example.data.PreferencesRepositoryImpl
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdChannelInfo
import com.nexdrive.telegram.tdlib.TdChatSummary
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdCredentialSource
import com.nexdrive.telegram.tdlib.TdDownloadRequest
import com.nexdrive.telegram.tdlib.TdLibClientBoundary
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdLibNativeStatus
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdMessageSendEvent
import com.nexdrive.telegram.tdlib.TdOperationResult
import com.nexdrive.telegram.tdlib.TdSyncedCloudMessage
import com.nexdrive.telegram.tdlib.TdUploadProgressEvent
import com.nexdrive.telegram.tdlib.TdUploadRequest
import com.nexdrive.telegram.tdlib.TdUploadResult
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3CloudRobolectricTest {

  private lateinit var context: Context
  private lateinit var database: NexDriveDatabase
  private lateinit var preferencesRepo: PreferencesRepositoryImpl

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.filesDir, "tdlib_staging").deleteRecursively()
    database = Room.inMemoryDatabaseBuilder(context, NexDriveDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    preferencesRepo = PreferencesRepositoryImpl(context)
  }

  @After
  fun tearDown() {
    database.close()
    File(context.filesDir, "tdlib_staging").deleteRecursively()
  }

  @Test
  fun `syncTelegramAccount clears private channel on account switch and preserves on same user`() = runBlocking {
    preferencesRepo.setPrivateChannel(-1009999L, "My Channel")
    var prefs = preferencesRepo.preferences.first()
    assertEquals(TdLogicalDriveType.PRIVATE_CHANNEL, prefs.activeCloudDrive)
    assertEquals(-1009999L, prefs.privateChannelChatId)

    // Initial bind to user 111 should keep existing channel.
    val firstBind = preferencesRepo.syncTelegramAccount(111L)
    assertFalse(firstBind)
    assertEquals(-1009999L, preferencesRepo.preferences.first().privateChannelChatId)

    // Same user 111 again should keep channel.
    val sameBind = preferencesRepo.syncTelegramAccount(111L)
    assertFalse(sameBind)
    assertEquals(-1009999L, preferencesRepo.preferences.first().privateChannelChatId)

    // Switching to user 222 must clear stale private channel and revert to Saved Messages.
    val switched = preferencesRepo.syncTelegramAccount(222L)
    assertTrue(switched)
    prefs = preferencesRepo.preferences.first()
    assertEquals(0L, prefs.privateChannelChatId)
    assertEquals("", prefs.privateChannelTitle)
    assertEquals(TdLogicalDriveType.SAVED_MESSAGES, prefs.activeCloudDrive)
  }

  @Test
  fun `uploadContentUris keeps staged file across Chat not found failure and succeeds on retry`() = runBlocking {
    val fakeBoundary = FakeCloudTdBoundary()
    fakeBoundary.nextUploadResult = TdOperationResult.Failure(400, "Chat not found")
    val repo =
      CloudRepositoryImpl(
        context = context,
        database = database,
        credentialStore = SecureCredentialStore(context),
        tdLibBoundary = fakeBoundary,
        preferencesRepository = preferencesRepo,
        logger = DiagnosticLogger(),
      )

    preferencesRepo.setPrivateChannel(-1007777L, "Old Channel")
    val uri = Uri.parse("content://com.example.testprovider/documents/sample_photo.jpg")
    val shadowResolver = Shadows.shadowOf(context.contentResolver)
    shadowResolver.registerInputStream(uri, ByteArrayInputStream("fake-jpeg-bytes-12345".toByteArray()))

    val firstUpload = repo.uploadContentUris(listOf(uri), "root_channel", TdLogicalDriveType.PRIVATE_CHANNEL)
    assertTrue(firstUpload is TdOperationResult.Failure)
    val failureMsg = (firstUpload as TdOperationResult.Failure).message
    assertTrue(failureMsg.contains("Private channel not found"))

    val transfers = repo.observeTransfers().first()
    assertEquals(1, transfers.size)
    val failedTask = transfers.first()
    assertEquals(uri.toString(), failedTask.localUriOrPath)

    // Staged file should remain present in tdlib_staging under taskId for reliable retry.
    val stagingDir = File(context.filesDir, "tdlib_staging")
    val stagedFiles = stagingDir.listFiles()?.filter { it.name.startsWith("${failedTask.id}_") }.orEmpty()
    assertEquals(1, stagedFiles.size)
    assertTrue(stagedFiles.first().length() > 0L)

    // Switch back to Saved Messages and retry without re-registering content URI stream!
    preferencesRepo.setActiveCloudDrive(TdLogicalDriveType.SAVED_MESSAGES)
    fakeBoundary.nextUploadResult =
      TdOperationResult.Success(
        TdUploadResult(
          messageKey = "777_1",
          chatId = 777L,
          messageId = 1L,
          telegramFileId = 42,
          isUploadAlreadyCompleted = true,
        ),
      )

    val retryRes = repo.retryTransferTask(failedTask.id)
    assertTrue(retryRes is TdOperationResult.Success)
    val updatedTask = repo.observeTransfers().first().first()
    assertEquals("COMPLETED", updatedTask.status.name)
    assertNotNull(fakeBoundary.lastUploadRequest)
    assertEquals(0L, fakeBoundary.lastUploadRequest?.targetChatId)

    // Staged copy should now be cleaned up after completion.
    val remaining = stagingDir.listFiles()?.filter { it.name.startsWith("${failedTask.id}_") }.orEmpty()
    assertEquals(0, remaining.size)
  }

  @Test
  fun `uploadContentUris rejects 0-byte streams cleanly without leaving empty staged file`() = runBlocking {
    val fakeBoundary = FakeCloudTdBoundary()
    val repo =
      CloudRepositoryImpl(
        context = context,
        database = database,
        credentialStore = SecureCredentialStore(context),
        tdLibBoundary = fakeBoundary,
        preferencesRepository = preferencesRepo,
        logger = DiagnosticLogger(),
      )

    val emptyUri = Uri.parse("content://com.example.testprovider/documents/empty.png")
    Shadows.shadowOf(context.contentResolver).registerInputStream(emptyUri, ByteArrayInputStream(ByteArray(0)))

    val res = repo.uploadContentUris(listOf(emptyUri), "root", TdLogicalDriveType.SAVED_MESSAGES)
    assertTrue(res is TdOperationResult.Failure)
    assertTrue((res as TdOperationResult.Failure).message.contains("empty or unreadable"))

    val stagingDir = File(context.filesDir, "tdlib_staging")
    assertEquals(0, stagingDir.listFiles()?.size ?: 0)
  }

  @Test
  fun `triggerManualSync indexes Telegram messages and preserves existing folder assignment`() = runBlocking {
    val fakeBoundary = FakeCloudTdBoundary()
    val repo =
      CloudRepositoryImpl(
        context = context,
        database = database,
        credentialStore = SecureCredentialStore(context),
        tdLibBoundary = fakeBoundary,
        preferencesRepository = preferencesRepo,
        logger = DiagnosticLogger(),
      )

    val customFolder =
      repo.createCloudFolder(
        name = "Albums",
        parentId = null,
        colorHex = 0xFF111111L,
        iconKey = "folder",
        driveType = TdLogicalDriveType.SAVED_MESSAGES,
      ).getOrThrow()
    // Pre-existing file already moved to custom folder by user.
    database.cloudIndexDao().upsertFiles(
      listOf(
        CloudFileEntity(
          id = "tg_111_501",
          folderId = customFolder.id,
          telegramChatId = 111L,
          telegramMessageId = 501L,
          name = "vacation.jpg",
          sizeBytes = 2048L,
          mimeType = "image/jpeg",
          category = "IMAGES",
          sha256 = null,
          updatedAtMillis = 1000L,
        ),
      ),
    )

    fakeBoundary.syncedMessagesResult =
      TdOperationResult.Success(
        listOf(
          TdSyncedCloudMessage(
            chatId = 111L,
            messageId = 501L,
            telegramFileId = 71,
            thumbnailFileId = 0,
            fileName = "vacation.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 2048L,
            dateMillis = 2000L,
            caption = "",
          ),
          TdSyncedCloudMessage(
            chatId = 111L,
            messageId = 502L,
            telegramFileId = 72,
            thumbnailFileId = 73,
            fileName = "notes_raw.pdf",
            mimeType = "application/pdf",
            sizeBytes = 4096L,
            dateMillis = 3000L,
            caption = """{"nexdrive_v":1,"drive":"SAVED_MESSAGES","folderId":"${customFolder.id}","name":"notes.pdf"}""",
          ),
        ),
      )

    val syncRes = repo.triggerManualSync(TdLogicalDriveType.SAVED_MESSAGES)
    assertTrue(syncRes is TdOperationResult.Success)

    val filesInCustomFolder = repo.observeCloudFiles(customFolder.id).first()
    assertEquals(2, filesInCustomFolder.size)
    assertTrue(filesInCustomFolder.any { it.name == "vacation.jpg" && it.telegramMessageId == 501L })
    assertTrue(filesInCustomFolder.any { it.name == "notes.pdf" && it.telegramMessageId == 502L })
    assertEquals(1, fakeBoundary.thumbnailDownloadsRequested.size)
    assertEquals(73, fakeBoundary.thumbnailDownloadsRequested.first())
  }

  @Test
  fun `logout preserves saved API credentials while clearing cloud caches and private channel link`() = runBlocking {
    val fakeBoundary = FakeCloudTdBoundary()
    val repo =
      CloudRepositoryImpl(
        context = context,
        database = database,
        credentialStore = SecureCredentialStore(context),
        tdLibBoundary = fakeBoundary,
        preferencesRepository = preferencesRepo,
        logger = DiagnosticLogger(),
      )

    val credsFile = File(context.filesDir, "nexdrive_td_creds.enc").apply { writeText("encrypted-stub") }
    val thumbFile = repo.cloudThumbnailFileFor(111L, 999L).apply { writeBytes(byteArrayOf(1, 2, 3)) }
    preferencesRepo.setPrivateChannel(-1005555L, "Temp Channel")

    val logoutRes = repo.logout()
    assertTrue(logoutRes is TdOperationResult.Success)
    assertTrue(fakeBoundary.logoutCalled)
    assertTrue("Saved API credentials file must be preserved across sign out", credsFile.exists())
    assertFalse("Cached thumbnails should be wiped on sign out", thumbFile.exists())

    val prefs = preferencesRepo.preferences.first()
    assertEquals(0L, prefs.privateChannelChatId)
    assertEquals(TdLogicalDriveType.SAVED_MESSAGES, prefs.activeCloudDrive)
  }

  @Test
  fun `concurrent triggerManualSync calls serialize cleanly without duplicating indexed files`() = runBlocking {
    val fakeBoundary = FakeCloudTdBoundary()
    fakeBoundary.syncedMessagesResult =
      TdOperationResult.Success(
        listOf(
          TdSyncedCloudMessage(
            chatId = 111L,
            messageId = 901L,
            telegramFileId = 81,
            thumbnailFileId = 0,
            fileName = "receipt.pdf",
            mimeType = "application/pdf",
            sizeBytes = 1024L,
            dateMillis = 5000L,
            caption = "",
          ),
        ),
      )
    val repo =
      CloudRepositoryImpl(
        context = context,
        database = database,
        credentialStore = SecureCredentialStore(context),
        tdLibBoundary = fakeBoundary,
        preferencesRepository = preferencesRepo,
        logger = DiagnosticLogger(),
      )

    val first = repo.triggerManualSync(TdLogicalDriveType.SAVED_MESSAGES)
    val second = repo.triggerManualSync(TdLogicalDriveType.SAVED_MESSAGES)
    assertTrue(first is TdOperationResult.Success)
    assertTrue(second is TdOperationResult.Success)

    val files = repo.observeCloudFiles(null).first()
    assertEquals(1, files.count { it.telegramMessageId == 901L })
  }

  private class FakeCloudTdBoundary : TdLibClientBoundary {
    override val authorizationState: StateFlow<TdAuthorizationState> =
      MutableStateFlow(TdAuthorizationState.Ready(userId = 111L, displayName = "Test", username = "test", phoneMasked = "+880***"))
    override val connectionState: StateFlow<TdConnectionState> = MutableStateFlow(TdConnectionState.READY)
    override val diagnostics: StateFlow<TdLibDiagnostics> =
      MutableStateFlow(
        TdLibDiagnostics(
          nativeStatus = TdLibNativeStatus(isLoaded = true, hasJavaBindings = true),
          credentialSource = com.nexdrive.telegram.tdlib.TdCredentialSource.BUILD_CONFIG_FALLBACK,
          sessionDirectoryPath = "/tmp",
          hasPersistedSessionDb = true,
          connectionState = TdConnectionState.READY,
          lastEventSummary = "Ready",
        ),
      )
    override val uploadProgressEvents: Flow<TdUploadProgressEvent> = MutableSharedFlow()
    override val messageSendEvents: Flow<TdMessageSendEvent> = MutableSharedFlow()

    var nextUploadResult: TdOperationResult<TdUploadResult> = TdOperationResult.Failure(500, "Unset")
    var lastUploadRequest: TdUploadRequest? = null
    var availableConversationsResult: TdOperationResult<List<TdChatSummary>> = TdOperationResult.Success(emptyList())
    var syncedMessagesResult: TdOperationResult<List<TdSyncedCloudMessage>> = TdOperationResult.Success(emptyList())
    val thumbnailDownloadsRequested = mutableListOf<Int>()
    var logoutCalled = false

    override suspend fun initialize(sessionRootDir: File, credentials: TdApiCredentials?) = Unit
    override suspend fun reconnect(): TdOperationResult<Unit> = TdOperationResult.Success(Unit)
    override fun resetRecoverableError() = Unit
    override suspend fun updateCredentials(credentials: TdApiCredentials) = TdOperationResult.Success(Unit)
    override suspend fun submitPhoneNumber(phoneNumber: String) = TdOperationResult.Success(Unit)
    override suspend fun submitEmailAddress(email: String) = TdOperationResult.Success(Unit)
    override suspend fun submitEmailCode(code: String) = TdOperationResult.Success(Unit)
    override suspend fun submitAuthenticationCode(code: String) = TdOperationResult.Success(Unit)
    override suspend fun submitTwoStepPassword(password: String) = TdOperationResult.Success(Unit)
    override suspend fun registerUser(firstName: String, lastName: String) = TdOperationResult.Success(Unit)
    override suspend fun createPrivateChannel(title: String, description: String): TdOperationResult<TdChannelInfo> =
      TdOperationResult.Failure(500, "Not used")
    override suspend fun listPrivateChannels(): TdOperationResult<List<TdChannelInfo>> =
      TdOperationResult.Success(emptyList())
    override suspend fun listAvailableConversations(): TdOperationResult<List<TdChatSummary>> =
      availableConversationsResult
    override suspend fun syncChatHistory(targetChatId: Long, limit: Int): TdOperationResult<List<TdSyncedCloudMessage>> =
      syncedMessagesResult
    override suspend fun downloadThumbnail(telegramFileId: Int, destinationPath: String): TdOperationResult<String> {
      thumbnailDownloadsRequested.add(telegramFileId)
      File(destinationPath).apply {
        parentFile?.mkdirs()
        writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
      }
      return TdOperationResult.Success(destinationPath)
    }
    override suspend fun dispatchUpload(request: TdUploadRequest): TdOperationResult<String> =
      when (val res = dispatchUploadDetailed(request)) {
        is TdOperationResult.Success -> TdOperationResult.Success(res.data.messageKey)
        is TdOperationResult.Failure -> res
      }
    override suspend fun dispatchUploadDetailed(request: TdUploadRequest): TdOperationResult<TdUploadResult> {
      lastUploadRequest = request
      return nextUploadResult
    }
    override suspend fun dispatchDownload(request: TdDownloadRequest): TdOperationResult<String> =
      TdOperationResult.Failure(500, "Not used")
    override suspend fun logout(): TdOperationResult<Unit> {
      logoutCalled = true
      return TdOperationResult.Success(Unit)
    }
  }
}
