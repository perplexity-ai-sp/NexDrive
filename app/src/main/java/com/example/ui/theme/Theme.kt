package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.AppThemeMode

private val NexDriveLightScheme =
  lightColorScheme(
    primary = NexLightPrimary,
    onPrimary = NexLightOnPrimary,
    primaryContainer = NexLightSurfaceVariant,
    onPrimaryContainer = NexLightPrimary,
    secondary = NexAccentBlue,
    onSecondary = NexLightOnPrimary,
    tertiary = NexAccentMint,
    background = NexLightBackground,
    onBackground = NexLightPrimary,
    surface = NexLightSurface,
    onSurface = NexLightPrimary,
    surfaceVariant = NexLightSurfaceVariant,
    onSurfaceVariant = NexLightSecondaryText,
    outline = NexLightOutline,
    outlineVariant = NexLightOutline,
    error = NexAccentError,
  )

private val NexDriveDarkScheme =
  darkColorScheme(
    primary = NexDarkPrimary,
    onPrimary = NexDarkOnPrimary,
    primaryContainer = NexDarkSurfaceVariant,
    onPrimaryContainer = NexDarkPrimary,
    secondary = NexAccentBlueDark,
    onSecondary = NexDarkOnPrimary,
    tertiary = NexAccentMintDark,
    background = NexDarkBackground,
    onBackground = NexDarkPrimary,
    surface = NexDarkSurface,
    onSurface = NexDarkPrimary,
    surfaceVariant = NexDarkSurfaceVariant,
    onSurfaceVariant = NexDarkSecondaryText,
    outline = NexDarkOutline,
    outlineVariant = NexDarkOutline,
    error = NexAccentErrorDark,
  )

val NexDriveShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
  )

@Composable
fun NexDriveTheme(
  themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val useDark =
    when (themeMode) {
      AppThemeMode.SYSTEM -> isSystemInDarkTheme()
      AppThemeMode.LIGHT -> false
      AppThemeMode.DARK -> true
    }

  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      useDark -> NexDriveDarkScheme
      else -> NexDriveLightScheme
    }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = NexDriveTypography,
    shapes = NexDriveShapes,
    content = content,
  )
}
