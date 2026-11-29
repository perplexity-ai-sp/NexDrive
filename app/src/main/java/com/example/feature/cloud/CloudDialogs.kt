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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.nexdrive.telegram.tdlib.TdChannelInfo
import com.nexdrive.telegram.tdlib.TdLibDiagnostics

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
fun TdLibSetupGuideDialog(
  diagnostics: TdLibDiagnostics?,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.cloud_tdlib_guide_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.cloud_tdlib_guide_step1),
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          text = stringResource(R.string.cloud_tdlib_guide_step2),
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          text = stringResource(R.string.cloud_tdlib_guide_step3),
          style = MaterialTheme.typography.bodySmall,
        )
        diagnostics?.let { diag ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text =
                  stringResource(
                    R.string.cloud_native_abis,
                    diag.nativeStatus.supportedAbis.joinToString(", ").ifBlank { "arm64-v8a" },
                  ),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              )
              Text(
                text =
                  stringResource(
                    R.string.cloud_tdlib_session_recovery,
                    if (diag.hasPersistedSessionDb) stringResource(R.string.cloud_yes)
                    else stringResource(R.string.cloud_no),
                  ),
                style = MaterialTheme.typography.labelSmall,
              )
              if (diag.sessionDirectoryPath.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = stringResource(R.string.cloud_tdlib_session_path, diag.sessionDirectoryPath),
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss) {
        Text(stringResource(R.string.cloud_close))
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
            modifier = Modifier.fillMaxWidth(),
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
                      text = if (ch.isPrivate) "Private · ${ch.chatId}" else "Channel · ${ch.chatId}",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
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
