package com.example.feature.files

import android.content.Intent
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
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
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.designsystem.AudioPlayerSheet
import com.example.core.designsystem.FileDetailsBottomSheet
import com.example.core.designsystem.FileNodeGridCard
import com.example.core.designsystem.FileNodeRow
import com.example.core.designsystem.FilePreviewDialog
import com.example.core.designsystem.NexDriveLoadingState
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.shareLocalFiles
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.SafRootInfo
import com.example.domain.ViewLayoutMode
import com.example.feature.cloud.SortByBottomSheet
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

  var showSearchField by remember { mutableStateOf(false) }
  var showSortSheet by remember { mutableStateOf(false) }
  var showAddMenu by remember { mutableStateOf(false) }
  var showSelectionMoreMenu by remember { mutableStateOf(false) }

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

  Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
      if (state.isSelectionMode) {
        TelefySelectionTopBar(
          selectedCount = state.selectedIds.size,
          onClear = viewModel::clearSelection,
          onSelectAll = viewModel::selectAll,
        )
      } else {
        FilesTelefyHeader(
          title =
            if (state.breadcrumbs.size > 1) state.breadcrumbs.last().title
            else stringResource(R.string.files_title),
          canNavigateBack = state.breadcrumbs.size > 1,
          viewMode = state.viewMode,
          showAddMenu = showAddMenu,
          onBack = { viewModel.navigateUp() },
          onRefresh = { viewModel.reloadCurrentDirectory() },
          onToggleSearch = {
            showSearchField = !showSearchField
            if (!showSearchField) viewModel.updateSearchQuery("")
          },
          onOpenSort = { showSortSheet = true },
          onToggleViewMode = viewModel::toggleViewMode,
          onToggleAddMenu = { showAddMenu = !showAddMenu },
          onNewFolder = {
            showAddMenu = false
            showCreateFolderDialog = true
          },
          onNewFile = {
            showAddMenu = false
            showCreateFileDialog = true
          },
          onImportMedia = {
            showAddMenu = false
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
            )
          },
          onGrantSafFolder = {
            showAddMenu = false
            safLauncher.launch(null)
          },
          onToggleHidden = {
            showAddMenu = false
            viewModel.toggleShowHidden()
          },
          onOpenSettings = {
            showAddMenu = false
            onNavigateSettings()
          },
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

      if (showSearchField || state.searchQuery.isNotEmpty()) {
        OutlinedTextField(
          value = state.searchQuery,
          onValueChange = viewModel::updateSearchQuery,
          placeholder = { Text(stringResource(R.string.search_placeholder), maxLines = 1) },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          trailingIcon = {
            if (state.searchQuery.isNotEmpty()) {
              IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.search_clear))
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 20.dp, vertical = 6.dp)
              .testTag("files_search_input"),
        )
      }

      // Clean Storage Root Selector & Quick SAF access strip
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
      }

      if (state.breadcrumbs.size > 1) {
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

      // Clean Category Chips Row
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
      }

      Spacer(modifier = Modifier.height(4.dp))

      val listBottomPadding =
        bottomContentPadding.calculateBottomPadding() + (if (state.isSelectionMode) 84.dp else 20.dp)

      when {
        state.isLoading -> NexDriveLoadingState()
        state.isPermissionDenied -> {
          Column(modifier = Modifier.padding(20.dp)) {
            NexDriveStateCard(
              icon = Icons.Outlined.Folder,
              title = stringResource(R.string.files_access_title),
              description = stringResource(R.string.files_access_desc),
              actionLabel = stringResource(R.string.files_grant_access_cta),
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
              actionLabel = stringResource(R.string.files_grant_access_cta),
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
                bottom = listBottomPadding,
              ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(
              items = state.items,
              key = { it.id },
              contentType = { if (it.isDirectory) "folder_row" else "file_row" },
            ) { file ->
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
                    if (file.category == FileCategory.AUDIO) {
                      viewModel.openPreview(file)
                    } else {
                      selectedFile = file
                    }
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
                bottom = listBottomPadding,
              ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(
              items = state.items,
              key = { it.id },
              contentType = { if (it.isDirectory) "folder_grid" else "file_grid" },
            ) { file ->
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
                    if (file.category == FileCategory.AUDIO) {
                      viewModel.openPreview(file)
                    } else {
                      selectedFile = file
                    }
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

    // Floating Dark Multi-Select Action Pill Bar at Bottom (Telefy parity)
    if (state.isSelectionMode) {
      Box(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .padding(
              start = 16.dp,
              end = 16.dp,
              bottom = bottomContentPadding.calculateBottomPadding() + 8.dp,
            ),
      ) {
        TelefySelectionBottomPill(
          showMoreMenu = showSelectionMoreMenu,
          onToggleMoreMenu = { showSelectionMoreMenu = !showSelectionMoreMenu },
          onUpload = { viewModel.uploadToCloud(state.selectedItems) },
          onMove = {
            viewModel.openDestinationPicker(
              TransferOperationMode.MOVE,
              state.selectedItems,
              workspaceLabel,
            )
          },
          onCopy = {
            viewModel.openDestinationPicker(
              TransferOperationMode.COPY,
              state.selectedItems,
              workspaceLabel,
            )
          },
          onDelete = { deleteTargets = state.selectedItems },
          onZip = {
            showSelectionMoreMenu = false
            zipTargets = state.selectedItems
          },
          onShare = {
            showSelectionMoreMenu = false
            shareLocalFiles(context, state.selectedItems)
          },
        )
      }
    }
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
    if (preview.file.category == FileCategory.AUDIO) {
      val audioPlaylist =
        remember(state.items) {
          state.items.filter { !it.isDirectory && it.category == FileCategory.AUDIO }
        }
      AudioPlayerSheet(
        initialTrack = preview.file,
        playlist = audioPlaylist,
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
private fun FilesTelefyHeader(
  title: String,
  canNavigateBack: Boolean,
  viewMode: ViewLayoutMode,
  showAddMenu: Boolean,
  onBack: () -> Unit,
  onRefresh: () -> Unit,
  onToggleSearch: () -> Unit,
  onOpenSort: () -> Unit,
  onToggleViewMode: () -> Unit,
  onToggleAddMenu: () -> Unit,
  onNewFolder: () -> Unit,
  onNewFile: () -> Unit,
  onImportMedia: () -> Unit,
  onGrantSafFolder: () -> Unit,
  onToggleHidden: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (canNavigateBack) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          IconButton(
            onClick = onBack,
            modifier = Modifier.size(40.dp).minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(R.string.cd_back),
              modifier = Modifier.size(20.dp),
            )
          }
        }
        Spacer(modifier = Modifier.width(10.dp))
      }
      Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilesHeaderCircleButton(
        onClick = onToggleSearch,
        icon = Icons.Outlined.Search,
        contentDescription = stringResource(R.string.search_title),
        testTag = "files_search_toggle",
      )
      FilesHeaderCircleButton(
        onClick = onOpenSort,
        icon = Icons.AutoMirrored.Outlined.Sort,
        contentDescription = stringResource(R.string.sort_by_title),
        testTag = "files_sort_button",
      )
      FilesHeaderCircleButton(
        onClick = onToggleViewMode,
        icon =
          if (viewMode == ViewLayoutMode.LIST) Icons.Outlined.GridView
          else Icons.Outlined.ViewList,
        contentDescription =
          stringResource(
            if (viewMode == ViewLayoutMode.LIST) R.string.files_toggle_grid
            else R.string.files_toggle_list,
          ),
        testTag = "toggle_view_mode_button",
      )
      FilesHeaderCircleButton(
        onClick = onRefresh,
        icon = Icons.Outlined.Refresh,
        contentDescription = stringResource(R.string.files_refresh),
        testTag = "refresh_files_button",
      )
      Box {
        FilesHeaderCircleButton(
          onClick = onToggleAddMenu,
          icon = Icons.Outlined.Add,
          contentDescription = stringResource(R.string.files_new_menu),
          testTag = "files_add_menu_button",
        )
        DropdownMenu(
          expanded = showAddMenu,
          onDismissRequest = onToggleAddMenu,
        ) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.files_create_folder)) },
            leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) },
            onClick = onNewFolder,
            modifier = Modifier.testTag("create_folder_button"),
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.files_create_file)) },
            leadingIcon = { Icon(Icons.Outlined.NoteAdd, contentDescription = null) },
            onClick = onNewFile,
            modifier = Modifier.testTag("create_file_button"),
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.files_import_media)) },
            leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
            onClick = onImportMedia,
            modifier = Modifier.testTag("import_media_button"),
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.files_grant_folder)) },
            leadingIcon = { Icon(Icons.Outlined.LockOpen, contentDescription = null) },
            onClick = onGrantSafFolder,
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.files_show_hidden)) },
            leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
            onClick = onToggleHidden,
            modifier = Modifier.testTag("toggle_hidden_button"),
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.nav_settings)) },
            leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
            onClick = onOpenSettings,
            modifier = Modifier.testTag("open_settings_button"),
          )
        }
      }
    }
  }
}

