package com.example.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.FilePreviewDialog
import com.example.core.designsystem.NexDriveCard
import com.example.core.designsystem.NexDriveLoadingState
import com.example.core.designsystem.NexDriveTopHeader
import com.example.ui.theme.JetBrainsMonoFontFamily

private enum class ActiveToolSheet {
  RECYCLE_BIN,
  LARGE_FILES,
  DUPLICATES,
  EMPTY_FOLDERS,
  ARCHIVE_MANAGER,
  SMART_GALLERY,
  AUTO_BACKUP,
  SECURITY_VAULT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
  viewModel: ToolsViewModel,
  onNavigateFiles: () -> Unit,
  onNavigateSettings: () -> Unit,
  bottomContentPadding: PaddingValues,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  var activeSheet by remember { mutableStateOf<ActiveToolSheet?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      NexDriveTopHeader(
        title = stringResource(R.string.tools_title),
        onOpenSettings = onNavigateSettings,
      )
    }

    state.feedbackMessage?.let { msg ->
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            IconButton(onClick = viewModel::clearFeedback) {
              Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }

    item {
      val overview = state.storageOverview
      if (overview == null) {
        NexDriveLoadingState()
      } else {
        NexDriveCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Analytics, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = stringResource(R.string.tools_analyzer_title),
              style = MaterialTheme.typography.titleLarge,
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          LinearProgressIndicator(
            progress = { overview.usedFraction },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(99.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text =
              stringResource(
                R.string.tools_analyzer_desc,
                ByteFormatter.format(overview.totalBytes),
                ByteFormatter.format(overview.usedBytes),
                ByteFormatter.format(overview.appCacheBytes),
              ),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          state.lastFreedCacheBytes?.let { freed ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = stringResource(R.string.tools_cache_cleared, ByteFormatter.format(freed)),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.tertiary,
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = viewModel::clearAppCache,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("tools_clear_cache_button"),
          ) {
            Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.tools_clear_cache))
          }
        }
      }
    }

