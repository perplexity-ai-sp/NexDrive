package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AppLanguage
import com.example.domain.UserPreferences
import com.example.feature.navigation.NexDriveShell
import com.example.ui.theme.NexDriveTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as NexDriveApplication).container
    setContent {
      val prefs by
        container.preferencesRepository.preferences.collectAsStateWithLifecycle(
          initialValue = UserPreferences(),
        )
      LocalizedNexDriveApp(language = prefs.language) {
        NexDriveTheme(
          themeMode = prefs.themeMode,
          dynamicColor = prefs.dynamicColorEnabled,
        ) {
          NexDriveShell(container = container)
        }
      }
    }
  }
}

@Composable
private fun LocalizedNexDriveApp(
  language: AppLanguage,
  content: @Composable () -> Unit,
) {
  val baseContext = LocalContext.current
  val baseConfig = LocalConfiguration.current

  val (localizedContext, localizedConfig) =
    remember(language, baseConfig) {
      val tag = language.tag
      if (tag == null) {
        baseContext to baseConfig
      } else {
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(baseConfig).apply { setLocale(locale) }
        val ctx: Context = baseContext.createConfigurationContext(config)
        ctx to config
      }
    }

  CompositionLocalProvider(
    LocalConfiguration provides localizedConfig,
    LocalContext provides localizedContext,
    content = content,
  )
}
