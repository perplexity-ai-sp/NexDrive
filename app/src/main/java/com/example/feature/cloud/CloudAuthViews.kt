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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.designsystem.NexDriveCard
import com.example.core.designsystem.NexDriveStateCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.nexdrive.telegram.tdlib.TdAuthorizationState

private val TelegramCloudBlue = Color(0xFF3B82F6)

@Composable
fun TelegramOnboardingView(
  onConnectClick: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    Box(
      modifier = Modifier.size(62.dp).clip(CircleShape).background(TelegramCloudBlue),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.Send,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(28.dp),
      )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = stringResource(R.string.cloud_hero_title),
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = stringResource(R.string.cloud_hero_subtitle),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      CloudPerkRow(
        icon = Icons.Outlined.Lock,
        title = stringResource(R.string.cloud_perk_private_title),
        description = stringResource(R.string.cloud_perk_private_desc),
      )
      CloudPerkRow(
        icon = Icons.Outlined.Devices,
        title = stringResource(R.string.cloud_perk_everywhere_title),
        description = stringResource(R.string.cloud_perk_everywhere_desc),
      )
      CloudPerkRow(
        icon = Icons.Outlined.CloudQueue,
        title = stringResource(R.string.cloud_perk_storage_title),
        description = stringResource(R.string.cloud_perk_storage_desc),
      )
    }

    Spacer(modifier = Modifier.height(6.dp))

    Button(
      onClick = onConnectClick,
      shape = RoundedCornerShape(99.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
      modifier =
        Modifier.fillMaxWidth()
          .height(54.dp)
          .minimumInteractiveComponentSize()
          .testTag("connect_telegram_button"),
    ) {
      Icon(imageVector = Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(10.dp))
      Text(text = stringResource(R.string.cloud_connect_cta), style = MaterialTheme.typography.titleMedium)
    }

    Spacer(modifier = Modifier.height(8.dp))
  }
}

