package com.example.feature.tools

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.domain.BackupConfiguration
import com.example.domain.BackupFrequency
import com.example.domain.BackupHistoryItem
import com.example.domain.FileNode
import com.example.feature.files.VaultPassphraseDialog
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoBackupSheet(
  configs: List<BackupConfiguration>,
  history: List<BackupHistoryItem>,
  isRunningBackup: Boolean,
  onSaveRule: (
    folderUri: String,
    folderName: String,
    wifiOnly: Boolean,
    chargingOnly: Boolean,
    frequency: BackupFrequency,
    excludedCsv: String,
  ) -> Unit,
  onToggleRule: (String, Boolean) -> Unit,
  onRunNow: (String) -> Unit,
  onDeleteRule: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val workspaceLabel = stringResource(R.string.files_workspace_name)
  var selectedUri by remember { mutableStateOf("workspace") }
  var selectedName by remember { mutableStateOf(workspaceLabel) }
  var wifiOnly by remember { mutableStateOf(true) }
  var chargingOnly by remember { mutableStateOf(false) }
  var frequency by remember { mutableStateOf(BackupFrequency.DAILY) }
  var excludedCsv by remember { mutableStateOf("tmp,log") }

  val safPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
        val name = DocumentFile.fromTreeUri(context, uri)?.name ?: "SAF Folder"
        selectedUri = uri.toString()
        selectedName = name
      }
    }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        Text(text = stringResource(R.string.backup_title), style = MaterialTheme.typography.titleLarge)
        Text(
          text = stringResource(R.string.backup_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      }

      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = {
                  selectedUri = "workspace"
                  selectedName = workspaceLabel
                },
                modifier = Modifier.weight(1f),
              ) {
                Text(stringResource(R.string.backup_add_workspace), maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = { safPicker.launch(null) },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.backup_add_saf), maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            Text(
              text = selectedName,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(stringResource(R.string.backup_wifi_only), style = MaterialTheme.typography.bodyMedium)
              Switch(checked = wifiOnly, onCheckedChange = { wifiOnly = it })
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(stringResource(R.string.backup_charging_only), style = MaterialTheme.typography.bodyMedium)
              Switch(checked = chargingOnly, onCheckedChange = { chargingOnly = it })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = frequency == BackupFrequency.MANUAL,
                onClick = { frequency = BackupFrequency.MANUAL },
                label = { Text(stringResource(R.string.backup_freq_manual)) },
              )
              FilterChip(
                selected = frequency == BackupFrequency.DAILY,
                onClick = { frequency = BackupFrequency.DAILY },
                label = { Text(stringResource(R.string.backup_freq_daily)) },
              )
              FilterChip(
                selected = frequency == BackupFrequency.WEEKLY,
                onClick = { frequency = BackupFrequency.WEEKLY },
                label = { Text(stringResource(R.string.backup_freq_weekly)) },
              )
            }

            OutlinedTextField(
              value = excludedCsv,
              onValueChange = { excludedCsv = it },
              label = { Text(stringResource(R.string.backup_excluded_hint)) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )

            Button(
              onClick = {
                onSaveRule(selectedUri, selectedName, wifiOnly, chargingOnly, frequency, excludedCsv)
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("save_backup_rule_button"),
            ) {
              Text(stringResource(R.string.backup_save_rule))
            }
          }
        }
      }

      if (configs.isEmpty()) {
        item {
          Text(
            text = stringResource(R.string.backup_no_rules),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        items(configs, key = { it.id }) { cfg ->
          Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(text = cfg.folderDisplayName, style = MaterialTheme.typography.titleSmall)
                Text(
                  text = "${cfg.frequency.name} · ${if (cfg.wifiOnly) "Wi-Fi" else "Any"}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(checked = cfg.enabled, onCheckedChange = { onToggleRule(cfg.id, it) })
              IconButton(enabled = !isRunningBackup, onClick = { onRunNow(cfg.id) }) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = stringResource(R.string.backup_run_now))
              }
              IconButton(onClick = { onDeleteRule(cfg.id) }) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.files_action_delete))
              }
            }
          }
        }
      }

      item {
        Text(text = stringResource(R.string.backup_history_title), style = MaterialTheme.typography.titleMedium)
      }

      if (history.isEmpty()) {
        item {
          Text(
            text = stringResource(R.string.backup_no_history),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        items(history.take(5), key = { it.id }) { run ->
          Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
              Text(text = "${run.status} · ${ByteFormatter.formatTimestamp(run.startedAtMillis)}", style = MaterialTheme.typography.labelSmall)
              Text(text = run.summary, style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }
      item { Spacer(modifier = Modifier.height(18.dp)) }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityVaultSheet(
  appLockEnabled: Boolean,
  biometricEnabled: Boolean,
  hasPinConfigured: Boolean,
  isBiometricAvailable: Boolean,
  vaultCandidateFiles: List<FileNode>,
  onSavePin: (String) -> Unit,
  onToggleAppLock: (Boolean) -> Unit,
  onToggleBiometric: (Boolean) -> Unit,
  onEncryptFile: (FileNode, CharArray) -> Unit,
  onDecryptFile: (FileNode, CharArray) -> Unit,
  onDismiss: () -> Unit,
) {
  var pinInput by remember { mutableStateOf("") }
  var passphraseTarget by remember { mutableStateOf<Pair<FileNode, Boolean>?>(null) }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Text(text = stringResource(R.string.vault_title), style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      }

      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.vault_app_lock_title), style = MaterialTheme.typography.titleMedium)
                Text(
                  stringResource(R.string.vault_app_lock_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = appLockEnabled,
                onCheckedChange = onToggleAppLock,
                modifier = Modifier.testTag("vault_app_lock_switch"),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.vault_biometric_title), style = MaterialTheme.typography.titleMedium)
                Text(
                  text =
                    stringResource(
                      if (isBiometricAvailable) R.string.vault_biometric_available
                      else R.string.vault_biometric_unavailable,
                    ),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = biometricEnabled,
                enabled = isBiometricAvailable,
                onCheckedChange = onToggleBiometric,
              )
            }

            OutlinedTextField(
              value = pinInput,
              onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(8) },
              label = { Text(stringResource(R.string.vault_pin_hint)) },
              visualTransformation = PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("vault_set_pin_input"),
            )
            Button(
              enabled = pinInput.length in 4..8,
              onClick = {
                onSavePin(pinInput)
                pinInput = ""
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("vault_save_pin_button"),
            ) {
              Text(
                if (hasPinConfigured) stringResource(R.string.vault_set_pin)
                else stringResource(R.string.vault_set_pin),
              )
            }
          }
        }
      }

      item {
        Text(text = stringResource(R.string.vault_encrypt_title), style = MaterialTheme.typography.titleMedium)
        Text(
          text = stringResource(R.string.vault_encrypt_desc),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      item {
        Text(text = stringResource(R.string.vault_files_list_title), style = MaterialTheme.typography.labelLarge)
      }

      items(vaultCandidateFiles.take(16), key = { it.id }) { file ->
        val isEncrypted = file.name.endsWith(".nxenc", ignoreCase = true)
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(text = file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(
                text = ByteFormatter.format(file.sizeBytes),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              )
            }
            OutlinedButton(onClick = { passphraseTarget = file to isEncrypted }) {
              Text(
                if (isEncrypted) stringResource(R.string.vault_decrypt_btn)
                else stringResource(R.string.vault_encrypt_btn),
              )
            }
          }
        }
      }
      item { Spacer(modifier = Modifier.height(18.dp)) }
    }
  }

  passphraseTarget?.let { (file, isDecrypt) ->
    VaultPassphraseDialog(
      file = file,
      isDecrypt = isDecrypt,
      onConfirm = { pass ->
        if (isDecrypt) onDecryptFile(file, pass) else onEncryptFile(file, pass)
        passphraseTarget = null
      },
      onDismiss = { passphraseTarget = null },
    )
  }
}
