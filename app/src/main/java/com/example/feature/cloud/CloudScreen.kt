package com.example.feature.cloud

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.NexDriveCard
import com.example.core.designsystem.NexDriveLoadingState
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.NexDriveTopHeader
import com.example.domain.CloudFolderNode
import com.example.domain.CloudSyncStatus
import com.example.domain.FileCategory
import com.example.domain.SortField
import com.example.domain.TransferDirection
import com.example.domain.TransferStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdCredentialSource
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

  var apiIdInput by rememberSaveable { mutableStateOf("") }
  var apiHashInput by rememberSaveable { mutableStateOf("") }
  var phoneInput by rememberSaveable { mutableStateOf("") }
  var codeInput by rememberSaveable { mutableStateOf("") }
  var passwordInput by rememberSaveable { mutableStateOf("") }

  var showCreateFolderDialog by remember { mutableStateOf(false) }
  var folderToRename by remember { mutableStateOf<CloudFolderNode?>(null) }
  var folderToDelete by remember { mutableStateOf<CloudFolderNode?>(null) }
  var showTdLibGuide by remember { mutableStateOf(false) }

  BackHandler(enabled = state.currentFolderId != null) {
    viewModel.navigateUpFolder()
  }

  val connectionLabel =
    when (state.connectionState) {
      TdConnectionState.READY -> stringResource(R.string.cloud_status_ready)
      TdConnectionState.CONNECTING,
      TdConnectionState.CONNECTING_TO_PROXY,
      TdConnectionState.UPDATING -> stringResource(R.string.cloud_status_connecting)
      TdConnectionState.DISCONNECTED,
      TdConnectionState.WAITING_FOR_NETWORK -> stringResource(R.string.cloud_status_disconnected)
    }

  val folderCreatedTemplate = stringResource(R.string.cloud_folder_created)
  val folderRenamedTemplate = stringResource(R.string.cloud_folder_renamed)
  val folderDeletedMessage = stringResource(R.string.cloud_folder_deleted)

  if (showCreateFolderDialog) {
    CreateCloudFolderDialog(
      onDismiss = { showCreateFolderDialog = false },
      onCreate = { name, colorHex, iconKey ->
        showCreateFolderDialog = false
        viewModel.createCloudFolder(name, colorHex, iconKey, folderCreatedTemplate)
      },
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

  if (showTdLibGuide) {
    TdLibSetupGuideDialog(
      diagnostics = state.diagnostics,
      onDismiss = { showTdLibGuide = false },
    )
  }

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
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = msg,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = viewModel::clearFeedback) {
              Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cloud_close), modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }

    when (state.stage) {
      CloudViewStage.ONBOARDING -> {
        item {
          TelegramOnboardingView(
            credentialSource = state.credentialSource,
            onConnectClick = viewModel::startConnectFlow,
            onConfigureApiClick = viewModel::openApiConfig,
            onOpenGuideClick = { showTdLibGuide = true },
          )
        }
      }

      CloudViewStage.AUTH_FLOW -> {
        if (state.authState !is TdAuthorizationState.Ready) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TextButton(onClick = viewModel::backToOnboarding) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.cloud_back_to_intro))
              }
              Row {
                TextButton(onClick = { showTdLibGuide = true }) {
                  Icon(Icons.Outlined.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("TDLib")
                }
                TextButton(onClick = viewModel::openApiConfig) {
                  Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("API")
                }
              }
            }
          }
        }

        item {
          Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (val auth = state.authState) {
              TdAuthorizationState.CheckingNativeLibrary -> NexDriveLoadingState()

              is TdAuthorizationState.MissingNativeBinary -> {
                NexDriveStateCard(
                  icon = Icons.Outlined.CloudOff,
                  title = stringResource(R.string.cloud_native_missing_title),
                  description =
                    "${stringResource(R.string.cloud_native_missing_desc)}\n\n" +
                      stringResource(
                        R.string.cloud_native_abis,
                        auth.supportedAbis.joinToString(", ").ifBlank { "arm64-v8a, armeabi-v7a" },
                      ),
                  actionLabel = stringResource(R.string.cloud_tdlib_guide_btn),
                  onAction = { showTdLibGuide = true },
                )
              }

              TdAuthorizationState.WaitingCredentials -> {
                NexDriveStateCard(
                  icon = Icons.Outlined.Key,
                  title = stringResource(R.string.cloud_creds_title),
                  description = stringResource(R.string.cloud_creds_desc),
                  actionLabel = stringResource(R.string.cloud_configure_api_btn),
                  onAction = viewModel::openApiConfig,
                )
              }

              is TdAuthorizationState.WaitingPhoneNumber -> {
                NexDriveCard(modifier = Modifier.fillMaxWidth()) {
                  Text(text = stringResource(R.string.cloud_auth_phone_title), style = MaterialTheme.typography.titleLarge)
                  Spacer(modifier = Modifier.height(10.dp))
                  OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text(stringResource(R.string.cloud_phone_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("cloud_phone_input"),
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  Button(
                    onClick = { viewModel.submitPhone(phoneInput) },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cloud_send_code_button"),
                  ) {
                    Text(stringResource(R.string.cloud_send_code))
                  }
                }
              }

              is TdAuthorizationState.WaitingCode -> {
                NexDriveCard(modifier = Modifier.fillMaxWidth()) {
                  Text(text = auth.phoneNumberMasked, style = MaterialTheme.typography.titleMedium)
                  Spacer(modifier = Modifier.height(8.dp))
                  OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text(stringResource(R.string.cloud_code_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("cloud_code_input"),
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  Button(
                    onClick = { viewModel.submitCode(codeInput) },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                  ) {
                    Text(stringResource(R.string.cloud_verify_code))
                  }
                }
              }

              is TdAuthorizationState.WaitingPassword -> {
                NexDriveCard(modifier = Modifier.fillMaxWidth()) {
                  OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text(stringResource(R.string.cloud_password_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("cloud_password_input"),
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  Button(
                    onClick = { viewModel.submitPassword(passwordInput) },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                  ) {
                    Text(stringResource(R.string.cloud_verify_password))
                  }
                }
              }

              is TdAuthorizationState.Ready -> {
                NexDriveCard(modifier = Modifier.fillMaxWidth()) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Outlined.VerifiedUser, contentDescription = null)
                      Spacer(modifier = Modifier.width(10.dp))
                      Column {
                        Text(text = auth.displayName, style = MaterialTheme.typography.titleLarge)
                        Text(
                          text = auth.phoneMasked,
                          style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                    OutlinedButton(onClick = viewModel::logout, modifier = Modifier.minimumInteractiveComponentSize()) {
                      Text(stringResource(R.string.cloud_logout))
                    }
                  }
                }
              }

              is TdAuthorizationState.Error -> {
                NexDriveStateCard(
                  icon = Icons.Outlined.CloudOff,
                  title = stringResource(R.string.cloud_status_disconnected),
                  description = auth.message,
                )
              }

              TdAuthorizationState.LoggingOut,
              TdAuthorizationState.Closed -> NexDriveLoadingState()
            }
          }
        }
      }

      CloudViewStage.API_CONFIG -> {
        item {
          Row(modifier = Modifier.padding(horizontal = 12.dp)) {
            TextButton(onClick = viewModel::backToOnboarding) {
              Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.cloud_back_to_intro))
            }
          }
        }
        item {
          NexDriveCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Spacer(modifier = Modifier.width(10.dp))
              Text(text = stringResource(R.string.cloud_creds_title), style = MaterialTheme.typography.titleLarge)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.cloud_creds_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            val sourceLabelRes =
              when (state.credentialSource) {
                TdCredentialSource.USER_INPUT -> R.string.cloud_cred_source_user
                TdCredentialSource.BUILD_CONFIG_FALLBACK -> R.string.cloud_cred_source_buildconfig
                TdCredentialSource.NONE -> R.string.cloud_cred_source_none
              }
            Text(
              text = stringResource(sourceLabelRes),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.secondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
              value = apiIdInput,
              onValueChange = { apiIdInput = it.filter { ch -> ch.isDigit() } },
              label = { Text(stringResource(R.string.cloud_api_id_label)) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("cloud_api_id_input"),
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
              value = apiHashInput,
              onValueChange = { apiHashInput = it },
              label = { Text(stringResource(R.string.cloud_api_hash_label)) },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("cloud_api_hash_input"),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
              onClick = { viewModel.saveCredentials(apiIdInput, apiHashInput) },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cloud_save_creds_button"),
            ) {
              Text(stringResource(R.string.cloud_save_creds))
            }
          }
        }
      }
    }

    // Security & Encryption Transparency Notice
    item {
      Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
      ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
          Icon(imageVector = Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text = stringResource(R.string.cloud_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Phase 3 Logical Drive Switcher, Folder Index, Sync Bar & Transfer Queue
    if (state.stage == CloudViewStage.AUTH_FLOW || state.folders.isNotEmpty()) {
      item {
        CloudDriveAndSyncSection(
          activeDrive = state.activeDrive,
          syncStatus = state.syncInfo?.status ?: CloudSyncStatus.AWAITING_TDLIB,
          lastSyncMillis = state.syncInfo?.lastSyncMillis ?: 0L,
          onSelectDrive = viewModel::selectDrive,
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
              Icon(Icons.Outlined.InsertDriveFile, contentDescription = null)
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(text = file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                  text = "${ByteFormatter.format(file.sizeBytes)} · ${file.mimeType}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                  Text(
                    text = task.failureReason ?: "${task.status.name} · ${ByteFormatter.format(task.transferredBytes)} / ${ByteFormatter.format(task.totalBytes)}",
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
private fun CloudDriveAndSyncSection(
  activeDrive: TdLogicalDriveType,
  syncStatus: CloudSyncStatus,
  lastSyncMillis: Long,
  onSelectDrive: (TdLogicalDriveType) -> Unit,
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
        item {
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
      item {
        FilterChip(
          selected = categoryFilter == null,
          onClick = { onSelectCategory(null) },
          label = { Text(stringResource(R.string.files_filter_all)) },
        )
      }
      item {
        FilterChip(
          selected = categoryFilter == FileCategory.DOCUMENTS,
          onClick = { onSelectCategory(if (categoryFilter == FileCategory.DOCUMENTS) null else FileCategory.DOCUMENTS) },
          label = { Text(stringResource(R.string.cat_documents)) },
        )
      }
      item {
        FilterChip(
          selected = categoryFilter == FileCategory.IMAGES,
          onClick = { onSelectCategory(if (categoryFilter == FileCategory.IMAGES) null else FileCategory.IMAGES) },
          label = { Text(stringResource(R.string.cat_images)) },
        )
      }
      item {
        FilterChip(
          selected = sortField == SortField.NAME,
          onClick = { onSelectSort(SortField.NAME) },
          label = { Text(stringResource(R.string.files_sort_name)) },
        )
      }
      item {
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
private fun TelegramOnboardingView(
  credentialSource: TdCredentialSource,
  onConnectClick: () -> Unit,
  onConfigureApiClick: () -> Unit,
  onOpenGuideClick: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    Box(
      modifier = Modifier.size(62.dp).clip(CircleShape).background(Color(0xFF3B82F6)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.Send,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(28.dp),
      )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = stringResource(R.string.cloud_hero_title),
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = stringResource(R.string.cloud_hero_subtitle),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      CloudPerkRow(
        icon = Icons.Outlined.Lock,
        title = stringResource(R.string.cloud_perk_private_title),
        description = stringResource(R.string.cloud_perk_private_desc),
      )
      CloudPerkRow(
        icon = Icons.Outlined.Devices,
        title = stringResource(R.string.cloud_perk_everywhere_title),
        description = stringResource(R.string.cloud_perk_everywhere_desc),
      )
      CloudPerkRow(
        icon = Icons.Outlined.CloudQueue,
        title = stringResource(R.string.cloud_perk_storage_title),
        description = stringResource(R.string.cloud_perk_storage_desc),
      )
    }

    Spacer(modifier = Modifier.height(6.dp))

    Button(
      onClick = onConnectClick,
      shape = RoundedCornerShape(99.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
      modifier =
        Modifier.fillMaxWidth()
          .height(54.dp)
          .minimumInteractiveComponentSize()
          .testTag("connect_telegram_button"),
    ) {
      Icon(imageVector = Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(10.dp))
      Text(text = stringResource(R.string.cloud_connect_cta), style = MaterialTheme.typography.titleMedium)
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
      TextButton(onClick = onConfigureApiClick, modifier = Modifier.testTag("open_api_config_button")) {
        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        val suffix = if (credentialSource == TdCredentialSource.NONE) "" else " (${credentialSource.name})"
        Text(text = stringResource(R.string.cloud_configure_api_btn) + suffix)
      }
      TextButton(onClick = onOpenGuideClick, modifier = Modifier.testTag("open_tdlib_guide_button")) {
        Icon(Icons.Outlined.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.cloud_tdlib_guide_btn))
      }
    }
  }
}

@Composable
private fun CloudPerkRow(
  icon: ImageVector,
  title: String,
  description: String,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.size(44.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    Spacer(modifier = Modifier.width(14.dp))
    Column {
      Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
      Text(text = description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
