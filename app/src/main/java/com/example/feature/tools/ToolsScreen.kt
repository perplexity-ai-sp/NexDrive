package com.example.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.NexDriveCard
import com.example.core.designsystem.NexDriveLoadingState
import com.example.core.designsystem.NexDriveTopHeader
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ToolsScreen(
  viewModel: ToolsViewModel,
  onNavigateFiles: () -> Unit,
  onNavigateSettings: () -> Unit,
  bottomContentPadding: PaddingValues,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      NexDriveTopHeader(
        title = stringResource(R.string.tools_title),
        onOpenSettings = onNavigateSettings,
      )
    }

    item {
      val overview = state.storageOverview
      if (overview == null) {
        NexDriveLoadingState()
      } else {
        NexDriveCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Analytics, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = stringResource(R.string.tools_analyzer_title),
              style = MaterialTheme.typography.titleLarge,
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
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
                R.string.tools_analyzer_desc,
                ByteFormatter.format(overview.totalBytes),
                ByteFormatter.format(overview.usedBytes),
                ByteFormatter.format(overview.appCacheBytes),
              ),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          state.lastFreedCacheBytes?.let { freed ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = stringResource(R.string.tools_cache_cleared, ByteFormatter.format(freed)),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.tertiary,
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = viewModel::clearAppCache,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("tools_clear_cache_button"),
          ) {
            Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.tools_clear_cache))
          }
        }
      }
    }

    item {
      Text(
        text = stringResource(R.string.tools_section_cleanup),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = 20.dp),
      )
    }

    item {
      Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ToolFeatureCard(
          icon = Icons.Outlined.Storage,
          title = stringResource(R.string.tool_large_files),
          description = stringResource(R.string.tool_large_files_desc),
          badgeText = stringResource(R.string.tools_phase_badge_ready),
          isReady = true,
          onClick = onNavigateFiles,
        )
        ToolFeatureCard(
          icon = Icons.Outlined.ContentCopy,
          title = stringResource(R.string.tool_duplicates),
          description = stringResource(R.string.tool_duplicates_desc),
          badgeText = stringResource(R.string.tools_phase_badge_next, 5),
          isReady = false,
          onClick = null,
        )
        ToolFeatureCard(
          icon = Icons.Outlined.DeleteOutline,
          title = stringResource(R.string.tool_recycle_bin),
          description = stringResource(R.string.tool_recycle_bin_desc, state.recycleBinCount),
          badgeText = stringResource(R.string.tools_phase_badge_next, 5),
          isReady = false,
          onClick = null,
        )
        ToolFeatureCard(
          icon = Icons.Outlined.FolderOff,
          title = stringResource(R.string.tool_empty_folders),
          description = stringResource(R.string.tool_empty_folders_desc),
          badgeText = stringResource(R.string.tools_phase_badge_next, 5),
          isReady = false,
          onClick = null,
        )
      }
    }

    item {
      Text(
        text = stringResource(R.string.tools_section_vault),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = 20.dp),
      )
    }

    item {
      Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ToolFeatureCard(
          icon = Icons.Outlined.FolderZip,
          title = stringResource(R.string.tool_archive_manager),
          description = stringResource(R.string.tool_archive_manager_desc),
          badgeText = stringResource(R.string.tools_phase_badge_next, 5),
          isReady = false,
          onClick = null,
        )
        ToolFeatureCard(
          icon = Icons.Outlined.PhotoLibrary,
          title = stringResource(R.string.tool_smart_gallery),
          description = stringResource(R.string.tool_smart_gallery_desc),
          badgeText = stringResource(R.string.tools_phase_badge_next, 5),
          isReady = false,
          onClick = null,
        )
        ToolFeatureCard(
          icon = Icons.Outlined.Backup,
          title = stringResource(R.string.tool_auto_backup),
          description = stringResource(R.string.tool_auto_backup_desc),
          badgeText = stringResource(R.string.tools_phase_badge_next, 4),
          isReady = false,
          onClick = null,
        )
        ToolFeatureCard(
          icon = Icons.Outlined.Security,
          title = stringResource(R.string.tool_security_vault),
          description = stringResource(R.string.tool_security_vault_desc),
          badgeText = stringResource(R.string.tools_phase_badge_next, 6),
          isReady = false,
          onClick = null,
        )
      }
    }
  }
}

@Composable
private fun ToolFeatureCard(
  icon: ImageVector,
  title: String,
  description: String,
  badgeText: String,
  isReady: Boolean,
  onClick: (() -> Unit)?,
) {
  NexDriveCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Surface(
        shape = RoundedCornerShape(99.dp),
        color =
          if (isReady) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall,
          color =
            if (isReady) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
  }
}
