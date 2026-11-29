package com.example.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.AudioPlayerSheet
import com.example.core.designsystem.FilePreviewDialog
import com.example.core.designsystem.NexDriveLoadingState
import com.example.core.designsystem.NexDriveTopHeader
import com.example.domain.FileCategory
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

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
  onNavigateDownloads: () -> Unit,
  onNavigateSettings: () -> Unit,
  bottomContentPadding: PaddingValues,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  var activeSheet by remember { mutableStateOf<ActiveToolSheet?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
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

    // Telefy-style Dark Hero Storage Analyzer Card
    item {
      val overview = state.storageOverview
      if (overview == null) {
        NexDriveLoadingState()
      } else {
        val percent = (overview.usedFraction * 100f).roundToInt().coerceIn(0, 100)
        Surface(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
          shape = RoundedCornerShape(26.dp),
          color = Color(0xFF121214),
          contentColor = Color.White,
        ) {
          Column(modifier = Modifier.padding(20.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.tools_hero_analyzer_title),
                  style = MaterialTheme.typography.labelLarge,
                  color = Color.White.copy(alpha = 0.72f),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text =
                    stringResource(
                      R.string.home_storage_used_of,
                      ByteFormatter.format(overview.usedBytes),
                      ByteFormatter.format(overview.totalBytes),
                    ),
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                  color = Color.White,
                )
              }
              Surface(
                shape = CircleShape,
                color = Color.White,
                modifier =
                  Modifier.size(44.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable {
                      viewModel.scanLargeFiles()
                      activeSheet = ActiveToolSheet.LARGE_FILES
                    },
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = stringResource(R.string.tool_large_files),
                    tint = Color(0xFF121214),
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(
              progress = { overview.usedFraction },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
              color = Color(0xFF2563EB),
              trackColor = Color.White.copy(alpha = 0.16f),
              strokeCap = StrokeCap.Round,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "$percent% · ${ByteFormatter.format(overview.appCacheBytes)} cache",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = Color.White.copy(alpha = 0.72f),
              )
              Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color.White.copy(alpha = 0.12f),
                modifier =
                  Modifier.clip(RoundedCornerShape(99.dp))
                    .clickable(onClick = viewModel::clearAppCache)
                    .testTag("tools_clear_cache_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.CleaningServices,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = stringResource(R.string.tools_clear_cache),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                  )
                }
              }
            }
            state.lastFreedCacheBytes?.let { freed ->
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = stringResource(R.string.tools_cache_cleared, ByteFormatter.format(freed)),
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF34D399),
              )
            }
          }
        }
      }
    }

    // Section: Clean up
    item {
      Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.tools_section_clean_up),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        GroupedToolsCard {
          GroupedToolRow(
            icon = Icons.Outlined.Storage,
            iconTint = Color(0xFF2563EB),
            title = stringResource(R.string.tool_large_files),
            subtitle = stringResource(R.string.tool_large_files_desc),
            onClick = {
              viewModel.scanLargeFiles()
              activeSheet = ActiveToolSheet.LARGE_FILES
            },
            testTag = "tool_card_large_files",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
          GroupedToolRow(
            icon = Icons.Outlined.ContentCopy,
            iconTint = Color(0xFFD97706),
            title = stringResource(R.string.tool_duplicates),
            subtitle = stringResource(R.string.tool_duplicates_desc),
            onClick = {
              viewModel.scanDuplicates()
              activeSheet = ActiveToolSheet.DUPLICATES
            },
            testTag = "tool_card_duplicates",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
          GroupedToolRow(
            icon = Icons.Outlined.DeleteOutline,
            iconTint = Color(0xFFDC2626),
            title = stringResource(R.string.tool_recycle_bin),
            subtitle = stringResource(R.string.tool_recycle_bin_desc, state.recycleBinCount),
            onClick = { activeSheet = ActiveToolSheet.RECYCLE_BIN },
            testTag = "tool_card_recycle_bin",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
          GroupedToolRow(
            icon = Icons.Outlined.FolderOff,
            iconTint = Color(0xFF6B7280),
            title = stringResource(R.string.tool_empty_folders),
            subtitle = stringResource(R.string.tool_empty_folders_desc),
            onClick = {
              viewModel.scanEmptyFolders()
              activeSheet = ActiveToolSheet.EMPTY_FOLDERS
            },
            testTag = "tool_card_empty_folders",
          )
        }
      }
    }

    // Section: Files
    item {
      Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.tools_section_files),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        GroupedToolsCard {
          GroupedToolRow(
            icon = Icons.Outlined.CloudDownload,
            iconTint = Color(0xFF059669),
            title = stringResource(R.string.tool_downloads),
            subtitle = stringResource(R.string.tool_downloads_desc),
            onClick = onNavigateDownloads,
            testTag = "tool_card_downloads",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable { viewModel.toggleShowHidden(!state.preferences.showHiddenFiles) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.size(40.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(Color(0xFF6366F1).copy(alpha = 0.12f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.Outlined.VisibilityOff, contentDescription = null, tint = Color(0xFF6366F1))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.tool_show_hidden_title),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = stringResource(R.string.tool_show_hidden_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
              checked = state.preferences.showHiddenFiles,
              onCheckedChange = viewModel::toggleShowHidden,
            )
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
          GroupedToolRow(
            icon = Icons.Outlined.FolderZip,
            iconTint = Color(0xFF7C3AED),
            title = stringResource(R.string.tool_archive_manager),
            subtitle = stringResource(R.string.tool_archive_manager_desc),
            onClick = { activeSheet = ActiveToolSheet.ARCHIVE_MANAGER },
            testTag = "tool_card_archive_manager",
          )
        }
      }
    }

    // Section: Cloud & Security (100% Free)
    item {
      Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.tools_section_cloud_security),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          )
          Surface(
            shape = RoundedCornerShape(99.dp),
            color = Color(0xFF16A34A).copy(alpha = 0.12f),
          ) {
            Text(
              text = stringResource(R.string.tools_free_badge),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = Color(0xFF15803D),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
        GroupedToolsCard {
          GroupedToolRow(
            icon = Icons.Outlined.Backup,
            iconTint = Color(0xFF2563EB),
            title = stringResource(R.string.tool_auto_backup),
            subtitle = stringResource(R.string.tool_auto_backup_desc),
            onClick = { activeSheet = ActiveToolSheet.AUTO_BACKUP },
            testTag = "tool_card_auto_backup",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
          GroupedToolRow(
            icon = Icons.Outlined.Security,
            iconTint = Color(0xFF059669),
            title = stringResource(R.string.tool_security_vault),
            subtitle = stringResource(R.string.tool_security_vault_desc),
            onClick = { activeSheet = ActiveToolSheet.SECURITY_VAULT },
            testTag = "tool_card_security_vault",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
          GroupedToolRow(
            icon = Icons.Outlined.PhotoLibrary,
            iconTint = Color(0xFFEC4899),
            title = stringResource(R.string.tool_smart_gallery),
            subtitle = stringResource(R.string.tool_smart_gallery_desc),
            onClick = { activeSheet = ActiveToolSheet.SMART_GALLERY },
            testTag = "tool_card_smart_gallery",
          )
        }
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
}

@Composable
private fun GroupedToolsCard(content: @Composable ColumnScope.() -> Unit) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(content = content)
  }
}

@Composable
private fun GroupedToolRow(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(iconTint.copy(alpha = 0.12f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(21.dp),
      )
    }
    Spacer(modifier = Modifier.width(14.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Icon(
      imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
