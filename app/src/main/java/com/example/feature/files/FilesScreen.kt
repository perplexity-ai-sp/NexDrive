package com.example.feature.files

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.designsystem.FileDetailsBottomSheet
import com.example.core.designsystem.FileNodeGridCard
import com.example.core.designsystem.FileNodeRow
import com.example.core.designsystem.FilePreviewDialog
import com.example.core.designsystem.NexDriveLoadingState
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.NexDriveTopHeader
import com.example.core.designsystem.shareLocalFiles
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.SafRootInfo
import com.example.domain.SortField
import com.example.domain.ViewLayoutMode
import com.example.feature.home.categoryMetadata

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
  viewModel: FilesViewModel,
  initialCategory: FileCategory?,
  onNavigateSettings: () -> Unit,
  bottomContentPadding: PaddingValues,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val workspaceLabel = stringResource(R.string.files_workspace_name)

  var showCreateFolderDialog by remember { mutableStateOf(false) }
  var newFolderName by remember { mutableStateOf("") }

  var showCreateFileDialog by remember { mutableStateOf(false) }
  var newFileName by remember { mutableStateOf("") }
  var newFileContent by remember { mutableStateOf("") }

  var renameTarget by remember { mutableStateOf<FileNode?>(null) }
  var renameValue by remember { mutableStateOf("") }

  var deleteTargets by remember { mutableStateOf<List<FileNode>?>(null) }
  var moveToTrashChecked by remember { mutableStateOf(true) }

  var selectedFile by remember { mutableStateOf<FileNode?>(null) }
  var zipTargets by remember { mutableStateOf<List<FileNode>?>(null) }
  var vaultTarget by remember { mutableStateOf<Pair<FileNode, Boolean>?>(null) }

  LaunchedEffect(initialCategory) {
    if (initialCategory != null) {
      viewModel.applyCategoryFilter(initialCategory)
    }
  }

  BackHandler(enabled = state.isSelectionMode || state.breadcrumbs.size > 1) {
    viewModel.navigateUp()
  }

  val safLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        runCatching {
          val flags =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
          context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        val docName =
          DocumentFile.fromTreeUri(context, uri)?.name
            ?: uri.lastPathSegment?.substringAfterLast(':')
            ?: "External Storage"
        viewModel.registerSafRoot(uri, docName)
      }
    }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        viewModel.importMedia(uri)
      }
    }

  Column(modifier = Modifier.fillMaxSize()) {
    if (state.isSelectionMode) {
      SelectionActionHeader(
        selectedCount = state.selectedIds.size,
        onClear = viewModel::clearSelection,
        onSelectAll = viewModel::selectAll,
        onCopy = {
          viewModel.openDestinationPicker(
            TransferOperationMode.COPY,
            state.selectedItems,
            workspaceLabel,
          )
        },
        onMove = {
          viewModel.openDestinationPicker(
            TransferOperationMode.MOVE,
            state.selectedItems,
            workspaceLabel,
          )
        },
        onZip = { zipTargets = state.selectedItems },
        onUpload = { viewModel.uploadToCloud(state.selectedItems) },
        onDelete = { deleteTargets = state.selectedItems },
        onShare = { shareLocalFiles(context, state.selectedItems) },
      )
    } else {
      NexDriveTopHeader(
        title = stringResource(R.string.files_title),
        subtitle = state.breadcrumbs.lastOrNull()?.title ?: workspaceLabel,
        onOpenSettings = onNavigateSettings,
      )
    }

    state.operationBanner?.let { banner ->
      Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = banner,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = viewModel::dismissBanner) {
            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
          }
        }
      }
    }

    // Storage Root Selector & Creation Action Strip
    LazyRow(
      contentPadding = PaddingValues(horizontal = 20.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item {
        FilterChip(
          selected = state.activeRootUri == null,
          onClick = { viewModel.selectWorkspace(workspaceLabel) },
          label = { Text(workspaceLabel) },
          modifier = Modifier.testTag("root_workspace_chip"),
        )
      }
      items(state.safRoots, key = { it.uriString }) { root ->
        FilterChip(
          selected = state.activeRootUri == root.uriString,
          onClick = { viewModel.selectSafRoot(root) },
          label = { Text(root.displayName) },
        )
      }
      item {
        AssistChip(
          onClick = { safLauncher.launch(null) },
          label = { Text(stringResource(R.string.files_grant_folder)) },
          leadingIcon = { Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp)) },
          modifier = Modifier.testTag("grant_saf_folder_button"),
        )
      }
      item {
        AssistChip(
          onClick = { showCreateFolderDialog = true },
          label = { Text(stringResource(R.string.files_create_folder)) },
          leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp)) },
          modifier = Modifier.testTag("create_folder_button"),
        )
      }
      item {
        AssistChip(
          onClick = { showCreateFileDialog = true },
          label = { Text(stringResource(R.string.files_create_file)) },
          leadingIcon = { Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp)) },
          modifier = Modifier.testTag("create_file_button"),
        )
      }
      item {
        AssistChip(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
            )
          },
          label = { Text(stringResource(R.string.files_import_media)) },
          leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) },
          modifier = Modifier.testTag("import_media_button"),
        )
      }
    }

    // Inline Search & Layout / Hidden Controls
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OutlinedTextField(
        value = state.searchQuery,
        onValueChange = viewModel::updateSearchQuery,
        placeholder = { Text(stringResource(R.string.search_placeholder), maxLines = 1) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.weight(1f).testTag("files_search_input"),
      )
      IconButton(
        onClick = viewModel::toggleViewMode,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_view_mode_button"),
      ) {
        Icon(
          imageVector =
            if (state.viewMode == ViewLayoutMode.LIST) Icons.Outlined.GridView
            else Icons.Outlined.ViewList,
          contentDescription =
            stringResource(
              if (state.viewMode == ViewLayoutMode.LIST) R.string.files_toggle_grid
              else R.string.files_toggle_list,
            ),
        )
      }
      IconButton(
        onClick = viewModel::toggleShowHidden,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_hidden_button"),
      ) {
        Icon(
          imageVector =
            if (state.showHidden) Icons.Outlined.Visibility
            else Icons.Outlined.VisibilityOff,
          contentDescription = stringResource(R.string.files_show_hidden),
        )
      }
      IconButton(
        onClick = { viewModel.reloadCurrentDirectory() },
        modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_files_button"),
      ) {
        Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.files_refresh))
      }
    }

    if (state.breadcrumbs.isNotEmpty()) {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        itemsIndexed(state.breadcrumbs, key = { idx, crumb -> "${idx}_${crumb.uriOrPath}" }) { index, crumb ->
          TextButton(onClick = { viewModel.navigateBreadcrumb(index) }) {
            Text(text = crumb.title, style = MaterialTheme.typography.labelLarge)
          }
          if (index < state.breadcrumbs.lastIndex) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item(key = "filter_all") {
        FilterChip(
          selected = state.selectedCategory == null,
          onClick = { viewModel.applyCategoryFilter(null) },
          label = { Text(stringResource(R.string.files_filter_all)) },
        )
      }
      items(FileCategory.entries, key = { it.name }) { category ->
        val (labelRes, _) = categoryMetadata(category)
        FilterChip(
          selected = state.selectedCategory == category,
          onClick = {
            viewModel.applyCategoryFilter(if (state.selectedCategory == category) null else category)
          },
          label = { Text(stringResource(labelRes)) },
        )
      }
      item {
        AssistChip(
          onClick = { viewModel.setSort(SortField.NAME) },
          label = { Text(stringResource(R.string.files_sort_name)) },
        )
      }
      item {
        AssistChip(
          onClick = { viewModel.setSort(SortField.DATE) },
          label = { Text(stringResource(R.string.files_sort_date)) },
        )
      }
      item {
        AssistChip(
          onClick = { viewModel.setSort(SortField.SIZE) },
          label = { Text(stringResource(R.string.files_sort_size)) },
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    when {
      state.isLoading -> NexDriveLoadingState()
      state.isPermissionDenied -> {
        Column(modifier = Modifier.padding(20.dp)) {
          NexDriveStateCard(
            icon = Icons.Outlined.LockOpen,
            title = stringResource(R.string.files_permission_title),
            description = stringResource(R.string.files_permission_desc),
            actionLabel = stringResource(R.string.files_grant_folder),
            onAction = { safLauncher.launch(null) },
            actionTestTag = "permission_grant_saf_button",
          )
        }
      }
      state.errorMessage != null -> {
        Column(modifier = Modifier.padding(20.dp)) {
          NexDriveStateCard(
            icon = Icons.Outlined.ErrorOutline,
            title = stringResource(R.string.files_error_title),
            description = state.errorMessage.orEmpty(),
            actionLabel = stringResource(R.string.files_retry),
            onAction = { viewModel.reloadCurrentDirectory() },
          )
        }
      }
      state.items.isEmpty() -> {
        Column(modifier = Modifier.padding(20.dp)) {
          NexDriveStateCard(
            icon = Icons.Outlined.FolderOpen,
            title = stringResource(R.string.files_empty_folder_title),
            description = stringResource(R.string.files_empty_folder_desc),
            actionLabel = stringResource(R.string.files_grant_folder),
            onAction = { safLauncher.launch(null) },
          )
        }
      }
      state.viewMode == ViewLayoutMode.LIST -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding =
            PaddingValues(
              start = 20.dp,
              end = 20.dp,
              top = 4.dp,
              bottom = bottomContentPadding.calculateBottomPadding() + 20.dp,
            ),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(state.items, key = { it.id }) { file ->
            val isSelected = file.id in state.selectedIds
            FileNodeRow(
              file = file,
              isSelected = isSelected,
              onClick = {
                if (state.isSelectionMode) {
                  viewModel.toggleSelection(file.id)
                } else if (file.isDirectory) {
                  viewModel.openFolder(file)
                } else {
                  viewModel.onFileOpened(file)
                  selectedFile = file
                }
              },
              onLongClick = { viewModel.toggleSelection(file.id) },
              onToggleFavorite = { viewModel.toggleFavorite(file) },
            )
          }
        }
      }
      else -> {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 152.dp),
          modifier = Modifier.fillMaxSize(),
          contentPadding =
            PaddingValues(
              start = 20.dp,
              end = 20.dp,
              top = 4.dp,
              bottom = bottomContentPadding.calculateBottomPadding() + 20.dp,
            ),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(state.items, key = { it.id }) { file ->
            val isSelected = file.id in state.selectedIds
            FileNodeGridCard(
              file = file,
              isSelected = isSelected,
              onClick = {
                if (state.isSelectionMode) {
                  viewModel.toggleSelection(file.id)
                } else if (file.isDirectory) {
                  viewModel.openFolder(file)
                } else {
                  viewModel.onFileOpened(file)
                  selectedFile = file
                }
              },
              onLongClick = { viewModel.toggleSelection(file.id) },
              onToggleFavorite = { viewModel.toggleFavorite(file) },
            )
          }
        }
      }
    }
  }

  // Create Folder Dialog
  if (showCreateFolderDialog) {
    AlertDialog(
      onDismissRequest = { showCreateFolderDialog = false },
      title = { Text(stringResource(R.string.files_dialog_new_folder_title)) },
      text = {
        OutlinedTextField(
          value = newFolderName,
          onValueChange = { newFolderName = it },
          label = { Text(stringResource(R.string.files_dialog_folder_name_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new_folder_name_input"),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (newFolderName.isNotBlank()) {
              viewModel.createFolder(newFolderName)
              newFolderName = ""
              showCreateFolderDialog = false
            }
          },
          modifier = Modifier.testTag("confirm_create_folder_button"),
        ) {
          Text(stringResource(R.string.files_dialog_create))
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateFolderDialog = false }) {
          Text(stringResource(R.string.files_dialog_cancel))
        }
      },
    )
  }

  // Create Text File Dialog
  if (showCreateFileDialog) {
    AlertDialog(
      onDismissRequest = { showCreateFileDialog = false },
      title = { Text(stringResource(R.string.files_dialog_new_file_title)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = newFileName,
            onValueChange = { newFileName = it },
            label = { Text(stringResource(R.string.files_dialog_file_name_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("new_file_name_input"),
          )
          OutlinedTextField(
            value = newFileContent,
            onValueChange = { newFileContent = it },
            label = { Text("Content") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (newFileName.isNotBlank()) {
              viewModel.createFile(newFileName, newFileContent)
              newFileName = ""
              newFileContent = ""
              showCreateFileDialog = false
            }
          },
          modifier = Modifier.testTag("confirm_create_file_button"),
        ) {
          Text(stringResource(R.string.files_dialog_create))
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateFileDialog = false }) {
          Text(stringResource(R.string.files_dialog_cancel))
        }
      },
    )
  }

  // Rename Dialog
  renameTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { renameTarget = null },
      title = { Text(stringResource(R.string.files_dialog_rename_title)) },
      text = {
        OutlinedTextField(
          value = renameValue,
          onValueChange = { renameValue = it },
          label = { Text(stringResource(R.string.files_dialog_rename_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("rename_input"),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (renameValue.isNotBlank()) {
              viewModel.renameItem(target, renameValue)
              renameTarget = null
            }
          },
          modifier = Modifier.testTag("confirm_rename_button"),
        ) {
          Text(stringResource(R.string.files_dialog_save))
        }
      },
      dismissButton = {
        TextButton(onClick = { renameTarget = null }) {
          Text(stringResource(R.string.files_dialog_cancel))
        }
      },
    )
  }

  // Delete Confirmation Dialog
  deleteTargets?.let { targets ->
    AlertDialog(
      onDismissRequest = { deleteTargets = null },
      title = { Text(stringResource(R.string.files_delete_title, targets.size)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(stringResource(R.string.files_delete_desc))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.files_move_to_trash_option),
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            Switch(
              checked = moveToTrashChecked,
              onCheckedChange = { moveToTrashChecked = it },
            )
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.deleteItems(targets, moveToTrashChecked)
            deleteTargets = null
          },
          modifier = Modifier.testTag("confirm_delete_button"),
        ) {
          Text(
            text = stringResource(R.string.files_delete_confirm),
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { deleteTargets = null }) {
          Text(stringResource(R.string.files_dialog_cancel))
        }
      },
    )
  }

  // Destination Picker Bottom Sheet for Copy / Move
  state.destinationPicker?.let { picker ->
    DestinationPickerSheet(
      picker = picker,
      safRoots = state.safRoots,
      workspaceLabel = workspaceLabel,
      onSelectRoot = viewModel::selectPickerRoot,
      onEnterFolder = viewModel::enterPickerFolder,
      onNavigateBreadcrumb = viewModel::navigatePickerBreadcrumb,
      onConfirm = viewModel::confirmDestinationOperation,
      onDismiss = viewModel::dismissDestinationPicker,
    )
  }

  // File Details & Single-Item Actions Sheet
  selectedFile?.let { file ->
    FileDetailsBottomSheet(
      file = file,
      context = context,
      sha256 = state.sha256Cache[file.id],
      onComputeSha256 = { viewModel.computeSha256(file) },
      onPreview = {
        viewModel.openPreview(file)
        selectedFile = null
      },
      onUploadToCloud = {
        viewModel.uploadToCloud(listOf(file))
        selectedFile = null
      },
      onCompressZip = {
        zipTargets = listOf(file)
        selectedFile = null
      },
      onEncryptFile = {
        vaultTarget = file to false
        selectedFile = null
      },
      onDecryptFile = {
        vaultTarget = file to true
        selectedFile = null
      },
      onToggleFavorite = {
        viewModel.toggleFavorite(file)
        selectedFile = null
      },
      onRename = {
        renameValue = file.name
        renameTarget = file
        selectedFile = null
      },
      onCopy = {
        viewModel.openDestinationPicker(TransferOperationMode.COPY, listOf(file), workspaceLabel)
        selectedFile = null
      },
      onMove = {
        viewModel.openDestinationPicker(TransferOperationMode.MOVE, listOf(file), workspaceLabel)
        selectedFile = null
      },
      onDelete = {
        deleteTargets = listOf(file)
        selectedFile = null
      },
      onDismiss = { selectedFile = null },
    )
  }

  zipTargets?.let { targets ->
    val defaultZip =
      if (targets.size == 1) "${targets.first().name.substringBeforeLast('.')}.zip"
      else "nexdrive_archive.zip"
    CreateZipDialog(
      defaultName = defaultZip,
      onConfirm = { archiveName ->
        viewModel.compressToZip(targets, archiveName)
        zipTargets = null
      },
      onDismiss = { zipTargets = null },
    )
  }

  vaultTarget?.let { (targetFile, isDecrypt) ->
    VaultPassphraseDialog(
      file = targetFile,
      isDecrypt = isDecrypt,
      onConfirm = { passphrase ->
        if (isDecrypt) {
          viewModel.decryptFile(targetFile, passphrase)
        } else {
          viewModel.encryptFile(targetFile, passphrase)
        }
        vaultTarget = null
      },
      onDismiss = { vaultTarget = null },
    )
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

@Composable
private fun SelectionActionHeader(
  selectedCount: Int,
  onClear: () -> Unit,
  onSelectAll: () -> Unit,
  onCopy: () -> Unit,
  onMove: () -> Unit,
  onZip: () -> Unit,
  onUpload: () -> Unit,
  onDelete: () -> Unit,
  onShare: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClear, modifier = Modifier.minimumInteractiveComponentSize()) {
          Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.files_clear_selection))
        }
        Text(
          text = stringResource(R.string.files_selected_count, selectedCount),
          style = MaterialTheme.typography.titleMedium,
        )
      }
      LazyRow(verticalAlignment = Alignment.CenterVertically) {
        item {
          IconButton(onClick = onSelectAll, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.files_select_all))
          }
        }
        item {
          IconButton(onClick = onUpload, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Outlined.CloudUpload, contentDescription = stringResource(R.string.files_action_upload_cloud))
          }
        }
        item {
          IconButton(onClick = onZip, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Outlined.FolderZip, contentDescription = stringResource(R.string.files_action_zip))
          }
        }
        item {
          IconButton(onClick = onCopy, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.files_action_copy))
          }
        }
        item {
          IconButton(onClick = onMove, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Outlined.DriveFileMove, contentDescription = stringResource(R.string.files_action_move))
          }
        }
        item {
          IconButton(onClick = onShare, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.files_share))
          }
        }
        item {
          IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.files_action_delete))
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DestinationPickerSheet(
  picker: DestinationPickerState,
  safRoots: List<SafRootInfo>,
  workspaceLabel: String,
  onSelectRoot: (String?, String) -> Unit,
  onEnterFolder: (FileNode) -> Unit,
  onNavigateBreadcrumb: (Int) -> Unit,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
      Text(
        text =
          stringResource(
            if (picker.mode == TransferOperationMode.COPY) R.string.files_destination_copy_title
            else R.string.files_destination_move_title,
          ),
        style = MaterialTheme.typography.titleLarge,
      )
      Spacer(modifier = Modifier.height(10.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(
            selected = picker.breadcrumbs.firstOrNull()?.uriOrPath.isNullOrBlank(),
            onClick = { onSelectRoot(null, workspaceLabel) },
            label = { Text(workspaceLabel) },
          )
        }
        items(safRoots, key = { it.uriString }) { root ->
          FilterChip(
            selected = picker.breadcrumbs.firstOrNull()?.uriOrPath == root.uriString,
            onClick = { onSelectRoot(root.uriString, root.displayName) },
            label = { Text(root.displayName) },
          )
        }
      }
      LazyRow(verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(picker.breadcrumbs, key = { idx, crumb -> "pick_${idx}_${crumb.uriOrPath}" }) { idx, crumb ->
          TextButton(onClick = { onNavigateBreadcrumb(idx) }) {
            Text(crumb.title)
          }
          if (idx < picker.breadcrumbs.lastIndex) {
            Icon(
              Icons.AutoMirrored.Outlined.KeyboardArrowRight,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(modifier = Modifier.height(8.dp))
      if (picker.isLoading) {
        NexDriveLoadingState()
      } else if (picker.subfolders.isEmpty()) {
        Text(
          text = stringResource(R.string.files_empty_folder_title),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 16.dp),
        )
      } else {
        LazyColumn(
          modifier = Modifier.height(200.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(picker.subfolders, key = { it.id }) { folder ->
            Surface(
              modifier = Modifier.fillMaxWidth().clickable { onEnterFolder(folder) },
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Outlined.Folder, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = folder.name, style = MaterialTheme.typography.titleMedium)
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      Button(
        onClick = onConfirm,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("confirm_destination_button"),
      ) {
        Text(
          text =
            stringResource(
              if (picker.mode == TransferOperationMode.COPY) R.string.files_copy_here
              else R.string.files_move_here,
            ),
        )
      }
      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}
