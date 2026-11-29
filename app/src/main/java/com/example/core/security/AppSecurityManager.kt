package com.example.core.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.util.Base64
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Manages NexDrive App Lock PIN hashing (PBKDF2WithHmacSHA256) and native Android BiometricPrompt.
 */
class AppSecurityManager(private val context: Context) {
  private val pinFile = File(context.filesDir, "nexdrive_pin.hash")

  fun hasPinConfigured(): Boolean =
    runCatching { pinFile.exists() && pinFile.readText(Charsets.UTF_8).contains(":") }.getOrDefault(false)

  fun savePin(pin: String): Result<Unit> = runCatching {
    val clean = pin.trim()
    require(clean.length in 4..8 && clean.all { it.isDigit() }) {
      "PIN must be 4 to 8 numeric digits"
    }
    val salt = ByteArray(16).apply { SecureRandom().nextBytes(this) }
    val digest = hashPin(clean, salt)
    val encoded = "${Base64.encodeToString(salt, Base64.NO_WRAP)}:${Base64.encodeToString(digest, Base64.NO_WRAP)}"
    pinFile.writeText(encoded, Charsets.UTF_8)
  }

  fun verifyPin(pin: String): Boolean =
    runCatching {
      if (!hasPinConfigured()) return false
      val parts = pinFile.readText(Charsets.UTF_8).split(':', limit = 2)
      if (parts.size != 2) return false
      val salt = runCatching { Base64.decode(parts[0], Base64.NO_WRAP) }.getOrNull() ?: return false
      val expected = runCatching { Base64.decode(parts[1], Base64.NO_WRAP) }.getOrNull() ?: return false
      val actual = hashPin(pin.trim(), salt)
      MessageDigest.isEqual(expected, actual)
    }.getOrDefault(false)

  fun clearPin() {
    runCatching {
      if (pinFile.exists()) {
        pinFile.delete()
      }
    }
  }

  @Suppress("DEPRECATION")
  fun isBiometricAvailable(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    return runCatching {
      val mgr = context.getSystemService(BiometricManager::class.java) ?: return false
      mgr.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)
  }

  fun authenticateBiometric(
    title: String,
    subtitle: String,
    negativeButtonText: String,
    activityContext: Context = context,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      onError("Biometric prompt requires Android 9+")
      return
    }
    runCatching {
      val hostContext = unwrapActivity(activityContext) ?: context
      val prompt =
        BiometricPrompt.Builder(hostContext)
          .setTitle(title)
          .setSubtitle(subtitle)
          .setNegativeButton(negativeButtonText, hostContext.mainExecutor) { _, _ -> }
          .build()

      val signal = CancellationSignal()
      prompt.authenticate(
        signal,
        hostContext.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
            onSuccess()
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
            onError(errString?.toString() ?: "Authentication cancelled")
          }
        },
      )
    }.onFailure { err ->
      onError(err.message ?: "Biometric authentication unavailable")
    }
  }

  private fun unwrapActivity(ctx: Context): Activity? {
    var cursor: Context? = ctx
    var depth = 0
    while (cursor is ContextWrapper && depth < 10) {
      if (cursor is Activity) return cursor
      cursor = cursor.baseContext
      depth++
    }
    return cursor as? Activity
  }

  private fun hashPin(pin: String, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(pin.toCharArray(), salt, 32_768, 256)
    val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    spec.clearPassword()
    return bytes
  }
}
