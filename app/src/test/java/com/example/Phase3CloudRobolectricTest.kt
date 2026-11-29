package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.DiagnosticLogger
import com.example.core.database.NexDriveDatabase
import com.example.core.security.SecureCredentialStore
import com.example.data.CloudRepositoryImpl
import com.example.data.PreferencesRepositoryImpl
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdChannelInfo
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdDownloadRequest
import com.nexdrive.telegram.tdlib.TdLibClientBoundary
import com.nexdrive.telegram.tdlib.TdLibDiagnostics
import com.nexdrive.telegram.tdlib.TdLibNativeStatus
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdMessageSendEvent
import com.nexdrive.telegram.tdlib.TdOperationResult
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
    override suspend fun logout(): TdOperationResult<Unit> = TdOperationResult.Success(Unit)
  }
}
