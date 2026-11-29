package com.example.feature.cloud

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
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
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.AudioPlayerSheet
import com.example.core.designsystem.FilePreviewDialog
import com.example.core.designsystem.NexDriveCard
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.iconForFile
import com.example.domain.CloudFileItem
import com.example.domain.CloudFolderNode
import com.example.domain.CloudSyncStatus
import com.example.domain.FileCategory
import com.example.domain.TransferDirection
import com.example.domain.TransferStatus
import com.example.domain.ViewLayoutMode
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import java.io.File

@Composable
fun CloudScreen(
  viewModel: CloudViewModel,
  onNavigateSettings: () -> Unit,
  bottomContentPadding: PaddingValues,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  var showCreateFolderDialog by remember { mutableStateOf(false) }
  var showCreateChannelDialog by remember { mutableStateOf(false) }
  var showConversationPickerSheet by remember { mutableStateOf(false) }
  var showSortSheet by remember { mutableStateOf(false) }
  var showUploadSheet by remember { mutableStateOf(false) }
  var showCloudGallery by remember { mutableStateOf(false) }
  var showSearchBar by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showSignOutConfirmDialog by remember { mutableStateOf(false) }
  var folderToRename by remember { mutableStateOf<CloudFolderNode?>(null) }
  var folderToDelete by remember { mutableStateOf<CloudFolderNode?>(null) }
  var selectedCloudFile by remember { mutableStateOf<CloudFileItem?>(null) }

  val uploadQueuedTemplate = stringResource(R.string.cloud_upload_queued_count)
  val downloadStartedTemplate = stringResource(R.string.cloud_download_started)
  val channelCreatedTemplate = stringResource(R.string.cloud_channel_created_msg)
  val conversationLinkedTemplate = stringResource(R.string.cloud_conversation_linked_msg)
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

  val showDriveContent = state.authState is TdAuthorizationState.Ready

  val activeConversationTitle =
    when {
      state.activeDrive == TdLogicalDriveType.PRIVATE_CHANNEL && state.privateChannelChatId != 0L ->
        state.privateChannelTitle.ifBlank { "#${state.privateChannelChatId}" }
      else -> stringResource(R.string.cloud_drive_saved_messages)
    }

  val connectionLabel =
    when {
      state.authState is TdAuthorizationState.Ready -> {
        val readyAuth = state.authState as TdAuthorizationState.Ready
        val accountLabel = readyAuth.displayName.ifBlank { activeConversationTitle }
        when (state.connectionState) {
          TdConnectionState.READY,
          TdConnectionState.UPDATING -> "$accountLabel · $activeConversationTitle"
          TdConnectionState.CONNECTING,
          TdConnectionState.CONNECTING_TO_PROXY,
          TdConnectionState.WAITING_FOR_NETWORK -> stringResource(R.string.cloud_status_connecting)
          TdConnectionState.DISCONNECTED -> stringResource(R.string.cloud_status_disconnected)
        }
      }
      state.authState is TdAuthorizationState.CheckingNativeLibrary || state.isSubmittingAuth ->
        stringResource(R.string.cloud_status_connecting)
      else -> stringResource(R.string.cloud_status_disconnected)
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

  if (showConversationPickerSheet) {
    LinkConversationBottomSheet(
      conversations = state.availableConversations,
      activeDrive = state.activeDrive,
      selectedChatId = state.privateChannelChatId,
      isLoading = state.isLoadingChannels,
      onSelectConversation = { chat ->
        showConversationPickerSheet = false
        viewModel.selectConversation(chat, conversationLinkedTemplate)
      },
      onCreateChannel = {
        showConversationPickerSheet = false
        showCreateChannelDialog = true
      },
      onRefresh = viewModel::loadAvailableConversations,
      onDismiss = { showConversationPickerSheet = false },
    )
  }

  if (showSortSheet) {
    SortByBottomSheet(
      currentField = state.sortField,
      currentDirection = state.sortDirection,
      onSelectSort = { field ->
        viewModel.setSort(field)
        showSortSheet = false
      },
      onDismiss = { showSortSheet = false },
    )
  }

  if (showUploadSheet) {
    UploadSourceBottomSheet(
      isUploading = state.isUploading,
      destinationLabel =
        if (state.activeDrive == TdLogicalDriveType.SAVED_MESSAGES) {
          stringResource(R.string.cloud_dest_saved_messages_info)
        } else {
          stringResource(R.string.cloud_dest_channel_linked_info, activeConversationTitle)
        },
      onPickMedia = {
        mediaPickerLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
        )
      },
      onPickFiles = { documentPickerLauncher.launch(arrayOf("*/*")) },
      onDismiss = { showUploadSheet = false },
    )
  }

  if (showCloudGallery) {
    CloudGalleryDialog(
      files = state.files,
      thumbnailPaths = state.thumbnailPaths,
      onSelectFile = { file ->
        showCloudGallery = false
        selectedCloudFile = file
      },
      onDismiss = { showCloudGallery = false },
    )
  }

  selectedCloudFile?.let { file ->
    CloudFileDetailsSheet(
      file = file,
      thumbnailFile = state.thumbnailPaths[file.id]?.let { File(it) } ?: viewModel.getThumbnailFile(file),
      localDownloadedFile = viewModel.findLocalDownloadedCopy(file),
      onDownload = { viewModel.downloadCloudFile(file, downloadStartedTemplate) },
      onOpenLocal = { viewModel.openDownloadedPreview(file) },
      onToggleFavorite = { viewModel.toggleCloudFavorite(file) },
      onDelete = { viewModel.deleteCloudFile(file.id) },
      onDismiss = { selectedCloudFile = null },
    )
  }

  state.previewState?.let { preview ->
    if (preview.file.category == FileCategory.AUDIO) {
      AudioPlayerSheet(
        initialTrack = preview.file,
        onDismiss = viewModel::dismissPreview,
      )
    } else {
      FilePreviewDialog(
        file = preview.file,
        textContent = preview.textContent,
        isLoadingText = preview.isLoadingText,
        onDismiss = viewModel::dismissPreview,
      )
    }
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

  Column(modifier = Modifier.fillMaxSize()) {
    CloudTelefyHeader(
      title = stringResource(R.string.cloud_nav_title),
      subtitle = connectionLabel,
      isConnected = showDriveContent,
      viewMode = state.viewMode,
      showOverflowMenu = showOverflowMenu,
      onToggleSearch = {
        showSearchBar = !showSearchBar
        if (!showSearchBar) viewModel.updateSearchQuery("")
      },
      onOpenGallery = { showCloudGallery = true },
      onOpenSort = { showSortSheet = true },
      onToggleViewMode = viewModel::toggleViewMode,
      onToggleOverflow = { showOverflowMenu = !showOverflowMenu },
      onSyncNow = {
        showOverflowMenu = false
        viewModel.triggerSync()
      },
      onLinkConversation = {
        showOverflowMenu = false
        viewModel.loadAvailableConversations()
        showConversationPickerSheet = true
      },
      onCreateChannel = {
        showOverflowMenu = false
        showCreateChannelDialog = true
      },
      onOpenSettings = {
        showOverflowMenu = false
        onNavigateSettings()
      },
      onSignOut = {
        showOverflowMenu = false
        showSignOutConfirmDialog = true
      },
    )

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(top = 4.dp, bottom = bottomContentPadding.calculateBottomPadding() + 20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      state.feedbackMessage?.let { msg ->
        val isBannerError = state.isFeedbackError
        item(key = "cloud_feedback_banner", contentType = "banner") {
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

      if (!showDriveContent) {
        if (state.stage == CloudViewStage.AUTH_FLOW) {
          item(key = "cloud_auth_flow", contentType = "auth") {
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
          item(key = "cloud_onboarding", contentType = "onboarding") {
            TelegramOnboardingView(
              onConnectClick = viewModel::startConnectFlow,
            )
          }
        }
      }

      if (showDriveContent) {
        if (showSearchBar) {
          item(key = "cloud_search_bar", contentType = "search_bar") {
            OutlinedTextField(
              value = state.searchQuery,
              onValueChange = viewModel::updateSearchQuery,
              placeholder = { Text(stringResource(R.string.cloud_search_hint)) },
              leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
              trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                  IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.search_clear))
                  }
                }
              },
              singleLine = true,
              shape = RoundedCornerShape(18.dp),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("cloud_search_input"),
            )
          }
        }

        // Primary Telefy CTA Bar: Black Upload Pill + White New Folder Pill
        item(key = "cloud_primary_actions", contentType = "actions") {
          CloudPrimaryActionsRow(
            isUploading = state.isUploading,
            onUploadClick = { showUploadSheet = true },
            onNewFolderClick = { showCreateFolderDialog = true },
          )
        }

        // Active Destination Pill + Sync Trigger
        item(key = "cloud_dest_strip", contentType = "dest_strip") {
          CloudDestinationStrip(
            activeDrive = state.activeDrive,
            activeConversationTitle = activeConversationTitle,
            syncStatus = state.syncInfo?.status ?: CloudSyncStatus.IDLE,
            lastSyncMillis = state.syncInfo?.lastSyncMillis ?: 0L,
            onLinkConversation = {
              viewModel.loadAvailableConversations()
              showConversationPickerSheet = true
            },
            onTriggerSync = viewModel::triggerSync,
          )
        }

        // Breadcrumbs + Category Pills
        item(key = "cloud_pills", contentType = "pills") {
          CloudBreadcrumbsAndCategoryPills(
            breadcrumbs = state.breadcrumbs,
            categoryFilter = state.categoryFilter,
            onSelectFolder = viewModel::openFolder,
            onSelectCategory = viewModel::setCategoryFilter,
          )
        }

        // Folders List
        if (state.folders.isNotEmpty()) {
          items(
            items = state.folders,
            key = { it.id },
            contentType = { "cloud_folder" },
          ) { folder ->
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 20.dp)
                  .clip(RoundedCornerShape(18.dp))
                .clickable { viewModel.openFolder(folder.id) },
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(folder.colorHex).copy(alpha = 0.14f),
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

      // Section Header: Files (N)
      item(key = "cloud_files_header", contentType = "section_header") {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.cloud_files_count_title, state.files.size),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          )
          if (state.folders.isEmpty()) {
            TextButton(onClick = { showCloudGallery = true }) {
              Text(stringResource(R.string.cloud_gallery_title))
            }
          }
        }
      }

      if (state.files.isEmpty()) {
        item(key = "cloud_files_empty", contentType = "empty_state") {
          Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            NexDriveStateCard(
              icon = Icons.Outlined.CloudQueue,
              title = stringResource(R.string.cloud_files_section_title),
              description = stringResource(R.string.cloud_files_empty),
              actionLabel = stringResource(R.string.cloud_upload_cta),
              onAction = { showUploadSheet = true },
            )
          }
        }
      } else if (state.viewMode == ViewLayoutMode.GRID) {
        val rows = state.files.chunked(3)
        items(
          items = rows,
          key = { row -> row.joinToString("_") { it.id } },
          contentType = { "cloud_grid_row" },
        ) { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            rowItems.forEach { file ->
              CloudGridFileCard(
                file = file,
                thumbnailPath = state.thumbnailPaths[file.id],
                onClick = { selectedCloudFile = file },
                modifier = Modifier.weight(1f),
              )
            }
            repeat((3 - rowItems.size).coerceAtLeast(0)) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      } else {
        items(
          items = state.files,
          key = { it.id },
          contentType = { "cloud_list_item" },
        ) { file ->
          CloudListFileCard(
            file = file,
            thumbnailPath = state.thumbnailPaths[file.id],
            onClick = { selectedCloudFile = file },
            onDownload = { viewModel.downloadCloudFile(file, downloadStartedTemplate) },
          )
        }
      }

      if (state.transfers.isNotEmpty()) {
        item(key = "cloud_transfers_header", contentType = "section_header") {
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
        items(
          items = state.transfers,
          key = { it.id },
          contentType = { "transfer_task" },
        ) { task ->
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
}

@Composable
private fun CloudTelefyHeader(
  title: String,
  subtitle: String,
  isConnected: Boolean,
  viewMode: ViewLayoutMode,
  showOverflowMenu: Boolean,
  onToggleSearch: () -> Unit,
  onOpenGallery: () -> Unit,
  onOpenSort: () -> Unit,
  onToggleViewMode: () -> Unit,
  onToggleOverflow: () -> Unit,
  onSyncNow: () -> Unit,
  onLinkConversation: () -> Unit,
  onCreateChannel: () -> Unit,
  onOpenSettings: () -> Unit,
  onSignOut: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (isConnected) {
          Box(
            modifier =
              Modifier.size(8.dp)
                .clip(CircleShape)
                .background(Color(0xFF16A34A)),
          )
          Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (isConnected) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularHeaderIconButton(
          onClick = onToggleSearch,
          icon = Icons.Outlined.Search,
          contentDescription = stringResource(R.string.search_title),
          testTag = "cloud_search_toggle",
        )
        CircularHeaderIconButton(
          onClick = onOpenGallery,
          icon = Icons.Outlined.PhotoLibrary,
          contentDescription = stringResource(R.string.cloud_gallery_title),
          testTag = "cloud_gallery_button",
        )
        CircularHeaderIconButton(
          onClick = onOpenSort,
          icon = Icons.AutoMirrored.Outlined.Sort,
          contentDescription = stringResource(R.string.sort_by_title),
          testTag = "cloud_sort_button",
        )
        CircularHeaderIconButton(
          onClick = onToggleViewMode,
          icon =
            if (viewMode == ViewLayoutMode.GRID) Icons.Outlined.ViewList
            else Icons.Outlined.GridView,
          contentDescription =
            stringResource(
              if (viewMode == ViewLayoutMode.GRID) R.string.files_toggle_list
              else R.string.files_toggle_grid,
            ),
          testTag = "cloud_view_toggle",
        )
        Box {
          CircularHeaderIconButton(
            onClick = onToggleOverflow,
            icon = Icons.Outlined.MoreVert,
            contentDescription = stringResource(R.string.files_more_actions),
            testTag = "cloud_more_button",
          )
          DropdownMenu(
            expanded = showOverflowMenu,
            onDismissRequest = onToggleOverflow,
          ) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.cloud_sync_now)) },
              leadingIcon = { Icon(Icons.Outlined.CloudSync, contentDescription = null) },
              onClick = onSyncNow,
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.cloud_link_conversation)) },
              leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null) },
              onClick = onLinkConversation,
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.cloud_channel_create_title)) },
              leadingIcon = { Icon(Icons.Outlined.Forum, contentDescription = null) },
              onClick = onCreateChannel,
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.nav_settings)) },
              leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
              onClick = onOpenSettings,
            )
            DropdownMenuItem(
              text = {
                Text(
                  text = stringResource(R.string.cloud_disconnect_telegram),
                  color = MaterialTheme.colorScheme.error,
                )
              },
              leadingIcon = {
                Icon(
                  Icons.Outlined.Logout,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                )
              },
              onClick = onSignOut,
            )
          }
        }
      }
    } else {
      CircularHeaderIconButton(
        onClick = onOpenSettings,
        icon = Icons.Outlined.Settings,
        contentDescription = stringResource(R.string.cd_settings),
        testTag = "open_settings_button",
      )
    }
  }
}

