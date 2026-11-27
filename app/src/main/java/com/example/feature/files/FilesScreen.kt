package com.example.feature.files

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.example.core.designsystem.NexDriveLoadingState
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.NexDriveTopHeader
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.SortField
import com.example.domain.ViewLayoutMode
import com.example.feature.home.categoryMetadata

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
  var selectedFile by remember { mutableStateOf<FileNode?>(null) }

  LaunchedEffect(initialCategory) {
    if (initialCategory != null) {
      viewModel.applyCategoryFilter(initialCategory)
    }
  }

  BackHandler(enabled = state.breadcrumbs.size > 1) {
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
    NexDriveTopHeader(
      title = stringResource(R.string.files_title),
      subtitle = state.breadcrumbs.lastOrNull()?.title ?: workspaceLabel,
      onOpenSettings = onNavigateSettings,
    )

    // Storage Root Selector & Action Strip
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

    // Breadcrumb & Sort/Filter Strip
    if (state.breadcrumbs.isNotEmpty()) {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        itemsIndexed(state.breadcrumbs) { index, crumb ->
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
      item {
        FilterChip(
          selected = state.selectedCategory == null,
          onClick = { viewModel.applyCategoryFilter(null) },
          label = { Text(stringResource(R.string.files_filter_all)) },
        )
      }
      items(FileCategory.entries) { category ->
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
            FileNodeRow(
              file = file,
              onClick = {
                if (file.isDirectory) viewModel.openFolder(file)
                else {
                  viewModel.onFileOpened(file)
                  selectedFile = file
                }
              },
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
            FileNodeGridCard(
              file = file,
              onClick = {
                if (file.isDirectory) viewModel.openFolder(file)
                else {
                  viewModel.onFileOpened(file)
                  selectedFile = file
                }
              },
              onToggleFavorite = { viewModel.toggleFavorite(file) },
            )
          }
        }
      }
    }
  }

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

  selectedFile?.let { file ->
    FileDetailsBottomSheet(
      file = file,
      context = context,
      onToggleFavorite = {
        viewModel.toggleFavorite(file)
        selectedFile = null
      },
      onDismiss = { selectedFile = null },
    )
  }
}
