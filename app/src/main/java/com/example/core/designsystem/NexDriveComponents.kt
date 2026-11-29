package com.example.core.designsystem

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.EnhancedEncryption
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

@Composable
fun NexDriveTopHeader(
  title: String,
  subtitle: String? = null,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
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
      if (!subtitle.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Spacer(modifier = Modifier.width(12.dp))
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      tonalElevation = 1.dp,
    ) {
      IconButton(
        onClick = onOpenSettings,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("open_settings_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Settings,
          contentDescription = stringResource(R.string.cd_settings),
          tint = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
fun NexDriveCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val cardModifier =
    if (onClick != null) modifier.clickable(onClick = onClick) else modifier
  Card(
    modifier = cardModifier,
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), content = content)
  }
}

@Composable
fun NexDriveLoadingState(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier.fillMaxWidth().padding(32.dp),
    contentAlignment = Alignment.Center,
  ) {
    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
  }
}

@Composable
fun NexDriveStateCard(
  icon: ImageVector,
  title: String,
  description: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  actionTestTag: String? = null,
  modifier: Modifier = Modifier,
) {
  NexDriveCard(modifier = modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier =
          Modifier.size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp),
        )
      }
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (!actionLabel.isNullOrBlank() && onAction != null) {
        Spacer(modifier = Modifier.height(16.dp))
        Button(
          onClick = onAction,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier =
            Modifier.minimumInteractiveComponentSize().let { base ->
              if (actionTestTag != null) base.testTag(actionTestTag) else base
            },
        ) {
          Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

fun iconForFile(isDirectory: Boolean, category: FileCategory): ImageVector {
  if (isDirectory) return Icons.Outlined.Folder
  return when (category) {
    FileCategory.IMAGES -> Icons.Outlined.Image
    FileCategory.VIDEOS -> Icons.Outlined.VideoFile
    FileCategory.AUDIO -> Icons.Outlined.AudioFile
    FileCategory.DOCUMENTS -> Icons.Outlined.Description
    FileCategory.APK -> Icons.Outlined.Android
    FileCategory.ARCHIVES -> Icons.Outlined.FolderZip
    FileCategory.OTHER -> Icons.Outlined.InsertDriveFile
  }
}

@Composable
fun FileThumbnail(file: FileNode, modifier: Modifier = Modifier) {
  val isLocalImage =
    !file.isDirectory &&
      file.category == FileCategory.IMAGES &&
      file.source != FileSource.TELEGRAM_CLOUD
  Box(
    modifier =
      modifier
        .size(44.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    contentAlignment = Alignment.Center,
  ) {
    if (isLocalImage) {
      val context = LocalContext.current
      val request =
        remember(file.uriOrPath) {
          val model: Any =
            if (file.uriOrPath.startsWith("content://")) Uri.parse(file.uriOrPath)
            else File(file.uriOrPath)
          ImageRequest.Builder(context)
            .data(model)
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
        imageVector = iconForFile(file.isDirectory, file.category),
        contentDescription = file.name,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileNodeRow(
  file: FileNode,
  onClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  isSelected: Boolean = false,
  onLongClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val containerColor =
    if (isSelected) MaterialTheme.colorScheme.surfaceVariant
    else MaterialTheme.colorScheme.surface
  val borderColor =
    if (isSelected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outline

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = RoundedCornerShape(18.dp),
    color = containerColor,
    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FileThumbnail(file = file)
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = file.name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        val meta =
          if (file.isDirectory) {
            "${stringResource(R.string.files_folder_label)} · ${ByteFormatter.formatTimestamp(file.lastModifiedMillis)}"
          } else {
            "${ByteFormatter.format(file.sizeBytes)} · ${ByteFormatter.formatTimestamp(file.lastModifiedMillis)}"
          }
        Text(
          text = meta,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (isSelected) {
        Icon(
          imageVector = Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(horizontal = 10.dp),
        )
      } else {
        IconButton(
          onClick = onToggleFavorite,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("fav_${file.id}"),
        ) {
          Icon(
            imageVector = if (file.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
            contentDescription =
              stringResource(
                if (file.isFavorite) R.string.files_favorite_remove else R.string.files_favorite_add,
              ),
            tint =
              if (file.isFavorite) MaterialTheme.colorScheme.secondary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileNodeGridCard(
  file: FileNode,
  onClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  isSelected: Boolean = false,
  onLongClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val containerColor =
    if (isSelected) MaterialTheme.colorScheme.surfaceVariant
    else MaterialTheme.colorScheme.surface
  val borderColor =
    if (isSelected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outline

  Surface(
    modifier =
      modifier
        .clip(RoundedCornerShape(20.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = RoundedCornerShape(20.dp),
    color = containerColor,
    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FileThumbnail(file = file)
        if (isSelected) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
        } else {
          IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = if (file.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
              contentDescription =
                stringResource(
                  if (file.isFavorite) R.string.files_favorite_remove else R.string.files_favorite_add,
                ),
              tint =
                if (file.isFavorite) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = file.name,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text =
          if (file.isDirectory) stringResource(R.string.files_folder_label)
          else ByteFormatter.format(file.sizeBytes),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FileDetailsBottomSheet(
  file: FileNode,
  context: Context,
  onToggleFavorite: () -> Unit,
  onDismiss: () -> Unit,
  sha256: String? = null,
  onComputeSha256: (() -> Unit)? = null,
  onPreview: (() -> Unit)? = null,
  onUploadToCloud: (() -> Unit)? = null,
  onCompressZip: (() -> Unit)? = null,
  onEncryptFile: (() -> Unit)? = null,
  onDecryptFile: (() -> Unit)? = null,
  onRename: (() -> Unit)? = null,
  onCopy: (() -> Unit)? = null,
  onMove: (() -> Unit)? = null,
  onDelete: (() -> Unit)? = null,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        FileThumbnail(file = file)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = file.name,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.files_details_title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(modifier = Modifier.height(10.dp))

      if (file.source != FileSource.TELEGRAM_CLOUD &&
        (onPreview != null || onUploadToCloud != null || onCompressZip != null ||
          onEncryptFile != null || onDecryptFile != null ||
          onRename != null || onCopy != null || onMove != null || onDelete != null)
      ) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (!file.isDirectory) {
            onPreview?.let {
              AssistChip(
                onClick = it,
                label = { Text(stringResource(R.string.files_action_preview)) },
                leadingIcon = { Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(18.dp)) },
              )
            }
            onUploadToCloud?.let {
              AssistChip(
                onClick = it,
                label = { Text(stringResource(R.string.files_action_upload_cloud)) },
                leadingIcon = { Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp)) },
              )
            }
          }
          onCompressZip?.let {
            AssistChip(
              onClick = it,
              label = { Text(stringResource(R.string.files_action_zip)) },
              leadingIcon = { Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
          }
          if (!file.isDirectory) {
            if (file.name.endsWith(".nxenc", ignoreCase = true)) {
              onDecryptFile?.let {
                AssistChip(
                  onClick = it,
                  label = { Text(stringResource(R.string.files_action_decrypt)) },
                  leadingIcon = { Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
              }
            } else {
              onEncryptFile?.let {
                AssistChip(
                  onClick = it,
                  label = { Text(stringResource(R.string.files_action_encrypt)) },
                  leadingIcon = { Icon(Icons.Outlined.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
              }
            }
          }
          onRename?.let {
            AssistChip(
              onClick = it,
              label = { Text(stringResource(R.string.files_action_rename)) },
              leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
          }
          onCopy?.let {
            AssistChip(
              onClick = it,
              label = { Text(stringResource(R.string.files_action_copy)) },
              leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
          }
          onMove?.let {
            AssistChip(
              onClick = it,
              label = { Text(stringResource(R.string.files_action_move)) },
              leadingIcon = { Icon(Icons.Outlined.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
          }
          onDelete?.let {
            AssistChip(
              onClick = it,
              label = { Text(stringResource(R.string.files_action_delete)) },
              leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
      }

      DetailRow(
        label = stringResource(R.string.files_details_size),
        value = if (file.isDirectory) "—" else ByteFormatter.format(file.sizeBytes),
      )
      DetailRow(
        label = stringResource(R.string.files_details_modified),
        value = ByteFormatter.formatTimestamp(file.lastModifiedMillis),
      )
      DetailRow(
        label = stringResource(R.string.files_details_type),
        value = file.mimeType,
      )
      DetailRow(
        label = stringResource(R.string.files_details_source),
        value = file.source.name,
      )
      DetailRow(
        label = stringResource(R.string.files_details_path),
        value = file.uriOrPath,
      )
      if (!file.isDirectory && file.source != FileSource.TELEGRAM_CLOUD) {
        if (!sha256.isNullOrBlank()) {
          DetailRow(
            label = stringResource(R.string.files_sha256_label),
            value = sha256,
          )
        } else if (onComputeSha256 != null) {
          Spacer(modifier = Modifier.height(4.dp))
          AssistChip(
            onClick = onComputeSha256,
            label = { Text(stringResource(R.string.files_compute_sha256)) },
            leadingIcon = { Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp)) },
          )
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(
          onClick = onToggleFavorite,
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
        if (!file.isDirectory && file.source != FileSource.TELEGRAM_CLOUD) {
          Button(
            onClick = { shareLocalFile(context, file) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Rounded.Share,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.files_share))
          }
        }
      }
      Spacer(modifier = Modifier.height(24.dp))
    }
  }
}

@Composable
private fun DetailRow(label: String, value: String) {
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

fun shareLocalFile(context: Context, file: FileNode) {
  shareLocalFiles(context, listOf(file))
}

fun shareLocalFiles(context: Context, files: List<FileNode>) {
  val uris =
    files
      .filter { !it.isDirectory && it.source != FileSource.TELEGRAM_CLOUD }
      .mapNotNull { file ->
        runCatching {
          if (file.uriOrPath.startsWith("content://")) {
            Uri.parse(file.uriOrPath)
          } else {
            FileProvider.getUriForFile(
              context,
              "${context.packageName}.fileprovider",
              File(file.uriOrPath),
            )
          }
        }.getOrNull()
      }
  if (uris.isEmpty()) return

  val intent =
    if (uris.size == 1) {
      Intent(Intent.ACTION_SEND).apply {
        type = files.first().mimeType.ifBlank { "*/*" }
        putExtra(Intent.EXTRA_STREAM, uris.first())
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    } else {
      Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }
  val chooser =
    Intent.createChooser(intent, files.first().name).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  context.startActivity(chooser)
}