@Composable
private fun CircularHeaderIconButton(
  onClick: () -> Unit,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  testTag: String,
) {
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    IconButton(
      onClick = onClick,
      modifier = Modifier.size(40.dp).minimumInteractiveComponentSize().testTag(testTag),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
private fun CloudPrimaryActionsRow(
  isUploading: Boolean,
  onUploadClick: () -> Unit,
  onNewFolderClick: () -> Unit,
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
        onClick = onUploadClick,
        enabled = !isUploading,
        shape = RoundedCornerShape(99.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        modifier =
          Modifier.weight(1f)
            .height(48.dp)
            .minimumInteractiveComponentSize()
            .testTag("cloud_upload_media_button"),
      ) {
        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.cloud_upload_cta),
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        )
      }
      OutlinedButton(
        onClick = onNewFolderClick,
        shape = RoundedCornerShape(99.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier =
          Modifier.weight(1f)
            .height(48.dp)
            .minimumInteractiveComponentSize()
            .testTag("cloud_new_folder_button"),
      ) {
        Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.cloud_new_folder),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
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
private fun CloudDestinationStrip(
  activeDrive: TdLogicalDriveType,
  activeConversationTitle: String,
  syncStatus: CloudSyncStatus,
  lastSyncMillis: Long,
  onLinkConversation: () -> Unit,
  onTriggerSync: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector =
          if (activeDrive == TdLogicalDriveType.SAVED_MESSAGES) Icons.Outlined.BookmarkBorder
          else Icons.Outlined.Forum,
        contentDescription = null,
        tint = Color(0xFF2563EB),
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f).clickable(onClick = onLinkConversation)) {
        Text(
          text = activeConversationTitle,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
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
              ByteFormatter.formatTime(lastSyncMillis),
            )
          } else {
            stringResource(R.string.cloud_sync_never)
          }
        Text(
          text = "$statusText · $dateText",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      TextButton(
        onClick = onLinkConversation,
        modifier = Modifier.testTag("cloud_pick_channel_btn"),
      ) {
        Text(stringResource(R.string.cloud_link_conversation), maxLines = 1)
      }
      IconButton(
        onClick = onTriggerSync,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("cloud_sync_button"),
      ) {
        Icon(Icons.Outlined.CloudSync, contentDescription = stringResource(R.string.cloud_sync_now))
      }
    }
  }
}

