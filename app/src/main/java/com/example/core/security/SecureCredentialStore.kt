package com.example.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.BuildConfig
import com.nexdrive.telegram.tdlib.TdApiCredentials
import com.nexdrive.telegram.tdlib.TdCredentialSource
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Encrypts user-provided Telegram API credentials using an Android Keystore AES-256-GCM key.
 * Falls back cleanly to BuildConfig Secrets when no user credentials have been saved.
 */
class SecureCredentialStore(context: Context) {
  private val encryptedFile = File(context.filesDir, "nexdrive_td_creds.enc")

  suspend fun loadCredentials(): TdApiCredentials? =
    withContext(Dispatchers.IO) {
      val stored = readEncryptedUserCredentials()
      if (stored != null && stored.isValid) {
        return@withContext stored
      }
      return@withContext readBuildConfigFallback()
    }

  suspend fun saveUserCredentials(apiId: Int, apiHash: String): TdApiCredentials =
    withContext(Dispatchers.IO) {
      val cleanHash = apiHash.trim()
      val payload = "$apiId\n$cleanHash".toByteArray(Charsets.UTF_8)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
      val iv = cipher.iv
      val ciphertext = cipher.doFinal(payload)
      val buffer = ByteBuffer.allocate(4 + iv.size + ciphertext.size)
      buffer.putInt(iv.size)
      buffer.put(iv)
      buffer.put(ciphertext)
      encryptedFile.writeBytes(Base64.encode(buffer.array(), Base64.NO_WRAP))
      TdApiCredentials(apiId = apiId, apiHash = cleanHash, source = TdCredentialSource.USER_INPUT)
    }

  suspend fun clearUserCredentials() =
    withContext(Dispatchers.IO) {
      if (encryptedFile.exists()) {
        encryptedFile.delete()
      }
    }

  private fun readEncryptedUserCredentials(): TdApiCredentials? {
    if (!encryptedFile.exists()) return null
    return try {
      val decoded = Base64.decode(encryptedFile.readBytes(), Base64.NO_WRAP)
      val buffer = ByteBuffer.wrap(decoded)
      val ivLen = buffer.int
      if (ivLen <= 0 || ivLen > 32) return null
      val iv = ByteArray(ivLen)
      buffer.get(iv)
      val ciphertext = ByteArray(buffer.remaining())
      buffer.get(ciphertext)

      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
      val plaintext = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
      val lines = plaintext.split('\n', limit = 2)
      if (lines.size != 2) return null
      val id = lines[0].trim().toIntOrNull() ?: return null
      val hash = lines[1].trim()
      TdApiCredentials(apiId = id, apiHash = hash, source = TdCredentialSource.USER_INPUT)
    } catch (_: Exception) {
      null
    }
  }

  private fun readBuildConfigFallback(): TdApiCredentials? {
    val rawId = BuildConfig.TELEGRAM_API_ID.trim().trim('"').trim()
    val rawHash = BuildConfig.TELEGRAM_API_HASH.trim().trim('"').trim()
    val parsedId = rawId.toIntOrNull() ?: 0
    val creds =
      TdApiCredentials(
        apiId = parsedId,
        apiHash = rawHash,
        source = TdCredentialSource.BUILD_CONFIG_FALLBACK,
      )
    return creds.takeIf { it.isValid }
  }

  private fun getOrCreateSecretKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    generator.init(spec)
    return generator.generateKey()
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "nexdrive_td_credentials_aes256"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
  }
}
