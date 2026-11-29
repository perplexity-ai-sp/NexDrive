package com.example.feature.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.designsystem.AudioPlayerSheet
import com.example.core.designsystem.FileDetailsBottomSheet
import com.example.core.designsystem.FileNodeRow
import com.example.core.designsystem.FilePreviewDialog
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.NexDriveTopHeader
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.SearchScope
import com.example.domain.SearchSizeFilter
import com.example.domain.SortField
import com.example.feature.home.categoryMetadata

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
  viewModel: SearchViewModel,
  onNavigateSettings: () -> Unit,
  bottomContentPadding: PaddingValues,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var selectedFile by remember { mutableStateOf<FileNode?>(null) }

  val hasActiveFilter =
    state.query.isNotBlank() ||
      state.categoryFilter != null ||
      state.sizeFilter != SearchSizeFilter.ANY

  Column(modifier = Modifier.fillMaxSize()) {
    NexDriveTopHeader(
      title = stringResource(R.string.search_title),
      onOpenSettings = onNavigateSettings,
    )

    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
      OutlinedTextField(
        value = state.query,
        onValueChange = viewModel::updateQuery,
        placeholder = { Text(stringResource(R.string.search_placeholder)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
          if (state.query.isNotEmpty()) {
            IconButton(
              onClick = { viewModel.updateQuery("") },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.search_clear))
            }
          }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
        shape = RoundedCornerShape(99.dp),
        modifier = Modifier.fillMaxWidth().testTag("global_search_input"),
      )

      Spacer(modifier = Modifier.height(10.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(
            selected = state.scope == SearchScope.ALL,
            onClick = { viewModel.setScope(SearchScope.ALL) },
            label = { Text(stringResource(R.string.search_scope_all)) },
          )
        }
        item {
          FilterChip(
            selected = state.scope == SearchScope.LOCAL,
            onClick = { viewModel.setScope(SearchScope.LOCAL) },
            label = { Text(stringResource(R.string.search_scope_local)) },
          )
        }
        item {
          FilterChip(
            selected = state.scope == SearchScope.CLOUD,
            onClick = { viewModel.setScope(SearchScope.CLOUD) },
            label = { Text(stringResource(R.string.search_scope_cloud)) },
          )
        }
        items(FileCategory.entries) { category ->
          val (labelRes, _) = categoryMetadata(category)
          FilterChip(
            selected = state.categoryFilter == category,
            onClick = {
              viewModel.setCategoryFilter(if (state.categoryFilter == category) null else category)
            },
            label = { Text(stringResource(labelRes)) },
          )
        }
      }

      if (hasActiveFilter) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            FilterChip(
              selected = state.sizeFilter == SearchSizeFilter.ANY,
              onClick = { viewModel.setSizeFilter(SearchSizeFilter.ANY) },
              label = { Text(stringResource(R.string.search_filter_size_any)) },
            )
          }
          item {
            FilterChip(
              selected = state.sizeFilter == SearchSizeFilter.UNDER_1MB,
              onClick = { viewModel.setSizeFilter(SearchSizeFilter.UNDER_1MB) },
              label = { Text(stringResource(R.string.search_filter_size_small)) },
            )
          }
          item {
            FilterChip(
              selected = state.sizeFilter == SearchSizeFilter.BETWEEN_1_50MB,
              onClick = { viewModel.setSizeFilter(SearchSizeFilter.BETWEEN_1_50MB) },
              label = { Text(stringResource(R.string.search_filter_size_medium)) },
            )
          }
          item {
            FilterChip(
              selected = state.sizeFilter == SearchSizeFilter.OVER_50MB,
              onClick = { viewModel.setSizeFilter(SearchSizeFilter.OVER_50MB) },
              label = { Text(stringResource(R.string.search_filter_size_large)) },
            )
          }
          item {
            FilterChip(
              selected = state.sortField == SortField.DATE,
              onClick = { viewModel.setSortField(SortField.DATE) },
              label = { Text(stringResource(R.string.files_sort_date)) },
            )
          }
          item {
            FilterChip(
              selected = state.sortField == SortField.NAME,
              onClick = { viewModel.setSortField(SortField.NAME) },
              label = { Text(stringResource(R.string.files_sort_name)) },
            )
          }
          item {
            FilterChip(
              selected = state.sortField == SortField.SIZE,
              onClick = { viewModel.setSortField(SortField.SIZE) },
              label = { Text(stringResource(R.string.files_sort_size)) },
            )
          }
          item {
            FilterChip(
              selected = state.sortField == SortField.TYPE,
              onClick = { viewModel.setSortField(SortField.TYPE) },
              label = { Text(stringResource(R.string.files_sort_type)) },
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    when {
      !hasActiveFilter -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding =
            PaddingValues(
              start = 20.dp,
              end = 20.dp,
              bottom = bottomContentPadding.calculateBottomPadding() + 20.dp,
            ),
          verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
          if (state.recentSearches.isNotEmpty()) {
            item {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = stringResource(R.string.search_recent_title),
                  style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClick = viewModel::clearHistory) {
                  Text(stringResource(R.string.search_clear_history))
                }
              }
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                state.recentSearches.forEach { query ->
                  AssistChip(
                    onClick = { viewModel.selectRecentQuery(query) },
                    label = { Text(query) },
                    leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                  )
                }
              }
            }
          }
          item {
            Column(
              modifier = Modifier.fillMaxWidth().padding(top = 56.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(
                modifier =
                  Modifier.size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Outlined.Search,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(32.dp),
                )
              }
              Spacer(modifier = Modifier.height(16.dp))
              Text(
                text = stringResource(R.string.search_idle_simple_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = stringResource(R.string.search_idle_simple_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }
      state.results.isEmpty() -> {
        Column(modifier = Modifier.padding(20.dp)) {
          NexDriveStateCard(
            icon = Icons.Outlined.SearchOff,
            title = stringResource(R.string.search_no_results_title),
            description = stringResource(R.string.search_no_results_desc),
          )
        }
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding =
            PaddingValues(
              start = 20.dp,
              end = 20.dp,
              bottom = bottomContentPadding.calculateBottomPadding() + 20.dp,
            ),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(state.results, key = { it.id }, contentType = { if (it.isDirectory) "folder_row" else "file_row" }) { file ->
            FileNodeRow(
              file = file,
              onClick = {
                viewModel.onOpenFile(file)
                viewModel.submitSearch()
                if (!file.isDirectory && file.category == FileCategory.AUDIO) {
                  viewModel.openPreview(file)
                } else {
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

  selectedFile?.let { file ->
    FileDetailsBottomSheet(
      file = file,
      context = context,
      onPreview = {
        viewModel.openPreview(file)
        selectedFile = null
      },
      onToggleFavorite = {
        viewModel.toggleFavorite(file)
        selectedFile = null
      },
      onDismiss = { selectedFile = null },
    )
  }

  state.previewState?.let { preview ->
    if (preview.file.category == FileCategory.AUDIO) {
      val playlist =
        remember(state.results) {
          state.results.filter { !it.isDirectory && it.category == FileCategory.AUDIO }
        }
      AudioPlayerSheet(
        initialTrack = preview.file,
        playlist = playlist,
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
