package com.example.feature.tools

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.NexDriveLoadingState
import com.example.domain.DuplicateGroup
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.ZipEntryInfo
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LargeFilesSheet(
  minBytes: Long,
  isScanning: Boolean,
  files: List<FileNode>,
  onScanThreshold: (Long) -> Unit,
  onPreview: (FileNode) -> Unit,
  onDelete: (FileNode) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
      Text(text = stringResource(R.string.tool_large_files), style = MaterialTheme.typography.titleLarge)
      Spacer(modifier = Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = minBytes == 1_048_576L,
          onClick = { onScanThreshold(1_048_576L) },
          label = { Text(stringResource(R.string.tools_large_min_1mb)) },
        )
        FilterChip(
          selected = minBytes == 10_485_760L,
          onClick = { onScanThreshold(10_485_760L) },
          label = { Text(stringResource(R.string.tools_large_min_10mb)) },
        )
        FilterChip(
          selected = minBytes == 52_428_800L,
          onClick = { onScanThreshold(52_428_800L) },
          label = { Text(stringResource(R.string.tools_large_min_50mb)) },
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(modifier = Modifier.height(8.dp))
      when {
        isScanning -> NexDriveLoadingState()
        files.isEmpty() -> {
          Text(
            text = stringResource(R.string.tools_no_large_files),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 20.dp),
          )
        }
        else -> {
          LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(files, key = { it.id }) { file ->
              Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(text = file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      text = ByteFormatter.format(file.sizeBytes),
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(onClick = { onPreview(file) }) {
                    Icon(Icons.Outlined.Visibility, contentDescription = stringResource(R.string.files_action_preview))
                  }
                  IconButton(onClick = { onDelete(file) }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.files_action_delete), tint = MaterialTheme.colorScheme.error)
                  }
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(18.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicatesSheet(
  isScanning: Boolean,
  groups: List<DuplicateGroup>,
  onRescan: () -> Unit,
  onCleanGroup: (DuplicateGroup) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = stringResource(R.string.tool_duplicates), style = MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick = onRescan) { Text(stringResource(R.string.tools_scan_now)) }
      }
      if (groups.isNotEmpty()) {
        val totalReclaimable = groups.sumOf { it.reclaimableBytes }
        Text(
          text = stringResource(R.string.tools_dup_reclaimable, ByteFormatter.format(totalReclaimable), groups.size),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.secondary,
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(modifier = Modifier.height(8.dp))
      when {
        isScanning -> NexDriveLoadingState()
        groups.isEmpty() -> {
          Text(
            text = stringResource(R.string.tools_dup_none),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 20.dp),
          )
        }
        else -> {
          LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(groups, key = { it.sha256 }) { group ->
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    text = "${group.files.first().name} (${group.files.size}× · ${ByteFormatter.format(group.sizeBytes)})",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "SHA-256: ${group.sha256.take(24)}…",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  OutlinedButton(onClick = { onCleanGroup(group) }) {
                    Text(stringResource(R.string.tools_dup_keep_one))
                  }
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(18.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmptyFoldersSheet(
  isScanning: Boolean,
  folders: List<FileNode>,
  onRescan: () -> Unit,
  onCleanAll: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = stringResource(R.string.tool_empty_folders), style = MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick = onRescan) { Text(stringResource(R.string.tools_scan_now)) }
      }
      Spacer(modifier = Modifier.height(8.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(modifier = Modifier.height(8.dp))
      when {
        isScanning -> NexDriveLoadingState()
        folders.isEmpty() -> {
          Text(
            text = stringResource(R.string.tools_empty_none),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 20.dp),
          )
        }
        else -> {
          LazyColumn(modifier = Modifier.height(220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(folders, key = { it.id }) { folder ->
              Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                  Text(text = folder.name, style = MaterialTheme.typography.titleSmall)
                  Text(
                    text = folder.uriOrPath,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Button(onClick = onCleanAll, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.tools_empty_clean_all))
          }
        }
      }
      Spacer(modifier = Modifier.height(18.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveManagerSheet(
  archives: List<FileNode>,
  inspectedArchive: FileNode?,
  inspectedEntries: List<ZipEntryInfo>,
  onInspect: (FileNode) -> Unit,
  onClearInspected: () -> Unit,
  onExtract: (FileNode) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
      Text(text = stringResource(R.string.tool_archive_manager), style = MaterialTheme.typography.titleLarge)
      Spacer(modifier = Modifier.height(8.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(modifier = Modifier.height(10.dp))

      if (inspectedArchive != null) {
        Text(text = inspectedArchive.name, style = MaterialTheme.typography.titleMedium)
        Text(
          text = stringResource(R.string.tools_archive_entries, inspectedEntries.size),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.height(210.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items(inspectedEntries, key = { it.entryName }) { entry ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
              Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = entry.entryName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                  text = if (entry.isDirectory) "DIR" else ByteFormatter.format(entry.sizeBytes),
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(onClick = onClearInspected, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.cloud_back_to_intro))
          }
          Button(onClick = { onExtract(inspectedArchive) }, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.tools_archive_extract_here))
          }
        }
      } else if (archives.isEmpty()) {
        Text(
          text = stringResource(R.string.tools_archive_none),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 20.dp),
        )
      } else {
        LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          items(archives, key = { it.id }) { zip ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth().clickable { onInspect(zip) },
            ) {
              Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.FolderZip, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(text = zip.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(text = ByteFormatter.format(zip.sizeBytes), style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = { onExtract(zip) }) {
                  Text(stringResource(R.string.tools_archive_extract_here))
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(18.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartGallerySheet(
  mediaItems: List<FileNode>,
  onOpenItem: (FileNode) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
      Text(text = stringResource(R.string.tool_smart_gallery), style = MaterialTheme.typography.titleLarge)
      Spacer(modifier = Modifier.height(8.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(modifier = Modifier.height(10.dp))

      if (mediaItems.isEmpty()) {
        Text(
          text = stringResource(R.string.tools_gallery_empty),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 20.dp),
        )
      } else {
        LazyVerticalGrid(
          columns = GridCells.Fixed(3),
          modifier = Modifier.height(340.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(mediaItems, key = { it.id }) { item ->
            val model =
              if (item.uriOrPath.startsWith("content://")) Uri.parse(item.uriOrPath)
              else File(item.uriOrPath)
            Box(
              modifier =
                Modifier.aspectRatio(1f)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.surfaceVariant)
                  .clickable { onOpenItem(item) },
              contentAlignment = Alignment.Center,
            ) {
              AsyncImage(
                model = model,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
              if (item.category == FileCategory.VIDEOS) {
                Icon(
                  imageVector = Icons.Outlined.PlayCircleOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.size(28.dp),
                )
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(18.dp))
    }
  }
}
