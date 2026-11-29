package com.example.core.designsystem

import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.FileNode
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerSheet(
  initialTrack: FileNode,
  playlist: List<FileNode> = listOf(initialTrack),
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val tracks = remember(initialTrack, playlist) {
    val clean = playlist.filter { !it.isDirectory }
    if (clean.any { it.id == initialTrack.id }) clean else listOf(initialTrack) + clean
  }
  var currentIndex by remember(tracks, initialTrack) {
    mutableIntStateOf(tracks.indexOfFirst { it.id == initialTrack.id }.coerceAtLeast(0))
  }
  val currentTrack = tracks.getOrElse(currentIndex) { initialTrack }

  var isPlaying by remember { mutableStateOf(false) }
  var isPrepared by remember { mutableStateOf(false) }
  var positionMs by remember { mutableIntStateOf(0) }
  var durationMs by remember { mutableIntStateOf(0) }
  var isSeeking by remember { mutableStateOf(false) }
  var sliderValue by remember { mutableFloatStateOf(0f) }
  var shuffleEnabled by remember { mutableStateOf(false) }
  var repeatOne by remember { mutableStateOf(false) }
  var speedIndex by remember { mutableIntStateOf(1) }
  val speeds = remember { listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }
  val currentSpeed = speeds[speedIndex]
  var errorMsg by remember(currentTrack.id) { mutableStateOf<String?>(null) }

  val mediaPlayer = remember(currentTrack.uriOrPath) { MediaPlayer() }

  DisposableEffect(currentTrack.uriOrPath) {
    isPrepared = false
    isPlaying = false
    positionMs = 0
    durationMs = 0
    sliderValue = 0f
    errorMsg = null

    runCatching {
      mediaPlayer.reset()
      if (currentTrack.uriOrPath.startsWith("content://")) {
        mediaPlayer.setDataSource(context, Uri.parse(currentTrack.uriOrPath))
      } else {
        mediaPlayer.setDataSource(File(currentTrack.uriOrPath).absolutePath)
      }
      mediaPlayer.setOnPreparedListener { mp ->
        durationMs = mp.duration.coerceAtLeast(0)
        isPrepared = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          runCatching { mp.playbackParams = mp.playbackParams.setSpeed(currentSpeed) }
        }
        mp.start()
        isPlaying = true
      }
      mediaPlayer.setOnCompletionListener {
        if (repeatOne) {
          mediaPlayer.seekTo(0)
          mediaPlayer.start()
          isPlaying = true
        } else if (tracks.size > 1) {
          currentIndex =
            if (shuffleEnabled) (tracks.indices - currentIndex).randomOrNull() ?: 0
            else (currentIndex + 1) % tracks.size
        } else {
          isPlaying = false
          positionMs = durationMs
        }
      }
      mediaPlayer.setOnErrorListener { _, _, _ ->
        isPlaying = false
        errorMsg = "Unable to play audio format"
        true
      }
      mediaPlayer.prepareAsync()
    }.onFailure { err ->
      errorMsg = err.message ?: "Audio unavailable"
    }

    onDispose {
      runCatching {
        if (mediaPlayer.isPlaying) mediaPlayer.stop()
      }
      runCatching { mediaPlayer.release() }
    }
  }

  LaunchedEffect(isPlaying, isPrepared, isSeeking) {
    while (isPlaying && isPrepared) {
      if (!isSeeking) {
        val current = runCatching { mediaPlayer.currentPosition }.getOrDefault(positionMs)
        positionMs = current
        if (durationMs > 0) {
          sliderValue = (current.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
      }
      delay(250L)
    }
  }

  fun applySpeed(nextIndex: Int) {
    speedIndex = nextIndex
    if (isPrepared && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      runCatching {
        val wasPlaying = mediaPlayer.isPlaying
        mediaPlayer.playbackParams = mediaPlayer.playbackParams.setSpeed(speeds[nextIndex])
        if (!wasPlaying) mediaPlayer.pause()
      }
    }
  }

  fun skipPrevious() {
    if (positionMs > 4000 && isPrepared) {
      mediaPlayer.seekTo(0)
      positionMs = 0
      sliderValue = 0f
    } else if (tracks.size > 1) {
      currentIndex = if (currentIndex - 1 < 0) tracks.lastIndex else currentIndex - 1
    }
  }

  fun skipNext() {
    if (tracks.size > 1) {
      currentIndex =
        if (shuffleEnabled) (tracks.indices - currentIndex).randomOrNull() ?: 0
        else (currentIndex + 1) % tracks.size
    } else if (isPrepared) {
      mediaPlayer.seekTo(0)
      positionMs = 0
      sliderValue = 0f
    }
  }

  val darkBg = Color(0xFF121212)
  val darkCard = Color(0xFF1F1F23)
  val accentBlue = Color(0xFF2563EB)
  val mutedText = Color(0xFF9CA3AF)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = darkBg,
    contentColor = Color.White,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 24.dp, vertical = 8.dp)
          .testTag("audio_player_sheet"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(64.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(
                Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF0EA5E9))),
              ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Outlined.MusicNote,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(30.dp),
          )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = currentTrack.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(4.dp))
          val extLabel = currentTrack.extension.ifBlank { "AUDIO" }.uppercase(Locale.US)
          Text(
            text = stringResource(R.string.audio_player_track_meta, extLabel, currentIndex + 1, tracks.size),
            style = MaterialTheme.typography.bodySmall,
            color = mutedText,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          shape = RoundedCornerShape(99.dp),
          color = darkCard,
          modifier =
            Modifier.clip(RoundedCornerShape(99.dp))
              .clickable { applySpeed((speedIndex + 1) % speeds.size) }
              .testTag("audio_speed_button"),
        ) {
          val label = if (currentSpeed == 1.0f || currentSpeed == 2.0f) "${currentSpeed.toInt()}x" else "${currentSpeed}x"
          Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }

      errorMsg?.let { err ->
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = err,
          style = MaterialTheme.typography.labelSmall,
          color = Color(0xFFF87171),
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      Slider(
        value = sliderValue,
        onValueChange = { fraction ->
          isSeeking = true
          sliderValue = fraction
          if (durationMs > 0) positionMs = (fraction * durationMs).toInt()
        },
        onValueChangeFinished = {
          if (isPrepared && durationMs > 0) {
            runCatching { mediaPlayer.seekTo((sliderValue * durationMs).toInt()) }
          }
          isSeeking = false
        },
        enabled = isPrepared && durationMs > 0,
        colors =
          SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = accentBlue,
            inactiveTrackColor = darkCard,
          ),
        modifier = Modifier.fillMaxWidth(),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = formatDurationMs(positionMs),
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
          color = mutedText,
        )
        Text(
          text = formatDurationMs(durationMs),
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
          color = mutedText,
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = { shuffleEnabled = !shuffleEnabled },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Outlined.Shuffle,
            contentDescription = stringResource(R.string.audio_player_shuffle),
            tint = if (shuffleEnabled) accentBlue else mutedText,
          )
        }
        IconButton(
          onClick = ::skipPrevious,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Outlined.SkipPrevious,
            contentDescription = stringResource(R.string.audio_player_previous),
            tint = Color.White,
          )
        }
        IconButton(
          onClick = {
            if (isPrepared) {
              val target = (positionMs - 10_000).coerceAtLeast(0)
              runCatching { mediaPlayer.seekTo(target) }
              positionMs = target
              if (durationMs > 0) sliderValue = target.toFloat() / durationMs.toFloat()
            }
          },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Outlined.Replay10,
            contentDescription = stringResource(R.string.audio_player_rewind_10),
            tint = Color.White,
          )
        }
        Surface(
          shape = CircleShape,
          color = accentBlue,
          modifier =
            Modifier.size(58.dp)
              .clip(CircleShape)
              .clickable(enabled = isPrepared) {
                if (isPlaying) {
                  runCatching { mediaPlayer.pause() }
                  isPlaying = false
                } else {
                  runCatching { mediaPlayer.start() }
                  isPlaying = true
                }
              }
              .testTag("audio_play_pause_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
              contentDescription =
                stringResource(if (isPlaying) R.string.audio_player_pause else R.string.audio_player_play),
              tint = Color.White,
              modifier = Modifier.size(30.dp),
            )
          }
        }
        IconButton(
          onClick = {
            if (isPrepared && durationMs > 0) {
              val target = (positionMs + 10_000).coerceAtMost(durationMs)
              runCatching { mediaPlayer.seekTo(target) }
              positionMs = target
              sliderValue = target.toFloat() / durationMs.toFloat()
            }
          },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Outlined.Forward10,
            contentDescription = stringResource(R.string.audio_player_forward_10),
            tint = Color.White,
          )
        }
        IconButton(
          onClick = ::skipNext,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Outlined.SkipNext,
            contentDescription = stringResource(R.string.audio_player_next),
            tint = Color.White,
          )
        }
        IconButton(
          onClick = { repeatOne = !repeatOne },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = if (repeatOne) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
            contentDescription = stringResource(R.string.audio_player_repeat),
            tint = if (repeatOne) accentBlue else mutedText,
          )
        }
      }

      Spacer(modifier = Modifier.height(22.dp))
    }
  }
}

private fun formatDurationMs(ms: Int): String {
  val totalSec = (ms / 1000).coerceAtLeast(0)
  val min = totalSec / 60
  val sec = totalSec % 60
  return String.format(Locale.US, "%d:%02d", min, sec)
}
