package com.example.core.security

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Client-side AES-256-GCM encryption engine using PBKDF2WithHmacSHA256 key derivation.
 *
 * File binary layout:
 * - Magic: "NXE1" (4 bytes)
 * - Salt: 16 bytes
 * - IV: 12 bytes
 * - Original filename length (2 bytes unsigned) + UTF-8 bytes
 * - AES-GCM ciphertext + 128-bit authentication tag
 */
object FileVaultCryptoEngine {
  private val MAGIC = byteArrayOf('N'.code.toByte(), 'X'.code.toByte(), 'E'.code.toByte(), '1'.code.toByte())
  private const val SALT_LEN = 16
  private const val IV_LEN = 12
  private const val ITERATIONS = 65_536
  private const val KEY_BITS = 256
  private const val GCM_TAG_BITS = 128
  private const val TRANSFORMATION = "AES/GCM/NoPadding"

  fun encryptStream(
    input: InputStream,
    output: OutputStream,
    originalFileName: String,
    passphrase: CharArray,
  ) {
    require(passphrase.size >= 4) { "Passphrase must be at least 4 characters" }
    val random = SecureRandom()
    val salt = ByteArray(SALT_LEN).apply { random.nextBytes(this) }
    val iv = ByteArray(IV_LEN).apply { random.nextBytes(this) }
    val key = deriveAesKey(passphrase, salt)

    val nameBytes = originalFileName.toByteArray(Charsets.UTF_8).take(1024).toByteArray()
    val dataOut = DataOutputStream(output)
    dataOut.write(MAGIC)
    dataOut.write(salt)
    dataOut.write(iv)
    dataOut.writeShort(nameBytes.size)
    dataOut.write(nameBytes)
    dataOut.flush()

    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

    CipherOutputStream(output, cipher).use { cipherOut ->
      val buffer = ByteArray(16 * 1024)
      var read = input.read(buffer)
      while (read != -1) {
        cipherOut.write(buffer, 0, read)
        read = input.read(buffer)
      }
      cipherOut.flush()
    }
  }

  /**
   * Decrypts an NXE1 vault stream into [output] and returns the original filename.
   * Throws AEADBadTagException / SecurityException if the passphrase is wrong or file is tampered.
   */
  fun decryptStream(
    input: InputStream,
    output: OutputStream,
    passphrase: CharArray,
  ): String {
    require(passphrase.isNotEmpty()) { "Passphrase cannot be empty" }
    val dataIn = DataInputStream(input)
    val magic = ByteArray(4)
    dataIn.readFully(magic)
    require(magic.contentEquals(MAGIC)) { "Not a valid NexDrive encrypted (.nxenc) file" }

    val salt = ByteArray(SALT_LEN)
    dataIn.readFully(salt)
    val iv = ByteArray(IV_LEN)
    dataIn.readFully(iv)
    val nameLen = dataIn.readUnsignedShort()
    require(nameLen in 1..1024) { "Corrupted encrypted file header" }
    val nameBytes = ByteArray(nameLen)
    dataIn.readFully(nameBytes)
    val originalName = String(nameBytes, Charsets.UTF_8)

    val key = deriveAesKey(passphrase, salt)
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

    val tempBuffer = ByteArrayOutputStream()
    CipherInputStream(dataIn, cipher).use { cipherIn ->
      val buf = ByteArray(16 * 1024)
      var read = cipherIn.read(buf)
      while (read != -1) {
        tempBuffer.write(buf, 0, read)
        read = cipherIn.read(buf)
      }
    }
    output.write(tempBuffer.toByteArray())
    output.flush()
    return originalName
  }

  private fun deriveAesKey(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(passphrase, salt, ITERATIONS, KEY_BITS)
    val secret = factory.generateSecret(spec).encoded
    spec.clearPassword()
    return SecretKeySpec(secret, "AES")
  }
}
