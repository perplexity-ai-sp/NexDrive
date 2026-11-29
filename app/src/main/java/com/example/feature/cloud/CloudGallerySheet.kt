package com.example.feature.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.iconForFile
import com.example.domain.CloudFileItem
import com.example.domain.FileCategory
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class GalleryMediaFilter {
  ALL,
  PHOTOS,
  VIDEOS,
}

@Composable
fun CloudGalleryDialog(
  files: List<CloudFileItem>,
  thumbnailPaths: Map<String, String>,
  onSelectFile: (CloudFileItem) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var mediaFilter by remember { mutableStateOf(GalleryMediaFilter.ALL) }

  val mediaFiles = remember(files, mediaFilter) {
    files
      .filter { file ->
        when (mediaFilter) {
          GalleryMediaFilter.ALL ->
            file.category == FileCategory.IMAGES || file.category == FileCategory.VIDEOS
          GalleryMediaFilter.PHOTOS -> file.category == FileCategory.IMAGES
          GalleryMediaFilter.VIDEOS -> file.category == FileCategory.VIDEOS
        }
      }
      .sortedByDescending { it.updatedAtMillis }
  }

  val groupedByMonth = remember(mediaFiles) {
    val formatter = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    mediaFiles.groupBy { item ->
      formatter.format(Date(item.updatedAtMillis.coerceAtLeast(1L)))
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize().testTag("cloud_gallery_dialog"),
      color = MaterialTheme.colorScheme.background,
    ) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("cloud_gallery_back"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
              )
            }
          }
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.cloud_gallery_title),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(R.string.cloud_gallery_subtitle, mediaFiles.size),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = mediaFilter == GalleryMediaFilter.ALL,
            onClick = { mediaFilter = GalleryMediaFilter.ALL },
            label = { Text(stringResource(R.string.cloud_gallery_filter_all)) },
          )
          FilterChip(
            selected = mediaFilter == GalleryMediaFilter.PHOTOS,
            onClick = { mediaFilter = GalleryMediaFilter.PHOTOS },
            label = { Text(stringResource(R.string.cloud_gallery_filter_photos)) },
          )
          FilterChip(
            selected = mediaFilter == GalleryMediaFilter.VIDEOS,
            onClick = { mediaFilter = GalleryMediaFilter.VIDEOS },
            label = { Text(stringResource(R.string.cloud_gallery_filter_videos)) },
          )
        }

        if (mediaFiles.isEmpty()) {
          Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            NexDriveStateCard(
              icon = Icons.Outlined.PhotoLibrary,
              title = stringResource(R.string.cloud_gallery_title),
              description = stringResource(R.string.cloud_gallery_empty),
            )
          }
        } else {
          LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            groupedByMonth.forEach { (monthLabel, itemsInMonth) ->
              item(
                key = "month_$monthLabel",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "gallery_month_header",
              ) {
                Text(
                  text = monthLabel,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onBackground,
                  modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                )
              }
              items(
                items = itemsInMonth,
                key = { "gal_${it.id}" },
                contentType = { "gallery_media_item" },
              ) { media ->
                val thumbPath = thumbnailPaths[media.id]
                Box(
                  modifier =
                    Modifier.fillMaxWidth()
                      .aspectRatio(1f)
                      .clip(RoundedCornerShape(12.dp))
                      .background(MaterialTheme.colorScheme.surfaceVariant)
                      .clickable { onSelectFile(media) }
                      .testTag("cloud_gallery_item_${media.id}"),
                  contentAlignment = Alignment.Center,
                ) {
                  if (thumbPath != null) {
                    val request =
                      remember(thumbPath) {
                        ImageRequest.Builder(context)
                          .data(File(thumbPath))
                          .size(256)
                          .crossfade(false)
                          .build()
                      }
                    AsyncImage(
                      model = request,
                      contentDescription = media.name,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.matchParentSize(),
                    )
                  } else {
                    Icon(
                      imageVector = iconForFile(isDirectory = false, category = media.category),
                      contentDescription = media.name,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(28.dp),
                    )
                  }
                  if (media.category == FileCategory.VIDEOS) {
                    Box(
                      modifier =
                        Modifier.align(Alignment.BottomEnd)
                          .padding(6.dp)
                          .size(24.dp)
                          .clip(CircleShape)
                          .background(Color.Black.copy(alpha = 0.6f)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.PlayCircleOutline,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
