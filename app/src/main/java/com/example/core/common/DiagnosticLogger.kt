package com.example.core.common

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class DiagnosticLevel {
  INFO,
  WARN,
  ERROR,
}

data class DiagnosticLogEntry(
  val timestampMillis: Long,
  val tag: String,
  val level: DiagnosticLevel,
  val message: String,
)

/**
 * Privacy-first in-memory diagnostic logger.
 * Automatically redacts phone numbers, codes, hashes, passwords, and tokens.
 */
class DiagnosticLogger(private val maxEntries: Int = 100) {
  private val _entries = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
  val entries: StateFlow<List<DiagnosticLogEntry>> = _entries.asStateFlow()

  fun log(tag: String, message: String, level: DiagnosticLevel = DiagnosticLevel.INFO) {
    val cleanMessage = redactSensitive(message)
    val entry =
      DiagnosticLogEntry(
        timestampMillis = System.currentTimeMillis(),
        tag = tag,
        level = level,
        message = cleanMessage,
      )
    _entries.update { current -> (listOf(entry) + current).take(maxEntries) }
  }

  fun clear() {
    _entries.value = emptyList()
  }

  companion object {
    private val phoneRegex = Regex("\\+?[0-9]{7,15}")
    private val hexSecretRegex = Regex("\\b[0-9a-fA-F]{24,64}\\b")
    private val keyValueSecretRegex =
      Regex("(?i)(password|pass|code|otp|token|api_hash|secret)\\s*[:=]\\s*\\S+")

    fun redactSensitive(input: String): String {
      var sanitized = keyValueSecretRegex.replace(input) { match ->
        val key = match.groupValues[1]
        "$key=[REDACTED]"
      }
      sanitized = hexSecretRegex.replace(sanitized, "[REDACTED_HEX]")
      sanitized = phoneRegex.replace(sanitized, "[REDACTED_NUM]")
      return sanitized
    }
  }
}