@Composable
private fun CloudBreadcrumbsAndCategoryPills(
  breadcrumbs: List<CloudFolderNode>,
  categoryFilter: FileCategory?,
  onSelectFolder: (String?) -> Unit,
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
      item(key = "cloud_filter_images") {
        FilterChip(
          selected = categoryFilter == FileCategory.IMAGES,
          onClick = { onSelectCategory(if (categoryFilter == FileCategory.IMAGES) null else FileCategory.IMAGES) },
          label = { Text(stringResource(R.string.cat_images)) },
        )
      }
      item(key = "cloud_filter_videos") {
        FilterChip(
          selected = categoryFilter == FileCategory.VIDEOS,
          onClick = { onSelectCategory(if (categoryFilter == FileCategory.VIDEOS) null else FileCategory.VIDEOS) },
          label = { Text(stringResource(R.string.cat_videos)) },
        )
      }
      item(key = "cloud_filter_docs") {
        FilterChip(
          selected = categoryFilter == FileCategory.DOCUMENTS,
          onClick = { onSelectCategory(if (categoryFilter == FileCategory.DOCUMENTS) null else FileCategory.DOCUMENTS) },
          label = { Text(stringResource(R.string.cat_documents)) },
        )
      }
      item(key = "cloud_filter_audio") {
        FilterChip(
          selected = categoryFilter == FileCategory.AUDIO,
          onClick = { onSelectCategory(if (categoryFilter == FileCategory.AUDIO) null else FileCategory.AUDIO) },
          label = { Text(stringResource(R.string.cat_audio)) },
        )
      }
    }
  }
}