@Composable
private fun FilesHeaderCircleButton(
  onClick: () -> Unit,
  icon: ImageVector,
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
private fun TelefySelectionTopBar(
  selectedCount: Int,
  onClear: () -> Unit,
  onSelectAll: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        IconButton(
          onClick = onClear,
          modifier = Modifier.size(40.dp).minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.files_clear_selection),
          )
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = stringResource(R.string.files_selected_count, selectedCount),
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
      )
    }

    Surface(
      shape = RoundedCornerShape(99.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier =
        Modifier.clip(RoundedCornerShape(99.dp))
          .clickable(onClick = onSelectAll),
    ) {
      Text(
        text = stringResource(R.string.files_select_all),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
      )
    }
  }
}

@Composable
private fun TelefySelectionBottomPill(
  showMoreMenu: Boolean,
  onToggleMoreMenu: () -> Unit,
  onUpload: () -> Unit,
  onMove: () -> Unit,
  onCopy: () -> Unit,
  onDelete: () -> Unit,
  onZip: () -> Unit,
  onShare: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(26.dp),
    color = Color(0xFF141416),
    contentColor = Color.White,
    shadowElevation = 10.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SelectionBottomAction(
        icon = Icons.Outlined.CloudUpload,
        label = stringResource(R.string.cloud_upload_cta),
        onClick = onUpload,
        modifier = Modifier.weight(1f),
      )
      SelectionBottomAction(
        icon = Icons.Outlined.DriveFileMove,
        label = stringResource(R.string.files_action_move),
        onClick = onMove,
        modifier = Modifier.weight(1f),
      )
      SelectionBottomAction(
        icon = Icons.Outlined.ContentCopy,
        label = stringResource(R.string.files_action_copy),
        onClick = onCopy,
        modifier = Modifier.weight(1f),
      )
      SelectionBottomAction(
        icon = Icons.Outlined.DeleteOutline,
        label = stringResource(R.string.files_action_delete),
        onClick = onDelete,
        modifier = Modifier.weight(1f),
      )
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        SelectionBottomAction(
          icon = Icons.Outlined.MoreVert,
          label = stringResource(R.string.files_more_actions),
          onClick = onToggleMoreMenu,
          modifier = Modifier.fillMaxWidth(),
        )
        DropdownMenu(
          expanded = showMoreMenu,
          onDismissRequest = onToggleMoreMenu,
        ) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.files_action_zip)) },
            leadingIcon = { Icon(Icons.Outlined.FolderZip, contentDescription = null) },
            onClick = onZip,
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.files_share)) },
            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
            onClick = onShare,
          )
        }
      }
    }
  }
}

@Composable
private fun SelectionBottomAction(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 4.dp, horizontal = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = Color.White,
      modifier = Modifier.size(20.dp),
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = Color.White.copy(alpha = 0.85f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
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
