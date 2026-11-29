package com.example.feature.home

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
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.FileDetailsBottomSheet
import com.example.core.designsystem.FileNodeRow
import com.example.core.designsystem.NexDriveCard
import com.example.core.designsystem.NexDriveLoadingState
import com.example.core.designsystem.NexDriveTopHeader
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  onNavigateSearch: () -> Unit,
  onNavigateFiles: (FileCategory?) -> Unit,
  onNavigateDownloads: () -> Unit,
  onNavigateCloud: () -> Unit,
  onNavigateSettings: () -> Unit,
  bottomContentPadding: PaddingValues,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var selectedFile by remember { mutableStateOf<FileNode?>(null) }
  var previewAudioFile by remember { mutableStateOf<FileNode?>(null) }
  var showQuickUploadSheet by remember { mutableStateOf(false) }

  val uploadQueuedTemplate = stringResource(R.string.cloud_upload_queued_count)
  val mediaPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickMultipleVisualMedia(25),
    ) { uris ->
      if (uris.isNotEmpty()) {
        showQuickUploadSheet = false
        viewModel.uploadPickedUris(uris, uploadQueuedTemplate)
      }
    }
  val docPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
      if (uris.isNotEmpty()) {
        showQuickUploadSheet = false
        viewModel.uploadPickedUris(uris, uploadQueuedTemplate)
      }
    }

  val greetingRes =
    remember {
      when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> R.string.greeting_morning
        in 12..16 -> R.string.greeting_afternoon
        in 17..20 -> R.string.greeting_evening
        else -> R.string.greeting_night
      }
    }

  val destinationSubtitle =
    when {
      !state.cloudSummary.isAuthenticated -> stringResource(R.string.profile_tdlib_setup)
      state.activeCloudDrive == TdLogicalDriveType.PRIVATE_CHANNEL && state.privateChannelChatId != 0L ->
        "${stringResource(R.string.cloud_status_ready)} · ${state.privateChannelTitle.ifBlank { stringResource(R.string.cloud_drive_private_channel) }}"
      else ->
        "${stringResource(R.string.cloud_status_ready)} · ${stringResource(R.string.cloud_drive_saved_messages)}"
    }

  val statusText =
    if (state.cloudSummary.isAuthenticated) stringResource(R.string.profile_tdlib_connected)
    else stringResource(R.string.profile_local_mode)

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      NexDriveTopHeader(
        title = stringResource(greetingRes),
        subtitle = statusText,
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
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = viewModel::clearFeedback) {
              Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cloud_close), modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }

    // Profile & Global Search Bar
    item {
      Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .clickable(onClick = onNavigateSearch)
              .testTag("home_search_shortcut"),
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Outlined.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text = stringResource(R.string.home_search_hint),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    if (state.isLoading) {
      item { NexDriveLoadingState() }
    } else {
      // Hero Telegram Cloud Summary Card (Pure Black contrast surface in Light mode)
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
          shape = RoundedCornerShape(26.dp),
          color = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
          Column(modifier = Modifier.padding(20.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier =
                    Modifier.size(40.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.CloudQueue,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                  Text(
                    text = stringResource(R.string.home_cloud_summary_title),
                    style = MaterialTheme.typography.titleLarge,
                  )
                  Text(
                    text = destinationSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = state.cloudSummary.totalCloudFiles.toString(),
                  style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                )
                Text(
                  text = stringResource(R.string.home_cloud_files_label),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = state.cloudSummary.totalCloudFolders.toString(),
                  style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                )
                Text(
                  text = stringResource(R.string.home_cloud_folders_label),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
                )
              }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  if (state.cloudSummary.isAuthenticated) showQuickUploadSheet = true
                  else onNavigateCloud()
                },
                shape = RoundedCornerShape(14.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onPrimary,
                    contentColor = MaterialTheme.colorScheme.primary,
                  ),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("home_upload_shortcut"),
              ) {
                Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.home_action_upload), maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = onNavigateDownloads,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("home_downloads_shortcut"),
              ) {
                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.home_action_download), maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            if (state.isUploadingQuick) {
              Spacer(modifier = Modifier.height(14.dp))
              LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(99.dp)),
                color = MaterialTheme.colorScheme.onPrimary,
                trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
                strokeCap = StrokeCap.Round,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = stringResource(R.string.cloud_uploading_progress),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
              )
            }
          }
        }
      }

      // Real Device Storage Overview Card
      state.storageOverview?.let { overview ->
        item {
          NexDriveCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Outlined.Storage,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = stringResource(R.string.home_device_storage_title),
                  style = MaterialTheme.typography.titleLarge,
                )
              }
              Text(
                text = stringResource(R.string.home_storage_free, ByteFormatter.format(overview.availableBytes)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
            }
            Spacer(modifier = Modifier.height(12.dp))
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
                  R.string.home_storage_used_of,
                  ByteFormatter.format(overview.usedBytes),
                  ByteFormatter.format(overview.totalBytes),
                ),
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Quick Access Categories (All 7)
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = stringResource(R.string.home_categories_title),
              style = MaterialTheme.typography.titleLarge,
              modifier = Modifier.padding(horizontal = 20.dp),
            )
            LazyRow(
              contentPadding = PaddingValues(horizontal = 20.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              items(FileCategory.entries, key = { it.name }, contentType = { "category_card" }) { category ->
                val count = overview.categoryCounts[category]?.fileCount ?: 0
                CategoryQuickCard(
                  category = category,
                  itemCount = count,
                  onClick = { onNavigateFiles(category) },
                )
              }
            }
          }
        }
      }

      // Recent Files
      item {
        SectionHeader(
          title = stringResource(R.string.home_recent_files_title),
          modifier = Modifier.padding(horizontal = 20.dp),
        )
      }
      if (state.recentFiles.isEmpty()) {
        item {
          EmptySectionNote(
            icon = Icons.Outlined.History,
            text = stringResource(R.string.home_no_recent_files),
            modifier = Modifier.padding(horizontal = 20.dp),
          )
        }
      } else {
        items(state.recentFiles, key = { "recent_${it.id}" }, contentType = { "file_row" }) { file ->
          FileNodeRow(
            file = file,
            onClick = { selectedFile = file },
            onToggleFavorite = { viewModel.toggleFavorite(file) },
            modifier = Modifier.padding(horizontal = 20.dp),
          )
        }
      }

      // Favorites
      item {
        SectionHeader(
          title = stringResource(R.string.home_favorites_title),
          modifier = Modifier.padding(horizontal = 20.dp),
        )
      }
      if (state.favoriteFiles.isEmpty()) {
        item {
          EmptySectionNote(
            icon = Icons.Outlined.StarOutline,
            text = stringResource(R.string.home_no_favorites),
            modifier = Modifier.padding(horizontal = 20.dp),
          )
        }
      } else {
        items(state.favoriteFiles, key = { "fav_${it.id}" }, contentType = { "file_row" }) { file ->
          FileNodeRow(
            file = file,
            onClick = { selectedFile = file },
            onToggleFavorite = { viewModel.toggleFavorite(file) },
            modifier = Modifier.padding(horizontal = 20.dp),
          )
        }
      }

      // Recent Activities
      item {
        SectionHeader(
          title = stringResource(R.string.home_recent_activities_title),
          modifier = Modifier.padding(horizontal = 20.dp),
        )
      }
      if (state.recentActivities.isEmpty()) {
        item {
          EmptySectionNote(
            icon = Icons.Outlined.CloudQueue,
            text = stringResource(R.string.home_no_activities),
            modifier = Modifier.padding(horizontal = 20.dp),
          )
        }
      } else {
        items(state.recentActivities, key = { it.id }, contentType = { "activity_card" }) { activity ->
          NexDriveCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(text = activity.title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "${activity.subtitle} · ${ByteFormatter.formatTimestamp(activity.timestampMillis)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }

  selectedFile?.let { file ->
    FileDetailsBottomSheet(
      file = file,
      context = context,
      onPreview =
        if (!file.isDirectory && file.category == FileCategory.AUDIO) {
          {
            previewAudioFile = file
            selectedFile = null
          }
        } else {
          null
        },
      onToggleFavorite = {
        viewModel.toggleFavorite(file)
        selectedFile = null
      },
      onDismiss = { selectedFile = null },
    )
  }

  previewAudioFile?.let { audio ->
    com.example.core.designsystem.AudioPlayerSheet(
      initialTrack = audio,
      onDismiss = { previewAudioFile = null },
    )
  }

  if (showQuickUploadSheet) {
    ModalBottomSheet(onDismissRequest = { showQuickUploadSheet = false }) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.home_quick_upload_title),
          style = MaterialTheme.typography.titleLarge,
        )
        Text(
          text =
            when {
              state.activeCloudDrive == TdLogicalDriveType.PRIVATE_CHANNEL && state.privateChannelChatId != 0L ->
                stringResource(R.string.cloud_dest_channel_linked_info, state.privateChannelTitle)
              state.activeCloudDrive == TdLogicalDriveType.PRIVATE_CHANNEL ->
                stringResource(R.string.cloud_dest_channel_none_info)
              else ->
                stringResource(R.string.cloud_dest_saved_messages_info)
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = {
            mediaPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
            )
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("home_quick_upload_media"),
        ) {
          Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.cloud_upload_photos_videos))
        }
        OutlinedButton(
          onClick = { docPickerLauncher.launch(arrayOf("*/*")) },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("home_quick_upload_files"),
        ) {
          Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.cloud_upload_files))
        }
        TextButton(
          onClick = {
            showQuickUploadSheet = false
            onNavigateCloud()
          },
          modifier = Modifier.align(Alignment.End),
        ) {
          Text(stringResource(R.string.home_quick_upload_open_cloud))
        }
        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}