    item {
      Text(
        text = stringResource(R.string.tools_section_cleanup),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = 20.dp),
      )
    }

    item {
      val readyBadge = stringResource(R.string.tools_phase_badge_ready)
      Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ToolFeatureCard(
          icon = Icons.Outlined.Storage,
          title = stringResource(R.string.tool_large_files),
          description = stringResource(R.string.tool_large_files_desc),
          badgeText = readyBadge,
          onClick = {
            viewModel.scanLargeFiles()
            activeSheet = ActiveToolSheet.LARGE_FILES
          },
          testTag = "tool_card_large_files",
        )
        ToolFeatureCard(
          icon = Icons.Outlined.DeleteOutline,
          title = stringResource(R.string.tool_recycle_bin),
          description = stringResource(R.string.tool_recycle_bin_desc, state.recycleBinCount),
          badgeText = readyBadge,
          onClick = { activeSheet = ActiveToolSheet.RECYCLE_BIN },
          testTag = "tool_card_recycle_bin",
        )
        ToolFeatureCard(
          icon = Icons.Outlined.ContentCopy,
          title = stringResource(R.string.tool_duplicates),
          description = stringResource(R.string.tool_duplicates_desc),
          badgeText = readyBadge,
          onClick = {
            viewModel.scanDuplicates()
            activeSheet = ActiveToolSheet.DUPLICATES
          },
          testTag = "tool_card_duplicates",
        )
        ToolFeatureCard(
          icon = Icons.Outlined.FolderOff,
          title = stringResource(R.string.tool_empty_folders),
          description = stringResource(R.string.tool_empty_folders_desc),
          badgeText = readyBadge,
          onClick = {
            viewModel.scanEmptyFolders()
            activeSheet = ActiveToolSheet.EMPTY_FOLDERS
          },
          testTag = "tool_card_empty_folders",
        )
      }
    }

    item {
      Text(
        text = stringResource(R.string.tools_section_vault),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = 20.dp),
      )
    }

    item {
      val readyBadge = stringResource(R.string.tools_phase_badge_ready)
      Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ToolFeatureCard(
          icon = Icons.Outlined.FolderZip,
          title = stringResource(R.string.tool_archive_manager),
          description = stringResource(R.string.tool_archive_manager_desc),
          badgeText = readyBadge,
          onClick = { activeSheet = ActiveToolSheet.ARCHIVE_MANAGER },
          testTag = "tool_card_archive_manager",
        )
        ToolFeatureCard(
          icon = Icons.Outlined.PhotoLibrary,
          title = stringResource(R.string.tool_smart_gallery),
          description = stringResource(R.string.tool_smart_gallery_desc),
          badgeText = readyBadge,
          onClick = { activeSheet = ActiveToolSheet.SMART_GALLERY },
          testTag = "tool_card_smart_gallery",
        )
        ToolFeatureCard(
          icon = Icons.Outlined.Backup,
          title = stringResource(R.string.tool_auto_backup),
          description = stringResource(R.string.tool_auto_backup_desc),
          badgeText = readyBadge,
          onClick = { activeSheet = ActiveToolSheet.AUTO_BACKUP },
          testTag = "tool_card_auto_backup",
        )
        ToolFeatureCard(
          icon = Icons.Outlined.Security,
          title = stringResource(R.string.tool_security_vault),
          description = stringResource(R.string.tool_security_vault_desc),
          badgeText = readyBadge,
          onClick = { activeSheet = ActiveToolSheet.SECURITY_VAULT },
          testTag = "tool_card_security_vault",
        )
      }
    }
  }

  when (activeSheet) {
    ActiveToolSheet.RECYCLE_BIN -> {
      RecycleBinSheet(
        trashItems = state.trashItems,
        onEmptyTrash = viewModel::emptyTrash,
        onRestore = viewModel::restoreTrashItem,
        onDeleteForever = viewModel::deleteTrashItemForever,
        onDismiss = { activeSheet = null },
      )
    }
    ActiveToolSheet.LARGE_FILES -> {
      LargeFilesSheet(
        minBytes = state.largeFilesMinBytes,
        isScanning = state.isScanningLargeFiles,
        files = state.largeFiles,
        onScanThreshold = viewModel::scanLargeFiles,
        onPreview = viewModel::openPreview,
        onDelete = { file -> viewModel.deleteFilesFromTools(listOf(file)) },
        onDismiss = { activeSheet = null },
      )
    }
    ActiveToolSheet.DUPLICATES -> {
      DuplicatesSheet(
        isScanning = state.isScanningDuplicates,
        groups = state.duplicateGroups,
        onRescan = viewModel::scanDuplicates,
        onCleanGroup = viewModel::cleanDuplicateExtras,
        onDismiss = { activeSheet = null },
      )
    }
    ActiveToolSheet.EMPTY_FOLDERS -> {
      EmptyFoldersSheet(
        isScanning = state.isScanningEmptyFolders,
        folders = state.emptyFolders,
        onRescan = viewModel::scanEmptyFolders,
        onCleanAll = viewModel::deleteAllEmptyFolders,
        onDismiss = { activeSheet = null },
      )
    }
    ActiveToolSheet.ARCHIVE_MANAGER -> {
      ArchiveManagerSheet(
        archives = state.zipArchives,
        inspectedArchive = state.inspectedArchive,
        inspectedEntries = state.inspectedEntries,
        onInspect = viewModel::inspectArchive,
        onClearInspected = viewModel::clearInspectedArchive,
        onExtract = viewModel::extractArchive,
        onDismiss = { activeSheet = null },
      )
    }
    ActiveToolSheet.SMART_GALLERY -> {
      SmartGallerySheet(
        mediaItems = state.galleryMedia,
        onOpenItem = viewModel::openPreview,
        onDismiss = { activeSheet = null },
      )
    }
    ActiveToolSheet.AUTO_BACKUP -> {
      AutoBackupSheet(
        configs = state.backupConfigs,
        history = state.backupHistory,
        isRunningBackup = state.isRunningBackup,
        onSaveRule = viewModel::saveBackupConfig,
        onToggleRule = viewModel::toggleBackupConfig,
        onRunNow = viewModel::runBackupNow,
        onDeleteRule = viewModel::deleteBackupConfig,
        onDismiss = { activeSheet = null },
      )
    }
    ActiveToolSheet.SECURITY_VAULT -> {
      SecurityVaultSheet(
        appLockEnabled = state.preferences.appLockEnabled,
        biometricEnabled = state.preferences.biometricUnlockEnabled,
        hasPinConfigured = state.hasPinConfigured,
        isBiometricAvailable = state.isBiometricAvailable,
        vaultCandidateFiles = state.vaultCandidateFiles,
        onSavePin = viewModel::savePin,
        onToggleAppLock = viewModel::toggleAppLock,
        onToggleBiometric = viewModel::toggleBiometric,
        onEncryptFile = viewModel::encryptFile,
        onDecryptFile = viewModel::decryptFile,
        onDismiss = { activeSheet = null },
      )
    }
    null -> Unit
  }

  state.previewState?.let { preview ->
    FilePreviewDialog(
      file = preview.file,
      textContent = preview.textContent,
      isLoadingText = preview.isLoadingText,
      onDismiss = viewModel::dismissPreview,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecycleBinSheet(
  trashItems: List<com.example.domain.TrashItemNode>,
  onEmptyTrash: () -> Unit,
  onRestore: (String) -> Unit,
  onDeleteForever: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = stringResource(R.string.tool_recycle_bin), style = MaterialTheme.typography.titleLarge)
        if (trashItems.isNotEmpty()) {
          OutlinedButton(onClick = onEmptyTrash) {
            Text(stringResource(R.string.trash_empty_bin))
          }
        }
      }
      Spacer(modifier = Modifier.height(8.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(modifier = Modifier.height(10.dp))
      if (trashItems.isEmpty()) {
        Text(
          text = stringResource(R.string.trash_empty_desc),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 20.dp),
        )
      } else {
        LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          items(trashItems, key = { it.id }) { item ->
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(text = item.originalName, style = MaterialTheme.typography.titleMedium)
                  Text(
                    text = "${ByteFormatter.format(item.sizeBytes)} · ${ByteFormatter.formatTimestamp(item.deletedAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(onClick = { onRestore(item.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                  Icon(Icons.Outlined.RestoreFromTrash, contentDescription = stringResource(R.string.trash_restore))
                }
                IconButton(onClick = { onDeleteForever(item.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                  Icon(Icons.Outlined.DeleteForever, contentDescription = stringResource(R.string.trash_delete_forever), tint = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}

@Composable
private fun ToolFeatureCard(
  icon: ImageVector,
  title: String,
  description: String,
  badgeText: String,
  onClick: () -> Unit,
  testTag: String,
) {
  NexDriveCard(modifier = Modifier.fillMaxWidth().testTag(testTag), onClick = onClick) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Surface(
        shape = RoundedCornerShape(99.dp),
        color = MaterialTheme.colorScheme.primary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
  }
}