@Composable
fun TelegramConnectAuthSection(
  authState: TdAuthorizationState,
  isSubmitting: Boolean = false,
  onBackToOnboarding: () -> Unit,
  onSubmitPhone: (String) -> Unit,
  onSubmitEmail: (String) -> Unit = {},
  onSubmitEmailCode: (String) -> Unit = {},
  onSubmitCode: (String) -> Unit,
  onSubmitPassword: (String) -> Unit,
  onRegisterUser: (String, String) -> Unit = { _, _ -> },
  onReconnect: () -> Unit = {},
  onLogout: () -> Unit,
) {
  var selectedCountryIso by rememberSaveable { mutableStateOf(CountryCodeCatalog.defaultCountry().isoCode) }
  val selectedCountry =
    remember(selectedCountryIso) {
      CountryCodeCatalog.allCountries.firstOrNull { it.isoCode == selectedCountryIso }
        ?: CountryCodeCatalog.defaultCountry()
    }
  var showCountryPicker by remember { mutableStateOf(false) }

  var phoneInput by rememberSaveable { mutableStateOf("") }
  var emailInput by rememberSaveable { mutableStateOf("") }
  var emailCodeInput by rememberSaveable { mutableStateOf("") }
  var codeInput by rememberSaveable { mutableStateOf("") }
  var passwordInput by rememberSaveable { mutableStateOf("") }
  var firstNameInput by rememberSaveable { mutableStateOf("") }
  var lastNameInput by rememberSaveable { mutableStateOf("") }
  val focusManager = LocalFocusManager.current

  if (showCountryPicker) {
    CountryPickerBottomSheet(
      selectedCountry = selectedCountry,
      onDismiss = { showCountryPicker = false },
      onSelectCountry = { country ->
        selectedCountryIso = country.isoCode
        showCountryPicker = false
      },
    )
  }

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (authState !is TdAuthorizationState.Ready) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onBackToOnboarding, modifier = Modifier.minimumInteractiveComponentSize()) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.cloud_back_to_intro),
          )
        }
      }
    }

    when (authState) {
      TdAuthorizationState.CheckingNativeLibrary,
      TdAuthorizationState.LoggingOut -> {
        val statusRes =
          if (authState is TdAuthorizationState.LoggingOut) R.string.cloud_closing_session
          else R.string.cloud_connecting_session
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
            Text(
              text = stringResource(statusRes),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }
      }

      TdAuthorizationState.Closed -> {
        NexDriveStateCard(
          icon = Icons.Outlined.CloudOff,
          title = stringResource(R.string.cloud_session_closed_title),
          description = stringResource(R.string.cloud_session_closed_desc),
          actionLabel = stringResource(R.string.cloud_reconnect_btn),
          onAction = onReconnect,
          actionTestTag = "cloud_reconnect_button",
        )
      }

      is TdAuthorizationState.MissingNativeBinary,
      TdAuthorizationState.WaitingCredentials -> {
        NexDriveStateCard(
          icon = Icons.Outlined.CloudOff,
          title = stringResource(R.string.cloud_service_unavailable_title),
          description = stringResource(R.string.cloud_service_unavailable_desc),
        )
      }

      is TdAuthorizationState.WaitingPhoneNumber,
      is TdAuthorizationState.Error -> {
        if (authState is TdAuthorizationState.Error) {
          NexDriveStateCard(
            icon = Icons.Outlined.CloudOff,
            title = stringResource(R.string.cloud_session_closed_title),
            description = authState.message,
          )
        }

        TelegramPhoneInputHero(
          selectedCountry = selectedCountry,
          phoneInput = phoneInput,
          isSubmitting = isSubmitting,
          onPhoneChange = { phoneInput = it },
          onOpenCountryPicker = { showCountryPicker = true },
          onSendCode = {
            focusManager.clearFocus()
            val formatted = CountryCodeCatalog.formatInternationalPhoneNumber(selectedCountry, phoneInput)
            onSubmitPhone(formatted)
          },
        )
      }

      TdAuthorizationState.WaitingEmailAddress -> {
        TelegramAuthHeaderBadge(
          title = stringResource(R.string.cloud_email_title),
          subtitle = stringResource(R.string.cloud_email_subtitle),
        )
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = emailInput,
            onValueChange = { emailInput = it },
            label = { Text(stringResource(R.string.cloud_email_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
              focusManager.clearFocus()
              if (emailInput.contains("@") && !isSubmitting) onSubmitEmail(emailInput)
            }),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("cloud_email_input"),
          )
          Spacer(modifier = Modifier.height(14.dp))
          Button(
            onClick = {
              focusManager.clearFocus()
              onSubmitEmail(emailInput)
            },
            enabled = emailInput.contains("@") && !isSubmitting,
            shape = RoundedCornerShape(99.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).minimumInteractiveComponentSize().testTag("cloud_email_submit_button"),
          ) {
            if (isSubmitting) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.cloud_verifying))
            } else {
              Text(stringResource(R.string.cloud_email_submit))
            }
          }
        }
      }

      is TdAuthorizationState.WaitingEmailCode -> {
        TelegramAuthHeaderBadge(
          title = stringResource(R.string.cloud_email_code_title),
          subtitle = stringResource(R.string.cloud_email_code_subtitle, authState.emailPattern.ifBlank { "email" }),
        )
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = emailCodeInput,
            onValueChange = { emailCodeInput = it.filter { ch -> ch.isDigit() } },
            label = { Text(stringResource(R.string.cloud_code_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
              focusManager.clearFocus()
              if (emailCodeInput.length >= 4 && !isSubmitting) onSubmitEmailCode(emailCodeInput)
            }),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("cloud_email_code_input"),
          )
          Spacer(modifier = Modifier.height(14.dp))
          Button(
            onClick = {
              focusManager.clearFocus()
              onSubmitEmailCode(emailCodeInput)
            },
            enabled = emailCodeInput.length >= 4 && !isSubmitting,
            shape = RoundedCornerShape(99.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).minimumInteractiveComponentSize().testTag("cloud_email_code_verify_button"),
          ) {
            if (isSubmitting) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.cloud_verifying))
            } else {
              Text(stringResource(R.string.cloud_verify_code))
            }
          }
        }
      }

      is TdAuthorizationState.WaitingCode -> {
        TelegramAuthHeaderBadge(
          title = stringResource(R.string.cloud_connect_screen_title),
          subtitle = stringResource(R.string.cloud_code_sent_hint),
        )
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          Text(text = authState.phoneNumberMasked, style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedTextField(
            value = codeInput,
            onValueChange = { codeInput = it.filter { ch -> ch.isDigit() } },
            label = { Text(stringResource(R.string.cloud_code_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
              focusManager.clearFocus()
              if (codeInput.length >= 4 && !isSubmitting) onSubmitCode(codeInput)
            }),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("cloud_code_input"),
          )
          Spacer(modifier = Modifier.height(14.dp))
          Button(
            onClick = {
              focusManager.clearFocus()
              onSubmitCode(codeInput)
            },
            enabled = codeInput.length >= 4 && !isSubmitting,
            shape = RoundedCornerShape(99.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).minimumInteractiveComponentSize().testTag("cloud_verify_code_button"),
          ) {
            if (isSubmitting) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.cloud_verifying))
            } else {
              Text(stringResource(R.string.cloud_verify_code))
            }
          }
        }
      }

      is TdAuthorizationState.WaitingPassword -> {
        TelegramAuthHeaderBadge(
          title = stringResource(R.string.cloud_connect_screen_title),
          subtitle = authState.passwordHint.ifBlank { stringResource(R.string.cloud_password_label) },
        )
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = passwordInput,
            onValueChange = { passwordInput = it },
            label = { Text(stringResource(R.string.cloud_password_label)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
              focusManager.clearFocus()
              if (passwordInput.isNotEmpty() && !isSubmitting) onSubmitPassword(passwordInput)
            }),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("cloud_password_input"),
          )
          Spacer(modifier = Modifier.height(14.dp))
          Button(
            onClick = {
              focusManager.clearFocus()
              onSubmitPassword(passwordInput)
            },
            enabled = passwordInput.isNotEmpty() && !isSubmitting,
            shape = RoundedCornerShape(99.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).minimumInteractiveComponentSize().testTag("cloud_verify_password_button"),
          ) {
            if (isSubmitting) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.cloud_verifying))
            } else {
              Text(stringResource(R.string.cloud_verify_password))
            }
          }
        }
      }

      TdAuthorizationState.WaitingRegistration -> {
        TelegramAuthHeaderBadge(
          title = stringResource(R.string.cloud_register_title),
          subtitle = stringResource(R.string.cloud_register_subtitle),
        )
        NexDriveCard(modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = firstNameInput,
            onValueChange = { firstNameInput = it },
            label = { Text(stringResource(R.string.cloud_register_first_name)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("cloud_register_first_name_input"),
          )
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedTextField(
            value = lastNameInput,
            onValueChange = { lastNameInput = it },
            label = { Text(stringResource(R.string.cloud_register_last_name)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
              focusManager.clearFocus()
              if (firstNameInput.isNotBlank() && !isSubmitting) onRegisterUser(firstNameInput, lastNameInput)
            }),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("cloud_register_last_name_input"),
          )
          Spacer(modifier = Modifier.height(14.dp))
          Button(
            onClick = {
              focusManager.clearFocus()
              onRegisterUser(firstNameInput, lastNameInput)
            },
            enabled = firstNameInput.isNotBlank() && !isSubmitting,
            shape = RoundedCornerShape(99.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).minimumInteractiveComponentSize().testTag("cloud_register_submit_button"),
          ) {
            if (isSubmitting) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.cloud_verifying))
            } else {
              Text(stringResource(R.string.cloud_register_submit))
            }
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
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = TelegramCloudBlue)
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(text = authState.displayName, style = MaterialTheme.typography.titleLarge)
                Text(
                  text =
                    listOfNotNull(authState.username?.takeIf { it.isNotBlank() }?.let { "@$it" }, authState.phoneMasked)
                      .joinToString(" · "),
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            OutlinedButton(onClick = onLogout, modifier = Modifier.minimumInteractiveComponentSize()) {
              Text(stringResource(R.string.cloud_logout))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TelegramAuthHeaderBadge(
  title: String,
  subtitle: String,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier.size(76.dp).clip(RoundedCornerShape(22.dp)).background(TelegramCloudBlue),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Outlined.Cloud,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(38.dp),
      )
    }
    Text(
      text = title,
      style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onBackground,
      textAlign = TextAlign.Center,
    )
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun TelegramPhoneInputHero(
  selectedCountry: CountryDialCode,
  phoneInput: String,
  isSubmitting: Boolean,
  onPhoneChange: (String) -> Unit,
  onOpenCountryPicker: () -> Unit,
  onSendCode: () -> Unit,
) {
  val hasDigits = phoneInput.any { it.isDigit() }
  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    TelegramAuthHeaderBadge(
      title = stringResource(R.string.cloud_connect_screen_title),
      subtitle = stringResource(R.string.cloud_connect_screen_subtitle),
    )

    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        onClick = onOpenCountryPicker,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier =
          Modifier.height(56.dp)
            .minimumInteractiveComponentSize()
            .testTag("cloud_country_picker_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(text = selectedCountry.flagEmoji, fontSize = 18.sp)
          Text(
            text = selectedCountry.dialCode,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Icon(
            imageVector = Icons.Outlined.ArrowDropDown,
            contentDescription = stringResource(R.string.cloud_select_country),
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      OutlinedTextField(
        value = phoneInput,
        onValueChange = onPhoneChange,
        label = { Text(stringResource(R.string.cloud_phone_field_label)) },
        placeholder = { Text(selectedCountry.sampleHint) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
          if (hasDigits && !isSubmitting) onSendCode()
        }),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.weight(1f).testTag("cloud_phone_input"),
      )
    }

    Text(
      text = stringResource(R.string.cloud_phone_helper, selectedCountry.dialCode),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(horizontal = 12.dp),
    )

    Button(
      onClick = onSendCode,
      enabled = hasDigits && !isSubmitting,
      shape = RoundedCornerShape(99.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
          disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
      modifier =
        Modifier.fillMaxWidth()
          .height(54.dp)
          .minimumInteractiveComponentSize()
          .testTag("cloud_send_code_button"),
    ) {
      if (isSubmitting) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = stringResource(R.string.cloud_sending_code),
          style = MaterialTheme.typography.titleMedium,
        )
      } else {
        Text(
          text = stringResource(R.string.cloud_send_code_btn),
          style = MaterialTheme.typography.titleMedium,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountryPickerBottomSheet(
  selectedCountry: CountryDialCode,
  onDismiss: () -> Unit,
  onSelectCountry: (CountryDialCode) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var searchQuery by remember { mutableStateOf("") }
  val filtered = remember(searchQuery) { CountryCodeCatalog.filterCountries(searchQuery) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.cloud_select_country),
        style = MaterialTheme.typography.titleLarge,
      )
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        placeholder = { Text(stringResource(R.string.cloud_search_country)) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("cloud_country_search_input"),
      )
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        items(filtered, key = { it.isoCode }) { country ->
          val isSelected = country.isoCode == selectedCountry.isoCode
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onSelectCountry(country) }
                .padding(vertical = 12.dp, horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = country.flagEmoji, fontSize = 20.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text = country.name,
              style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
              ),
              color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = country.dialCode,
              style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        }
      }
    }
  }
}

@Composable
private fun CloudPerkRow(
  icon: ImageVector,
  title: String,
  description: String,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.size(44.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    Spacer(modifier = Modifier.width(14.dp))
    Column {
      Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
      Text(text = description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