@Composable
private fun CategoryQuickCard(
  category: FileCategory,
  itemCount: Int,
  onClick: () -> Unit,
) {
  val (labelRes, icon) = categoryMetadata(category)
  Surface(
    modifier =
      Modifier.width(126.dp)
        .clip(RoundedCornerShape(20.dp))
        .clickable(onClick = onClick)
        .testTag("category_${category.name.lowercase()}"),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Box(
        modifier =
          Modifier.size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = stringResource(labelRes),
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = stringResource(R.string.items_count, itemCount),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleLarge,
    color = MaterialTheme.colorScheme.onBackground,
    modifier = modifier,
  )
}

@Composable
private fun EmptySectionNote(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

fun categoryMetadata(category: FileCategory): Pair<Int, ImageVector> =
  when (category) {
    FileCategory.IMAGES -> R.string.cat_images to Icons.Outlined.Image
    FileCategory.VIDEOS -> R.string.cat_videos to Icons.Outlined.VideoFile
    FileCategory.AUDIO -> R.string.cat_audio to Icons.Outlined.AudioFile
    FileCategory.DOCUMENTS -> R.string.cat_documents to Icons.Outlined.Description
    FileCategory.APK -> R.string.cat_apk to Icons.Outlined.Android
    FileCategory.ARCHIVES -> R.string.cat_archives to Icons.Outlined.FolderZip
    FileCategory.OTHER -> R.string.cat_other to Icons.Outlined.InsertDriveFile
  }
