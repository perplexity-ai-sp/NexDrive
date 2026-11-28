package com.example.feature.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.FileNode

@Composable
fun CreateZipDialog(
  defaultName: String,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var archiveName by remember(defaultName) { mutableStateOf(defaultName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.tools_archive_create_title)) },
    text = {
      OutlinedTextField(
        value = archiveName,
        onValueChange = { archiveName = it },
        label = { Text(stringResource(R.string.tools_archive_name_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("zip_archive_name_input"),
      )
    },
    confirmButton = {
      TextButton(
        onClick = {
          if (archiveName.isNotBlank()) {
            onConfirm(archiveName.trim())
          }
        },
        modifier = Modifier.testTag("confirm_create_zip_button"),
      ) {
        Text(stringResource(R.string.files_dialog_create))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.files_dialog_cancel))
      }
    },
  )
}

@Composable
fun VaultPassphraseDialog(
  file: FileNode,
  isDecrypt: Boolean,
  onConfirm: (CharArray) -> Unit,
  onDismiss: () -> Unit,
) {
  var passphrase by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text =
          if (isDecrypt) stringResource(R.string.files_action_decrypt)
          else stringResource(R.string.files_action_encrypt),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = file.name)
        OutlinedTextField(
          value = passphrase,
          onValueChange = { passphrase = it },
          label = { Text(stringResource(R.string.vault_passphrase_hint)) },
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("vault_passphrase_input"),
        )
      }
    },
    confirmButton = {
      TextButton(
        enabled = passphrase.length >= 4,
        onClick = {
          onConfirm(passphrase.toCharArray())
        },
        modifier = Modifier.testTag("confirm_vault_passphrase_button"),
      ) {
        Text(
          text =
            if (isDecrypt) stringResource(R.string.vault_decrypt_btn)
            else stringResource(R.string.vault_encrypt_btn),
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.files_dialog_cancel))
      }
    },
  )
}