@Composable
private fun CloudGridFileCard(
  file: CloudFileItem,
  thumbnailPath: String?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .padding(2.dp)
        .testTag("cloud_grid_item_${file.id}"),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .aspectRatio(1f)
          .clip(RoundedCornerShape(16.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center,
    ) {
      if (thumbnailPath != null) {
        val request =
          remember(thumbnailPath) {
            ImageRequest.Builder(context)
              .data(File(thumbnailPath))
              .size(256)
              .crossfade(false)
              .build()
          }
        AsyncImage(
          model = request,
          contentDescription = file.name,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize(),
        )
      } else {
        Icon(
          imageVector = iconForFile(isDirectory = false, category = file.category),
          contentDescription = file.name,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(30.dp),
        )
      }
      if (file.isFavorite) {
        Box(
          modifier =
            Modifier.align(Alignment.TopEnd)
              .padding(6.dp)
              .size(22.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.55f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = Color(0xFFFBBF24),
            modifier = Modifier.size(14.dp),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = file.name,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = ByteFormatter.format(file.sizeBytes),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun CloudListFileCard(
  file: CloudFileItem,
  thumbnailPath: String?,
  onClick: () -> Unit,
  onDownload: () -> Unit,
) {
  val context = LocalContext.current
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = 20.dp)
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        if (thumbnailPath != null) {
          val request =
            remember(thumbnailPath) {
              ImageRequest.Builder(context)
                .data(File(thumbnailPath))
                .size(128)
                .crossfade(false)
                .build()
            }
          AsyncImage(
            model = request,
            contentDescription = file.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
          )
        } else {
          Icon(
            imageVector = iconForFile(isDirectory = false, category = file.category),
            contentDescription = file.name,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = file.name,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${ByteFormatter.format(file.sizeBytes)} · ${ByteFormatter.formatTimestamp(file.updatedAtMillis)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(
        onClick = onDownload,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("cloud_download_${file.id}"),
      ) {
        Icon(
          imageVector = Icons.Outlined.CloudDownload,
          contentDescription = stringResource(R.string.cloud_file_download_cd),
        )
      }
      IconButton(
        onClick = onClick,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.Outlined.MoreVert,
          contentDescription = stringResource(R.string.cloud_view_details),
          modifier = Modifier.size(20.dp),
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
