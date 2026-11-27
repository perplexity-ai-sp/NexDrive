package com.example.feature.search

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.designsystem.FileDetailsBottomSheet
import com.example.core.designsystem.FileNodeRow
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.NexDriveTopHeader
import com.example.domain.FileNode
import com.example.domain.SearchScope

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
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().testTag("global_search_input"),
      )

      Spacer(modifier = Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = state.scope == SearchScope.ALL,
          onClick = { viewModel.setScope(SearchScope.ALL) },
          label = { Text(stringResource(R.string.search_scope_all)) },
        )
        FilterChip(
          selected = state.scope == SearchScope.LOCAL,
          onClick = { viewModel.setScope(SearchScope.LOCAL) },
          label = { Text(stringResource(R.string.search_scope_local)) },
        )
        FilterChip(
          selected = state.scope == SearchScope.CLOUD,
          onClick = { viewModel.setScope(SearchScope.CLOUD) },
          label = { Text(stringResource(R.string.search_scope_cloud)) },
        )
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    when {
      state.query.isBlank() -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding =
            PaddingValues(
              start = 20.dp,
              end = 20.dp,
              bottom = bottomContentPadding.calculateBottomPadding() + 20.dp,
            ),
          verticalArrangement = Arrangement.spacedBy(14.dp),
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
            NexDriveStateCard(
              icon = Icons.Outlined.Search,
              title = stringResource(R.string.search_idle_title),
              description = stringResource(R.string.search_idle_desc),
            )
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
          items(state.results, key = { it.id }) { file ->
            FileNodeRow(
              file = file,
              onClick = {
                viewModel.onOpenFile(file)
                viewModel.submitSearch()
                selectedFile = file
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
      onToggleFavorite = {
        viewModel.toggleFavorite(file)
        selectedFile = null
      },
      onDismiss = { selectedFile = null },
    )
  }
}
