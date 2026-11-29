package com.example.feature.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.iconForFile
import com.example.domain.CloudFileItem
import com.example.domain.SortDirection
import com.example.domain.SortField
import com.nexdrive.telegram.tdlib.TdChannelInfo
import com.nexdrive.telegram.tdlib.TdChatSummary
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import java.io.File

val cloudFolderPalette: List<Long> =
  listOf(
    0xFF111111L,
    0xFF2563EBL,
    0xFF059669L,
    0xFFD97706L,
    0xFFDC2626L,
    0xFF7C3AEDL,
  )

val cloudFolderIcons: List<Pair<String, ImageVector>> =
  listOf(
    "folder" to Icons.Outlined.Folder,
    "photo" to Icons.Outlined.PhotoLibrary,
    "work" to Icons.Outlined.WorkOutline,
    "lock" to Icons.Outlined.Lock,
    "archive" to Icons.Outlined.Archive,
    "code" to Icons.Outlined.Code,
  )

fun resolveCloudFolderIcon(iconKey: String): ImageVector =
  cloudFolderIcons.firstOrNull { it.first == iconKey }?.second ?: Icons.Outlined.Folder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateCloudFolderDialog(
  onDismiss: () -> Unit,
  onCreate: (name: String, colorHex: Long, iconKey: String) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var selectedColor by remember { mutableLongStateOf(cloudFolderPalette.first()) }
  var selectedIcon by remember { mutableStateOf("folder") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.cloud_folder_create_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(stringResource(R.string.cloud_folder_name_hint)) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("cloud_folder_name_input"),
        )
        Text(
          text = stringResource(R.string.cloud_folder_color_label),
          style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          cloudFolderPalette.forEach { hex ->
            val isSelected = selectedColor == hex
            Box(
              modifier =
                Modifier.size(36.dp)
                  .clip(CircleShape)
                  .background(Color(hex))
                  .clickable { selectedColor = hex },
              contentAlignment = Alignment.Center,
            ) {
              if (isSelected) {
                Icon(
                  imageVector = Icons.Outlined.Check,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
        Text(
          text = stringResource(R.string.cloud_folder_icon_label),
          style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          cloudFolderIcons.forEach { (key, icon) ->
            val selected = selectedIcon == key
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier = Modifier.minimumInteractiveComponentSize().clickable { selectedIcon = key },
            ) {
              Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = icon,
                  contentDescription = key,
                  tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onCreate(name, selectedColor, selectedIcon) },
        enabled = name.trim().isNotEmpty(),
        modifier = Modifier.testTag("cloud_folder_create_confirm"),
      ) {
        Text(stringResource(R.string.files_dialog_create))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.files_dialog_cancel))
      }
    },
  )
}

@Composable
fun RenameCloudFolderDialog(
  initialName: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var name by remember(initialName) { mutableStateOf(initialName) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.cloud_folder_rename_title)) },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text(stringResource(R.string.files_dialog_rename_hint)) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("cloud_folder_rename_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onSave(name) },
        enabled = name.trim().isNotEmpty(),
      ) {
        Text(stringResource(R.string.files_dialog_save))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.files_dialog_cancel))
      }
    },
  )
}

@Composable
fun DeleteCloudFolderDialog(
  folderName: String,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.cloud_folder_delete_title, folderName)) },
    text = { Text(stringResource(R.string.cloud_folder_delete_desc)) },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
      ) {
        Text(stringResource(R.string.files_delete_confirm))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.files_dialog_cancel))
      }
    },
  )
}

@Composable
fun CreatePrivateChannelDialog(
  onDismiss: () -> Unit,
  onCreate: (String) -> Unit,
) {
  var title by remember { mutableStateOf("NexDrive Cloud") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.cloud_channel_create_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.cloud_channel_create_desc),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = stringResource(R.string.cloud_channel_safety_note),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(stringResource(R.string.cloud_channel_name_hint)) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("cloud_channel_name_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onCreate(title.trim()) },
        enabled = title.trim().isNotEmpty(),
        modifier = Modifier.testTag("cloud_channel_create_confirm"),
      ) {
        Text(stringResource(R.string.files_dialog_create))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.files_dialog_cancel))
      }
    },
  )
}

@Composable
fun SignOutConfirmDialog(
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.cloud_logout_confirm_title)) },
    text = {
      Text(
        text = stringResource(R.string.cloud_logout_confirm_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
        modifier = Modifier.testTag("cloud_logout_confirm_button"),
      ) {
        Text(stringResource(R.string.cloud_logout))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.files_dialog_cancel))
      }
    },
  )
}

