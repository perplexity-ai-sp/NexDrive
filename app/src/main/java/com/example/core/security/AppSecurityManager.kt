package com.example.core.security

import android.content.Context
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

  fun hasPinConfigured(): Boolean = pinFile.exists() && pinFile.readText().contains(":")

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

  fun verifyPin(pin: String): Boolean {
    if (!hasPinConfigured()) return false
    val parts = pinFile.readText(Charsets.UTF_8).split(':', limit = 2)
    if (parts.size != 2) return false
    val salt = runCatching { Base64.decode(parts[0], Base64.NO_WRAP) }.getOrNull() ?: return false
    val expected = runCatching { Base64.decode(parts[1], Base64.NO_WRAP) }.getOrNull() ?: return false
    val actual = hashPin(pin.trim(), salt)
    return MessageDigest.isEqual(expected, actual)
  }

  fun clearPin() {
    if (pinFile.exists()) {
      pinFile.delete()
    }
  }

  fun isBiometricAvailable(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val mgr = context.getSystemService(BiometricManager::class.java) ?: return false
    return mgr.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
  }

  fun authenticateBiometric(
    title: String,
    subtitle: String,
    negativeButtonText: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      onError("Biometric prompt requires Android 9+")
      return
    }
    val prompt =
      BiometricPrompt.Builder(context)
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButton(negativeButtonText, context.mainExecutor) { _, _ -> }
        .build()

    val signal = CancellationSignal()
    prompt.authenticate(
      signal,
      context.mainExecutor,
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
          onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
          onError(errString?.toString() ?: "Authentication cancelled")
        }
      },
    )
  }

  private fun hashPin(pin: String, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(pin.toCharArray(), salt, 32_768, 256)
    val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    spec.clearPassword()
    return bytes
  }
}
