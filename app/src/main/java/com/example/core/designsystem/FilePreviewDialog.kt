package com.example.core.designsystem

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.core.common.ByteFormatter
import com.example.core.security.AppSecurityManager
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

private val TEXT_PREVIEW_EXTENSIONS =
  setOf(
    "txt", "md", "json", "xml", "kt", "kts", "java", "py", "js", "ts",
    "html", "css", "csv", "log", "yml", "yaml", "properties", "gradle",
    "sh", "ini", "conf", "toml", "sql",
  )

fun isTextPreviewable(file: FileNode): Boolean {
  if (file.isDirectory || file.source == FileSource.TELEGRAM_CLOUD) return false
  return file.extension.lowercase() in TEXT_PREVIEW_EXTENSIONS ||
    file.mimeType.startsWith("text/") ||
    file.mimeType == "application/json" ||
    file.mimeType == "application/xml"
}

@Composable
fun FilePreviewDialog(
  file: FileNode,
  textContent: String?,
  isLoadingText: Boolean,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val isImage = file.category == FileCategory.IMAGES && file.source != FileSource.TELEGRAM_CLOUD
  val isText = isTextPreviewable(file)

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth().padding(16.dp).widthIn(max = 600.dp),
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      tonalElevation = 4.dp,
    ) {
      Column(modifier = Modifier.padding(18.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = file.name,
              style = MaterialTheme.typography.titleLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${ByteFormatter.format(file.sizeBytes)} · ${file.mimeType}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("close_preview_button"),
          ) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cloud_close))
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
          isImage -> {
            val model =
              if (file.uriOrPath.startsWith("content://")) Uri.parse(file.uriOrPath)
              else File(file.uriOrPath)
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 200.dp, max = 420.dp)
                  .clip(RoundedCornerShape(16.dp))
                  .background(MaterialTheme.colorScheme.surfaceVariant),
              contentAlignment = Alignment.Center,
            ) {
              AsyncImage(
                model = model,
                contentDescription = file.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
              )
            }
          }
          isText -> {
            Surface(
              modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 380.dp),
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
              if (isLoadingText) {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                  CircularProgressIndicator()
                }
              } else {
                val body = textContent?.ifBlank { null } ?: stringResource(R.string.preview_text_empty)
                Text(
                  text = body,
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier =
                    Modifier.padding(14.dp)
                      .verticalScroll(rememberScrollState())
                      .testTag("preview_text_content"),
                )
              }
            }
          }
          else -> {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(16.dp))
                  .background(MaterialTheme.colorScheme.surfaceVariant)
                  .padding(28.dp),
              contentAlignment = Alignment.Center,
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                  imageVector = Icons.Outlined.Visibility,
                  contentDescription = null,
                  modifier = Modifier.size(36.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = file.mimeType,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = { openInExternalViewer(context, file) },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_external_preview_button"),
        ) {
          Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.preview_open_external))
        }
      }
    }
  }
}

fun openInExternalViewer(context: Context, file: FileNode) {
  if (file.isDirectory || file.source == FileSource.TELEGRAM_CLOUD) return
  val uri =
    runCatching {
      if (file.uriOrPath.startsWith("content://")) {
        Uri.parse(file.uriOrPath)
      } else {
        FileProvider.getUriForFile(
          context,
          "${context.packageName}.fileprovider",
          File(file.uriOrPath),
        )
      }
    }.getOrNull() ?: return

  val intent =
    Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, file.mimeType.ifBlank { "*/*" })
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  try {
    context.startActivity(intent)
  } catch (_: ActivityNotFoundException) {
    Toast.makeText(context, context.getString(R.string.preview_no_external_app), Toast.LENGTH_SHORT).show()
  } catch (_: Exception) {
    Toast.makeText(context, context.getString(R.string.preview_no_external_app), Toast.LENGTH_SHORT).show()
  }
}

@Composable
fun AppLockOverlay(
  securityManager: AppSecurityManager,
  biometricEnabled: Boolean,
  onUnlocked: () -> Unit,
) {
  val context = LocalContext.current
  var pinInput by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  val invalidPinText = stringResource(R.string.vault_pin_invalid)
  val bioTitle = stringResource(R.string.vault_unlock_title)
  val bioSubtitle = stringResource(R.string.vault_unlock_subtitle)
  val bioCancel = stringResource(R.string.files_dialog_cancel)
  val canUseBiometrics = remember(biometricEnabled) {
    biometricEnabled && securityManager.isBiometricAvailable()
  }

  val triggerBiometric = {
    securityManager.authenticateBiometric(
      title = bioTitle,
      subtitle = bioSubtitle,
      negativeButtonText = bioCancel,
      activityContext = context,
      onSuccess = onUnlocked,
      onError = { msg -> errorText = msg },
    )
  }

  LaunchedEffect(canUseBiometrics) {
    if (canUseBiometrics) {
      triggerBiometric()
    }
  }

  fun verifyNow() {
    if (securityManager.verifyPin(pinInput)) {
      errorText = null
      onUnlocked()
    } else {
      errorText = invalidPinText
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.size(72.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(32.dp),
            )
          }
        }
        Text(
          text = bioTitle,
          style = MaterialTheme.typography.headlineMedium,
          textAlign = TextAlign.Center,
        )
        Text(
          text = bioSubtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        OutlinedTextField(
          value = pinInput,
          onValueChange = { next ->
            pinInput = next.filter { it.isDigit() }.take(8)
            errorText = null
          },
          label = { Text(stringResource(R.string.vault_pin_hint)) },
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { verifyNow() }),
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().testTag("app_lock_pin_input"),
        )

        errorText?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }

        Button(
          onClick = { verifyNow() },
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).minimumInteractiveComponentSize().testTag("app_lock_unlock_button"),
        ) {
          Text(stringResource(R.string.vault_unlock_btn))
        }

        if (canUseBiometrics) {
          OutlinedButton(
            onClick = { triggerBiometric() },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).minimumInteractiveComponentSize().testTag("app_lock_biometric_button"),
          ) {
            Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.vault_unlock_biometric_btn))
          }
        }
      }
    }
  }
}
