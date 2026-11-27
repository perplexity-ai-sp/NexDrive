package com.example.feature.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.designsystem.NexDriveCard
import com.example.core.designsystem.NexDriveLoadingState
import com.example.core.designsystem.NexDriveStateCard
import com.example.core.designsystem.NexDriveTopHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.nexdrive.telegram.tdlib.TdAuthorizationState
import com.nexdrive.telegram.tdlib.TdConnectionState
import com.nexdrive.telegram.tdlib.TdCredentialSource

@Composable
fun CloudScreen(
  viewModel: CloudViewModel,
  onNavigateSettings: () -> Unit,
  bottomContentPadding: PaddingValues,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  var apiIdInput by rememberSaveable { mutableStateOf("") }
  var apiHashInput by rememberSaveable { mutableStateOf("") }
  var phoneInput by rememberSaveable { mutableStateOf("") }
  var codeInput by rememberSaveable { mutableStateOf("") }
  var passwordInput by rememberSaveable { mutableStateOf("") }

  val connectionLabel =
    when (state.connectionState) {
      TdConnectionState.READY -> stringResource(R.string.cloud_status_ready)
      TdConnectionState.CONNECTING,
      TdConnectionState.CONNECTING_TO_PROXY,
      TdConnectionState.UPDATING -> stringResource(R.string.cloud_status_connecting)
      TdConnectionState.DISCONNECTED,
      TdConnectionState.WAITING_FOR_NETWORK -> stringResource(R.string.cloud_status_disconnected)
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      NexDriveTopHeader(
        title = stringResource(R.string.cloud_title),
        subtitle = connectionLabel,
        onOpenSettings = onNavigateSettings,
      )
    }

    state.feedbackMessage?.let { msg ->
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(14.dp),
          )
        }
      }
    }

    // Auth / Native Boundary State Card
    item {
      Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (val auth = state.authState) {
          TdAuthorizationState.CheckingNativeLibrary -> NexDriveLoadingState()

          is TdAuthorizationState.MissingNativeBinary -> {
            NexDriveStateCard(
              icon = Icons.Outlined.CloudOff,
              title = stringResource(R.string.cloud_native_missing_title),
              description =
                "${stringResource(R.string.cloud_native_missing_desc)}\n\n" +
                  stringResource(
                    R.string.cloud_native_abis,
                    auth.supportedAbis.joinToString(", ").ifBlank { "arm64-v8a, armeabi-v7a" },
                  ),
            )
          }

          TdAuthorizationState.WaitingCredentials -> {
            NexDriveCard(modifier = Modifier.fillMaxWidth()) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Key, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = stringResource(R.string.cloud_creds_title),
                  style = MaterialTheme.typography.titleLarge,
                )
              }
            }
          }

          is TdAuthorizationState.WaitingPhoneNumber -> {
            NexDriveCard(modifier = Modifier.fillMaxWidth()) {
              Text(
                text = stringResource(R.string.cloud_auth_phone_title),
                style = MaterialTheme.typography.titleLarge,
              )
              Spacer(modifier = Modifier.height(10.dp))
              OutlinedTextField(
                value = phoneInput,
                onValueChange = { phoneInput = it },
                label = { Text(stringResource(R.string.cloud_phone_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cloud_phone_input"),
              )
              Spacer(modifier = Modifier.height(12.dp))
              Button(
                onClick = { viewModel.submitPhone(phoneInput) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cloud_send_code_button"),
              ) {
                Text(stringResource(R.string.cloud_send_code))
              }
            }
          }

          is TdAuthorizationState.WaitingCode -> {
            NexDriveCard(modifier = Modifier.fillMaxWidth()) {
              Text(
                text = auth.phoneNumberMasked,
                style = MaterialTheme.typography.titleMedium,
              )
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedTextField(
                value = codeInput,
                onValueChange = { codeInput = it },
                label = { Text(stringResource(R.string.cloud_code_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cloud_code_input"),
              )
              Spacer(modifier = Modifier.height(12.dp))
              Button(
                onClick = { viewModel.submitCode(codeInput) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
              ) {
                Text(stringResource(R.string.cloud_verify_code))
              }
            }
          }

          is TdAuthorizationState.WaitingPassword -> {
            NexDriveCard(modifier = Modifier.fillMaxWidth()) {
              OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = { Text(stringResource(R.string.cloud_password_label)) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cloud_password_input"),
              )
              Spacer(modifier = Modifier.height(12.dp))
              Button(
                onClick = { viewModel.submitPassword(passwordInput) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
              ) {
                Text(stringResource(R.string.cloud_verify_password))
              }
            }
          }

          is TdAuthorizationState.Ready -> {
            NexDriveCard(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Outlined.VerifiedUser, contentDescription = null)
                  Spacer(modifier = Modifier.width(10.dp))
                  Column {
                    Text(text = auth.displayName, style = MaterialTheme.typography.titleLarge)
                    Text(
                      text = auth.phoneMasked,
                      style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                OutlinedButton(
                  onClick = viewModel::logout,
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Text(stringResource(R.string.cloud_logout))
                }
              }
            }
          }

          is TdAuthorizationState.Error -> {
            NexDriveStateCard(
              icon = Icons.Outlined.CloudOff,
              title = stringResource(R.string.cloud_status_disconnected),
              description = auth.message,
            )
          }

          TdAuthorizationState.LoggingOut,
          TdAuthorizationState.Closed -> NexDriveLoadingState()
        }
      }
    }

    // Encrypted Telegram API Credentials Card (Always available to configure user key or inspect fallback)
    item {
      NexDriveCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = stringResource(R.string.cloud_creds_title),
            style = MaterialTheme.typography.titleLarge,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.cloud_creds_desc),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        val sourceLabelRes =
          when (state.credentialSource) {
            TdCredentialSource.USER_INPUT -> R.string.cloud_cred_source_user
            TdCredentialSource.BUILD_CONFIG_FALLBACK -> R.string.cloud_cred_source_buildconfig
            TdCredentialSource.NONE -> R.string.cloud_cred_source_none
          }
        Text(
          text = stringResource(sourceLabelRes),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.secondary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
          value = apiIdInput,
          onValueChange = { apiIdInput = it.filter { ch -> ch.isDigit() } },
          label = { Text(stringResource(R.string.cloud_api_id_label)) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("cloud_api_id_input"),
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = apiHashInput,
          onValueChange = { apiHashInput = it },
          label = { Text(stringResource(R.string.cloud_api_hash_label)) },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("cloud_api_hash_input"),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = { viewModel.saveCredentials(apiIdInput, apiHashInput) },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cloud_save_creds_button"),
        ) {
          Text(stringResource(R.string.cloud_save_creds))
        }
      }
    }

    // Security & Encryption Transparency Notice
    item {
      Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
      ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
          Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text = stringResource(R.string.cloud_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Indexed Cloud Folders
    item {
      Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(
          text = stringResource(R.string.cloud_folders_title),
          style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = stringResource(R.string.cloud_folder_notice),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (state.folders.isEmpty()) {
      item {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
          NexDriveStateCard(
            icon = Icons.Outlined.CloudQueue,
            title = stringResource(R.string.cloud_folders_title),
            description = stringResource(R.string.cloud_empty_folders),
          )
        }
      }
    } else {
      items(state.folders, key = { it.id }) { folder ->
        NexDriveCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Folder, contentDescription = null)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(text = folder.name, style = MaterialTheme.typography.titleMedium)
              Text(
                text = stringResource(R.string.items_count, folder.itemCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
