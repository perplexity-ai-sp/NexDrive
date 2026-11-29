package com.example.feature.cloud

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.NexDriveCard
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.NexDriveTopHeader
import com.example.core.designsystem.iconForFile
import com.example.domain.CloudFolderNode
import com.example.domain.CloudSyncStatus
import com.example.domain.FileCategory
import com.example.domain.SortField
import com.example.domain.TransferDirection
import com.example.domain.TransferStatus
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CloudScreen(
  viewModel: CloudViewModel,
  onNavigateSettings: () -> Unit,
  bottomContentPadding: PaddingValues,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  var showCreateFolderDialog by remember { mutableStateOf(false) }
  var showCreateChannelDialog by remember { mutableStateOf(false) }
  var showChannelPickerDialog by remember { mutableStateOf(false) }
  var showSignOutConfirmDialog by remember { mutableStateOf(false) }
  var folderToRename by remember { mutableStateOf<CloudFolderNode?>(null) }
  var folderToDelete by remember { mutableStateOf<CloudFolderNode?>(null) }

  val uploadQueuedTemplate = stringResource(R.string.cloud_upload_queued_count)
  val downloadStartedTemplate = stringResource(R.string.cloud_download_started)
  val channelCreatedTemplate = stringResource(R.string.cloud_channel_created_msg)
  val channelSelectedTemplate = stringResource(R.string.cloud_channel_selected_msg)
  val folderCreatedTemplate = stringResource(R.string.cloud_folder_created)
  val folderRenamedTemplate = stringResource(R.string.cloud_folder_renamed)
  val folderDeletedMessage = stringResource(R.string.cloud_folder_deleted)

  val mediaPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickMultipleVisualMedia(25),
    ) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.uploadPickedUris(uris, uploadQueuedTemplate)
      }
    }

  val documentPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.uploadPickedUris(uris, uploadQueuedTemplate)
      }
    }

  BackHandler(enabled = state.currentFolderId != null) {
    viewModel.navigateUpFolder()
  }

  val connectionLabel =
    when {
      state.authState is TdAuthorizationState.Ready ->
        when (state.connectionState) {
          TdConnectionState.READY,
          TdConnectionState.UPDATING -> stringResource(R.string.cloud_status_ready)
          TdConnectionState.CONNECTING,
          TdConnectionState.CONNECTING_TO_PROXY,
          TdConnectionState.WAITING_FOR_NETWORK -> stringResource(R.string.cloud_status_connecting)
          TdConnectionState.DISCONNECTED -> stringResource(R.string.cloud_status_disconnected)
        }
      state.authState is TdAuthorizationState.CheckingNativeLibrary || state.isSubmittingAuth ->
        stringResource(R.string.cloud_status_connecting)
      else ->
        stringResource(R.string.cloud_status_disconnected)
    }

  if (showCreateFolderDialog) {
    CreateCloudFolderDialog(
      onDismiss = { showCreateFolderDialog = false },
      onCreate = { name, colorHex, iconKey ->
        showCreateFolderDialog = false
        viewModel.createCloudFolder(name, colorHex, iconKey, folderCreatedTemplate)
      },
    )
  }

  if (showCreateChannelDialog) {
    CreatePrivateChannelDialog(
      onDismiss = { showCreateChannelDialog = false },
      onCreate = { title ->
        showCreateChannelDialog = false
        viewModel.createPrivateChannel(title, channelCreatedTemplate)
      },
    )
  }

  if (showChannelPickerDialog) {
    SelectPrivateChannelDialog(
      channels = state.availableChannels,
      selectedChatId = state.privateChannelChatId,
      isLoading = state.isLoadingChannels,
      onSelect = { ch ->
        showChannelPickerDialog = false
        viewModel.selectPrivateChannel(ch, channelSelectedTemplate)
      },
      onRefresh = viewModel::loadAvailableChannels,
      onDismiss = { showChannelPickerDialog = false },
    )
  }

  folderToRename?.let { target ->
    RenameCloudFolderDialog(
      initialName = target.name,
      onDismiss = { folderToRename = null },
      onSave = { newName ->
        folderToRename = null
        viewModel.renameCloudFolder(target.id, newName, folderRenamedTemplate)
      },
    )
  }

  folderToDelete?.let { target ->
    DeleteCloudFolderDialog(
      folderName = target.name,
      onDismiss = { folderToDelete = null },
      onConfirm = {
        folderToDelete = null
        viewModel.deleteCloudFolder(target.id, folderDeletedMessage)
      },
    )
  }

  if (showSignOutConfirmDialog) {
    SignOutConfirmDialog(
      onDismiss = { showSignOutConfirmDialog = false },
      onConfirm = {
        showSignOutConfirmDialog = false
        viewModel.logout()
      },
    )
  }

  val showDriveContent = state.authState is TdAuthorizationState.Ready

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      NexDriveTopHeader(
        title = stringResource(R.string.cloud_title),
        subtitle = connectionLabel,
        onOpenSettings = onNavigateSettings,
      )
    }

    state.feedbackMessage?.let { msg ->
      val isBannerError = state.isFeedbackError
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("cloud_feedback_banner"),
          shape = RoundedCornerShape(16.dp),
          color = if (isBannerError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, if (isBannerError) MaterialTheme.colorScheme.error.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = msg,
              style = MaterialTheme.typography.bodyMedium,
              color = if (isBannerError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = viewModel::clearFeedback) {
              Icon(
                Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cloud_close),
                tint = if (isBannerError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }

    if (state.authState is TdAuthorizationState.Ready || state.stage == CloudViewStage.AUTH_FLOW) {
      item {
        TelegramConnectAuthSection(
          authState = state.authState,
          isSubmitting = state.isSubmittingAuth,
          onBackToOnboarding = viewModel::backToOnboarding,
          onSubmitPhone = viewModel::submitPhone,
          onSubmitEmail = viewModel::submitEmail,
          onSubmitEmailCode = viewModel::submitEmailCode,
          onSubmitCode = viewModel::submitCode,
          onSubmitPassword = viewModel::submitPassword,
          onRegisterUser = viewModel::registerUser,
          onReconnect = viewModel::reconnect,
          onLogout = { showSignOutConfirmDialog = true },
        )
      }
    } else {
      item {
        TelegramOnboardingView(
          onConnectClick = viewModel::startConnectFlow,
        )
      }
    }

    if (showDriveContent) {
      if (state.authState is TdAuthorizationState.Ready) {
        item {
          CloudUploadActionBar(
            isUploading = state.isUploading,
            onUploadMedia = {
              mediaPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
              )
            },
            onUploadFiles = {
              documentPickerLauncher.launch(arrayOf("*/*"))
            },
          )
        }
      }

      item {
        CloudDriveAndSyncSection(
          activeDrive = state.activeDrive,
          privateChannelChatId = state.privateChannelChatId,
          privateChannelTitle = state.privateChannelTitle,
          isAuthenticated = state.authState is TdAuthorizationState.Ready,
          syncStatus = state.syncInfo?.status ?: CloudSyncStatus.AWAITING_TDLIB,
          lastSyncMillis = state.syncInfo?.lastSyncMillis ?: 0L,
          onSelectDrive = viewModel::selectDrive,
          onCreateChannel = { showCreateChannelDialog = true },
          onPickChannel = {
            viewModel.loadAvailableChannels()
            showChannelPickerDialog = true
          },
          onTriggerSync = viewModel::triggerSync,
          onNewFolder = { showCreateFolderDialog = true },
        )
      }

      item {
        CloudBreadcrumbsAndFilters(
          breadcrumbs = state.breadcrumbs,
          sortField = state.sortField,
          categoryFilter = state.categoryFilter,
          onSelectFolder = viewModel::openFolder,
          onSelectSort = viewModel::setSort,
          onSelectCategory = viewModel::setCategoryFilter,
        )
      }

      if (state.folders.isEmpty()) {
        item {
          Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            NexDriveStateCard(
              icon = Icons.Outlined.CloudQueue,
              title = stringResource(R.string.cloud_folders_title),
              description = stringResource(R.string.cloud_empty_folders),
              actionLabel = stringResource(R.string.cloud_new_folder),
              onAction = { showCreateFolderDialog = true },
            )
          }
        }
      } else {
        items(state.folders, key = { it.id }) { folder ->
          NexDriveCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            onClick = { viewModel.openFolder(folder.id) },
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(folder.colorHex).copy(alpha = 0.16f),
                modifier = Modifier.size(42.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = resolveCloudFolderIcon(folder.iconKey),
                    contentDescription = null,
                    tint = Color(folder.colorHex),
                  )
                }
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = folder.name,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = stringResource(R.string.items_count, folder.itemCount),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(onClick = { folderToRename = folder }) {
                Icon(
                  imageVector = Icons.Outlined.DriveFileRenameOutline,
                  contentDescription = stringResource(R.string.files_action_rename),
                  modifier = Modifier.size(20.dp),
                )
              }
              IconButton(onClick = { folderToDelete = folder }) {
                Icon(
                  imageVector = Icons.Outlined.DeleteOutline,
                  contentDescription = stringResource(R.string.files_action_delete),
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }

      item {
        Text(
          text = stringResource(R.string.cloud_files_section_title),
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(horizontal = 20.dp),
        )
      }

      if (state.files.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {
            Text(
              text = stringResource(R.string.cloud_files_empty),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      } else {
        items(state.files, key = { it.id }) { file ->
          NexDriveCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(42.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = iconForFile(isDirectory = false, category = file.category),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(text = file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                  text = "${ByteFormatter.format(file.sizeBytes)} · ${ByteFormatter.formatTimestamp(file.updatedAtMillis)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = { viewModel.downloadCloudFile(file, downloadStartedTemplate) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("cloud_download_${file.id}"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.CloudDownload,
                  contentDescription = stringResource(R.string.cloud_file_download_cd),
                )
              }
              IconButton(
                onClick = { viewModel.deleteCloudFile(file.id) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(
                  imageVector = Icons.Outlined.DeleteOutline,
                  contentDescription = stringResource(R.string.files_action_delete),
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }

      if (state.transfers.isNotEmpty()) {
        item {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.cloud_transfers_title),
              style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = viewModel::clearFinishedTransfers) {
              Text(stringResource(R.string.transfer_clear_done))
            }
          }
        }
        items(state.transfers, key = { it.id }) { task ->
          NexDriveCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector =
                    if (task.direction == TransferDirection.UPLOAD) Icons.Outlined.CloudUpload
                    else Icons.Outlined.CloudDownload,
                  contentDescription = null,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(text = task.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  val statusText = transferStatusLabel(task.status)
                  Text(
                    text = task.failureReason ?: "$statusText · ${ByteFormatter.format(task.transferredBytes)} / ${ByteFormatter.format(task.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.status == TransferStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                when (task.status) {
                  TransferStatus.QUEUED,
                  TransferStatus.RUNNING -> {
                    IconButton(onClick = { viewModel.pauseTransfer(task.id) }) {
                      Icon(Icons.Outlined.Pause, contentDescription = stringResource(R.string.transfer_pause))
                    }
                    IconButton(onClick = { viewModel.cancelTransfer(task.id) }) {
                      Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.transfer_cancel))
                    }
                  }
                  TransferStatus.PAUSED -> {
                    IconButton(onClick = { viewModel.resumeTransfer(task.id) }) {
                      Icon(Icons.Outlined.PlayArrow, contentDescription = stringResource(R.string.transfer_resume))
                    }
                    IconButton(onClick = { viewModel.cancelTransfer(task.id) }) {
                      Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.transfer_cancel))
                    }
                  }
                  TransferStatus.FAILED,
                  TransferStatus.CANCELLED -> {
                    IconButton(onClick = { viewModel.retryTransfer(task.id) }) {
                      Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.transfer_retry))
                    }
                    IconButton(onClick = { viewModel.dismissTransfer(task.id) }) {
                      Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.cloud_transfer_dismiss))
                    }
                  }
                  TransferStatus.COMPLETED -> {
                    TextButton(onClick = { viewModel.dismissTransfer(task.id) }) {
                      Text(stringResource(R.string.cloud_transfer_dismiss))
                    }
                  }
                }
              }
              LinearProgressIndicator(
                progress = { task.progressFraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CloudUploadActionBar(
  isUploading: Boolean,
  onUploadMedia: () -> Unit,
  onUploadFiles: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Button(
        onClick = onUploadMedia,
        enabled = !isUploading,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("cloud_upload_media_button"),
      ) {
        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.cloud_upload_photos_videos), maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      OutlinedButton(
        onClick = onUploadFiles,
        enabled = !isUploading,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("cloud_upload_files_button"),
      ) {
        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.cloud_upload_files), maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    if (isUploading) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        LinearProgressIndicator(
          modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(99.dp)),
          strokeCap = StrokeCap.Round,
        )
        Text(
          text = stringResource(R.string.cloud_uploading_progress),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun CloudDriveAndSyncSection(
  activeDrive: TdLogicalDriveType,
  privateChannelChatId: Long,
  privateChannelTitle: String,
  isAuthenticated: Boolean,
  syncStatus: CloudSyncStatus,
  lastSyncMillis: Long,
  onSelectDrive: (TdLogicalDriveType) -> Unit,
  onCreateChannel: () -> Unit,
  onPickChannel: () -> Unit,
  onTriggerSync: () -> Unit,
  onNewFolder: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = stringResource(R.string.cloud_folders_title), style = MaterialTheme.typography.titleLarge)
        val statusText =
          when (syncStatus) {
            CloudSyncStatus.AWAITING_TDLIB -> stringResource(R.string.cloud_sync_awaiting_tdlib)
            CloudSyncStatus.ERROR -> stringResource(R.string.cloud_sync_error)
            CloudSyncStatus.IDLE,
            CloudSyncStatus.SYNCING,
            CloudSyncStatus.CONFLICT -> stringResource(R.string.cloud_sync_idle)
          }
        val dateText =
          if (lastSyncMillis > 0L) {
            stringResource(
              R.string.cloud_sync_last,
              SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastSyncMillis)),
            )
          } else {
            stringResource(R.string.cloud_sync_never)
          }
        Text(
          text = "$statusText · $dateText",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(onClick = onTriggerSync, modifier = Modifier.testTag("cloud_sync_button")) {
          Icon(Icons.Outlined.CloudSync, contentDescription = stringResource(R.string.cloud_sync_now))
        }
        IconButton(onClick = onNewFolder, modifier = Modifier.testTag("cloud_new_folder_button")) {
          Icon(Icons.Outlined.CreateNewFolder, contentDescription = stringResource(R.string.cloud_new_folder))
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      FilterChip(
        selected = activeDrive == TdLogicalDriveType.SAVED_MESSAGES,
        onClick = { onSelectDrive(TdLogicalDriveType.SAVED_MESSAGES) },
        label = { Text(stringResource(R.string.cloud_drive_saved_messages)) },
        modifier = Modifier.testTag("cloud_drive_saved"),
      )
      FilterChip(
        selected = activeDrive == TdLogicalDriveType.PRIVATE_CHANNEL,
        onClick = { onSelectDrive(TdLogicalDriveType.PRIVATE_CHANNEL) },
        label = { Text(stringResource(R.string.cloud_drive_private_channel)) },
        modifier = Modifier.testTag("cloud_drive_channel"),
      )
    }

    // Active Telegram destination indicator + channel actions
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector =
              if (activeDrive == TdLogicalDriveType.SAVED_MESSAGES) Icons.Outlined.BookmarkBorder
              else Icons.Outlined.Forum,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          val destText =
            when {
              activeDrive == TdLogicalDriveType.SAVED_MESSAGES ->
                stringResource(R.string.cloud_dest_saved_messages_info)
              privateChannelChatId != 0L ->
                stringResource(R.string.cloud_dest_channel_linked_info, privateChannelTitle.ifBlank { "#$privateChannelChatId" })
              else ->
                stringResource(R.string.cloud_dest_channel_none_info)
            }
          Text(
            text = destText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        if (activeDrive == TdLogicalDriveType.PRIVATE_CHANNEL && isAuthenticated) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onCreateChannel,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("cloud_create_channel_btn"),
            ) {
              Icon(Icons.Outlined.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(text = stringResource(R.string.cloud_channel_create_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = onPickChannel,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("cloud_pick_channel_btn"),
            ) {
              Icon(Icons.Outlined.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(text = stringResource(R.string.cloud_channel_select_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CloudBreadcrumbsAndFilters(
  breadcrumbs: List<CloudFolderNode>,
  sortField: SortField,
  categoryFilter: FileCategory?,
  onSelectFolder: (String?) -> Unit,
  onSelectSort: (SortField) -> Unit,
  onSelectCategory: (FileCategory?) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (breadcrumbs.isNotEmpty()) {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        item(key = "cloud_crumb_root") {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.clickable { onSelectFolder(null) },
          ) {
            Text(
              text = stringResource(R.string.cloud_root_breadcrumb),
              style = MaterialTheme.typography.labelMedium,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
        items(breadcrumbs, key = { it.id }) { crumb ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.clickable { onSelectFolder(crumb.id) },
          ) {
            Text(
              text = crumb.name,
              style = MaterialTheme.typography.labelMedium,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 20.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item(key = "cloud_filter_all") {
        FilterChip(
          selected = categoryFilter == null,
          onClick = { onSelectCategory(null) },
          label = { Text(stringResource(R.string.files_filter_all)) },
        )
      }
      item(key = "cloud_filter_docs") {
        FilterChip(
          selected = categoryFilter == FileCategory.DOCUMENTS,
          onClick = { onSelectCategory(if (categoryFilter == FileCategory.DOCUMENTS) null else FileCategory.DOCUMENTS) },
          label = { Text(stringResource(R.string.cat_documents)) },
        )
      }
      item(key = "cloud_filter_images") {
        FilterChip(
          selected = categoryFilter == FileCategory.IMAGES,
          onClick = { onSelectCategory(if (categoryFilter == FileCategory.IMAGES) null else FileCategory.IMAGES) },
          label = { Text(stringResource(R.string.cat_images)) },
        )
      }
      item(key = "cloud_sort_name") {
        FilterChip(
          selected = sortField == SortField.NAME,
          onClick = { onSelectSort(SortField.NAME) },
          label = { Text(stringResource(R.string.files_sort_name)) },
        )
      }
      item(key = "cloud_sort_date") {
        FilterChip(
          selected = sortField == SortField.DATE,
          onClick = { onSelectSort(SortField.DATE) },
          label = { Text(stringResource(R.string.files_sort_date)) },
        )
      }
    }
  }
}

@Composable
private fun transferStatusLabel(status: TransferStatus): String =
  when (status) {
    TransferStatus.QUEUED -> stringResource(R.string.transfer_status_queued)
    TransferStatus.RUNNING -> stringResource(R.string.transfer_status_running)
    TransferStatus.PAUSED -> stringResource(R.string.transfer_status_paused)
    TransferStatus.COMPLETED -> stringResource(R.string.transfer_status_completed)
    TransferStatus.FAILED -> stringResource(R.string.transfer_status_failed)
    TransferStatus.CANCELLED -> stringResource(R.string.transfer_status_cancelled)
  }
