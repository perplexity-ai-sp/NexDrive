package com.example.feature.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.designsystem.NexDriveCard
import com.example.domain.AppLanguage
import com.example.domain.AppThemeMode
import com.example.domain.ViewLayoutMode
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  onNavigateBack: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.settings_title)) },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(R.string.cd_back),
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentPadding =
        PaddingValues(
          start = 20.dp,
          end = 20.dp,
          top = 8.dp,
          bottom = 28.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Appearance
      item {
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = stringResource(R.string.settings_appearance),
            style = MaterialTheme.typography.titleLarge,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = stringResource(R.string.settings_theme_mode),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = state.preferences.themeMode == AppThemeMode.SYSTEM,
              onClick = { viewModel.setThemeMode(AppThemeMode.SYSTEM) },
              label = { Text(stringResource(R.string.settings_theme_system)) },
              modifier = Modifier.testTag("theme_system_chip"),
            )
            FilterChip(
              selected = state.preferences.themeMode == AppThemeMode.LIGHT,
              onClick = { viewModel.setThemeMode(AppThemeMode.LIGHT) },
              label = { Text(stringResource(R.string.settings_theme_light)) },
              modifier = Modifier.testTag("theme_light_chip"),
            )
            FilterChip(
              selected = state.preferences.themeMode == AppThemeMode.DARK,
              onClick = { viewModel.setThemeMode(AppThemeMode.DARK) },
              label = { Text(stringResource(R.string.settings_theme_dark)) },
              modifier = Modifier.testTag("theme_dark_chip"),
            )
          }

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.settings_dynamic_color),
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text = stringResource(R.string.settings_dynamic_color_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Switch(
                checked = state.preferences.dynamicColorEnabled,
                onCheckedChange = viewModel::setDynamicColor,
                modifier = Modifier.testTag("dynamic_color_switch"),
              )
            }
          }
        }
      }

      // Language
      item {
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = stringResource(R.string.settings_language),
            style = MaterialTheme.typography.titleLarge,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = state.preferences.language == AppLanguage.SYSTEM,
              onClick = { viewModel.setLanguage(AppLanguage.SYSTEM) },
              label = { Text(stringResource(R.string.settings_lang_system)) },
            )
            FilterChip(
              selected = state.preferences.language == AppLanguage.ENGLISH,
              onClick = { viewModel.setLanguage(AppLanguage.ENGLISH) },
              label = { Text(stringResource(R.string.settings_lang_english)) },
              modifier = Modifier.testTag("lang_english_chip"),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          FilterChip(
            selected = state.preferences.language == AppLanguage.BENGALI,
            onClick = { viewModel.setLanguage(AppLanguage.BENGALI) },
            label = { Text(stringResource(R.string.settings_lang_bengali)) },
            modifier = Modifier.testTag("lang_bengali_chip"),
          )
        }
      }

      // Storage & Layout Preferences
      item {
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = stringResource(R.string.settings_storage_section),
            style = MaterialTheme.typography.titleLarge,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = stringResource(R.string.settings_default_view),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = state.preferences.defaultViewMode == ViewLayoutMode.LIST,
              onClick = { viewModel.setDefaultViewMode(ViewLayoutMode.LIST) },
              label = { Text(stringResource(R.string.settings_view_list)) },
            )
            FilterChip(
              selected = state.preferences.defaultViewMode == ViewLayoutMode.GRID,
              onClick = { viewModel.setDefaultViewMode(ViewLayoutMode.GRID) },
              label = { Text(stringResource(R.string.settings_view_grid)) },
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = stringResource(R.string.settings_saf_roots, state.safRoots.size),
            style = MaterialTheme.typography.titleMedium,
          )
          if (state.safRoots.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.settings_saf_roots_empty),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            state.safRoots.forEach { root ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = root.displayName,
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { viewModel.removeSafRoot(context, root.uriString) }) {
                  Text(stringResource(R.string.settings_saf_revoke))
                }
              }
            }
          }
        }
      }

      // Security & App Lock
      item {
        var pinDraft by remember { mutableStateOf("") }
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = stringResource(R.string.vault_app_lock_title),
            style = MaterialTheme.typography.titleLarge,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.vault_app_lock_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
              checked = state.preferences.appLockEnabled,
              enabled = state.hasPinConfigured,
              onCheckedChange = viewModel::setAppLockEnabled,
              modifier = Modifier.testTag("settings_app_lock_switch"),
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(text = stringResource(R.string.vault_biometric_title), style = MaterialTheme.typography.titleMedium)
              Text(
                text =
                  stringResource(
                    if (state.isBiometricAvailable) R.string.vault_biometric_available
                    else R.string.vault_biometric_unavailable,
                  ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = state.preferences.biometricUnlockEnabled,
              enabled = state.isBiometricAvailable,
              onCheckedChange = viewModel::setBiometricUnlockEnabled,
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedTextField(
            value = pinDraft,
            onValueChange = { pinDraft = it.filter { ch -> ch.isDigit() }.take(8) },
            label = { Text(stringResource(R.string.vault_pin_hint)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Button(
            enabled = pinDraft.length in 4..8,
            onClick = {
              if (viewModel.savePinAndEnableLock(pinDraft)) {
                pinDraft = ""
              }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(stringResource(R.string.vault_set_pin))
          }
        }
      }

      // Cache & Collapsible Diagnostics
      item {
        var showDiagnostics by remember { mutableStateOf(false) }
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = stringResource(R.string.settings_cache_section),
            style = MaterialTheme.typography.titleLarge,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.settings_app_cache, ByteFormatter.format(state.appCacheBytes)),
              style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            )
            OutlinedButton(
              onClick = viewModel::clearCache,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Text(stringResource(R.string.tools_clear_cache))
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable { showDiagnostics = !showDiagnostics }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.settings_diagnostics_toggle),
              style = MaterialTheme.typography.titleMedium,
            )
            Icon(
              imageVector = if (showDiagnostics) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          AnimatedVisibility(visible = showDiagnostics) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = stringResource(R.string.settings_logs_title),
                  style = MaterialTheme.typography.labelLarge,
                )
                if (state.diagnosticLogs.isNotEmpty()) {
                  TextButton(onClick = viewModel::clearLogs) {
                    Text(stringResource(R.string.search_clear))
                  }
                }
              }
              if (state.diagnosticLogs.isEmpty()) {
                Text(
                  text = stringResource(R.string.settings_logs_empty),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                state.diagnosticLogs.take(8).forEach { entry ->
                  Text(
                    text = "[${entry.tag}] ${entry.message}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 2.dp),
                  )
                }
              }
            }
          }
        }
      }

      // About & Open Source
      item {
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = stringResource(R.string.settings_about_section),
            style = MaterialTheme.typography.titleLarge,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.app_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = stringResource(R.string.settings_licenses),
            style = MaterialTheme.typography.labelLarge,
          )
          Text(
            text = stringResource(R.string.settings_licenses_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = stringResource(R.string.settings_privacy_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
