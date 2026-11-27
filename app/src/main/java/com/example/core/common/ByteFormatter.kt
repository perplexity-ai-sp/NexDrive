package com.example.core.common

import com.example.domain.FileCategory
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object ByteFormatter {
  private val units = arrayOf("B", "KB", "MB", "GB", "TB")
  private val sizeFormat = DecimalFormat("#,##0.##")

  fun format(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
    val value = bytes / 1024.0.pow(digitGroups.toDouble())
    return "${sizeFormat.format(value)} ${units[digitGroups]}"
  }

  fun formatTimestamp(epochMillis: Long, locale: Locale = Locale.getDefault()): String {
    if (epochMillis <= 0L) return "—"
    val formatter = SimpleDateFormat("dd MMM yyyy, HH:mm", locale)
    return formatter.format(Date(epochMillis))
  }
}

object FileCategoryClassifier {
  private val imageExts = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp", "svg")
  private val videoExts = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
  private val audioExts = setOf("mp3", "wav", "ogg", "flac", "aac", "m4a", "opus")
  private val documentExts =
    setOf("pdf", "doc", "docx", "txt", "md", "csv", "json", "xml", "xls", "xlsx", "ppt", "pptx")
  private val apkExts = setOf("apk", "apks", "xapk")
  private val archiveExts = setOf("zip", "tar", "gz", "7z", "rar", "bz2", "xz")

  fun extensionOf(name: String): String {
    val dot = name.lastIndexOf('.')
    return if (dot in 1 until name.lastIndex) name.substring(dot + 1).lowercase(Locale.US) else ""
  }

  fun classify(name: String, mimeType: String? = null, isDirectory: Boolean = false): FileCategory {
    if (isDirectory) return FileCategory.OTHER
    val ext = extensionOf(name)
    val mime = mimeType.orEmpty().lowercase(Locale.US)
    return when {
      ext in imageExts || mime.startsWith("image/") -> FileCategory.IMAGES
      ext in videoExts || mime.startsWith("video/") -> FileCategory.VIDEOS
      ext in audioExts || mime.startsWith("audio/") -> FileCategory.AUDIO
      ext in apkExts || mime == "application/vnd.android.package-archive" -> FileCategory.APK
      ext in archiveExts || mime.contains("zip") || mime.contains("archive") || mime.contains("tar") ->
        FileCategory.ARCHIVES
      ext in documentExts || mime.startsWith("text/") || mime == "application/pdf" ->
        FileCategory.DOCUMENTS
      else -> FileCategory.OTHER
    }
  }
}