@Composable
fun SelectPrivateChannelDialog(
  channels: List<TdChannelInfo>,
  selectedChatId: Long,
  isLoading: Boolean,
  onSelect: (TdChannelInfo) -> Unit,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.cloud_channel_picker_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isLoading) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(stringResource(R.string.cloud_status_connecting), style = MaterialTheme.typography.bodySmall)
          }
        } else if (channels.isEmpty()) {
          Text(
            text = stringResource(R.string.cloud_channel_picker_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
          ) {
            items(channels, key = { it.chatId }) { ch ->
              val isSelected = ch.chatId == selectedChatId
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                modifier =
                  Modifier.fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { onSelect(ch) }
                    .testTag("channel_option_${ch.chatId}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(text = ch.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                      text =
                        stringResource(
                          if (ch.isPrivate) R.string.cloud_channel_type_private
                          else R.string.cloud_channel_type_public,
                        ),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (isSelected) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onRefresh, enabled = !isLoading) {
        Text(stringResource(R.string.files_refresh))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.cloud_close))
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkConversationBottomSheet(
  conversations: List<TdChatSummary>,
  activeDrive: TdLogicalDriveType,
  selectedChatId: Long,
  isLoading: Boolean,
  onSelectConversation: (TdChatSummary) -> Unit,
  onCreateChannel: () -> Unit,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.cloud_select_conversation_title),
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            text = stringResource(R.string.cloud_select_conversation_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        TextButton(onClick = onRefresh, enabled = !isLoading) {
          Text(stringResource(R.string.files_refresh))
        }
      }

      OutlinedButton(
        onClick = onCreateChannel,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cloud_create_channel_btn"),
      ) {
        Icon(Icons.Outlined.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.cloud_channel_create_title))
      }

      if (isLoading) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
          Spacer(modifier = Modifier.width(10.dp))
          Text(stringResource(R.string.cloud_status_connecting), style = MaterialTheme.typography.bodyMedium)
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(conversations, key = { it.chatId }) { chat ->
            val isSelected =
              (chat.isSavedMessages && activeDrive == TdLogicalDriveType.SAVED_MESSAGES) ||
                (!chat.isSavedMessages && activeDrive == TdLogicalDriveType.PRIVATE_CHANNEL && chat.chatId == selectedChatId)
            val (typeIcon, typeLabel) =
              when {
                chat.isSavedMessages -> Icons.Outlined.BookmarkBorder to stringResource(R.string.cloud_chat_type_saved)
                chat.isChannel -> Icons.Outlined.Forum to stringResource(R.string.cloud_chat_type_channel)
                chat.isGroup -> Icons.Outlined.Group to stringResource(R.string.cloud_chat_type_group)
                else -> Icons.Outlined.Person to (chat.kindLabel.ifBlank { stringResource(R.string.cloud_chat_type_private) })
              }

            Surface(
              shape = RoundedCornerShape(16.dp),
              color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
              modifier =
                Modifier.fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .clickable { onSelectConversation(chat) }
                  .testTag("conversation_option_${chat.chatId}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surface,
                  modifier = Modifier.size(40.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = typeIcon,
                      contentDescription = null,
                      tint = if (chat.isSavedMessages) Color(0xFF2563EB) else MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = if (chat.isSavedMessages) stringResource(R.string.cloud_drive_saved_messages) else chat.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (isSelected) {
                  Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortByBottomSheet(
  currentField: SortField,
  currentDirection: SortDirection,
  onSelectSort: (SortField) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = stringResource(R.string.sort_by_title),
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.padding(bottom = 8.dp),
      )

      val options =
        listOf(
          SortField.DATE to R.string.files_sort_date,
          SortField.NAME to R.string.files_sort_name,
          SortField.SIZE to R.string.files_sort_size,
          SortField.TYPE to R.string.files_sort_type,
        )

      options.forEach { (field, labelRes) ->
        val selected = currentField == field
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(14.dp))
              .clickable { onSelectSort(field) }
              .testTag("sort_option_${field.name.lowercase()}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = stringResource(labelRes),
              style =
                MaterialTheme.typography.bodyLarge.copy(
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
              color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            if (selected) {
              Icon(
                imageVector =
                  if (currentDirection == SortDirection.ASC) Icons.Outlined.ArrowUpward
                  else Icons.Outlined.ArrowDownward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadSourceBottomSheet(
  isUploading: Boolean,
  destinationLabel: String,
  onPickMedia: () -> Unit,
  onPickFiles: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.cloud_upload_sheet_title),
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        text = destinationLabel,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = {
          onDismiss()
          onPickMedia()
        },
        enabled = !isUploading,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cloud_sheet_upload_media"),
      ) {
        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.cloud_upload_photos_videos))
      }
      OutlinedButton(
        onClick = {
          onDismiss()
          onPickFiles()
        },
        enabled = !isUploading,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cloud_sheet_upload_files"),
      ) {
        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.cloud_upload_files))
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudFileDetailsSheet(
  file: CloudFileItem,
  thumbnailFile: File?,
  localDownloadedFile: File?,
  onDownload: () -> Unit,
  onOpenLocal: () -> Unit,
  onToggleFavorite: () -> Unit,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.size(52.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            if (thumbnailFile != null) {
              val ctx = androidx.compose.ui.platform.LocalContext.current
              val request =
                remember(thumbnailFile.absolutePath) {
                  coil.request.ImageRequest.Builder(ctx)
                    .data(thumbnailFile)
                    .size(160)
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
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
              )
            }
          }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = file.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${ByteFormatter.format(file.sizeBytes)} · ${ByteFormatter.formatTimestamp(file.updatedAtMillis)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)

      if (localDownloadedFile != null) {
        Button(
          onClick = {
            onDismiss()
            onOpenLocal()
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.cloud_open_downloaded))
        }
      }

      Button(
        onClick = {
          onDismiss()
          onDownload()
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cloud_detail_download_${file.id}"),
      ) {
        Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.cloud_download_action))
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = {
            onToggleFavorite()
            onDismiss()
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = if (file.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text =
              stringResource(
                if (file.isFavorite) R.string.files_favorite_remove else R.string.files_favorite_add,
              ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        OutlinedButton(
          onClick = {
            onDelete()
            onDismiss()
          },
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.files_action_delete))
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
