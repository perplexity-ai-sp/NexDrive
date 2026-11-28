package com.example.core.storage

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RawDeviceStorageStats(
  val totalBytes: Long,
  val availableBytes: Long,
  val usedBytes: Long,
  val appCacheBytes: Long,
)

class DeviceStorageInspector(private val context: Context) {

  val workspaceRootDir: File
    get() = File(context.filesDir, "NexDriveWorkspace").apply { if (!exists()) mkdirs() }

  val trashRootDir: File
    get() = File(context.filesDir, "NexDriveTrash").apply { if (!exists()) mkdirs() }

  suspend fun readStorageStats(): RawDeviceStorageStats =
    withContext(Dispatchers.IO) {
      val path = Environment.getDataDirectory().absolutePath
      val stat = StatFs(path)
      val total = stat.totalBytes
      val available = stat.availableBytes
      val used = (total - available).coerceAtLeast(0L)
      val cacheBytes = calculateDirSize(context.cacheDir) + calculateDirSize(context.externalCacheDir)
      RawDeviceStorageStats(
        totalBytes = total,
        availableBytes = available,
        usedBytes = used,
        appCacheBytes = cacheBytes,
      )
    }

  suspend fun clearAppCache(): Long =
    withContext(Dispatchers.IO) {
      val before = calculateDirSize(context.cacheDir) + calculateDirSize(context.externalCacheDir)
      deleteContents(context.cacheDir)
      context.externalCacheDir?.let { deleteContents(it) }
      val after = calculateDirSize(context.cacheDir) + calculateDirSize(context.externalCacheDir)
      (before - after).coerceAtLeast(0L)
    }

  private fun calculateDirSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    var sum = 0L
    dir.listFiles()?.forEach { child ->
      sum += if (child.isDirectory) calculateDirSize(child) else child.length()
    }
    return sum
  }

  private fun deleteContents(dir: File?) {
    if (dir == null || !dir.exists()) return
    dir.listFiles()?.forEach { child ->
      if (child.isDirectory) {
        deleteContents(child)
        child.delete()
      } else {
        child.delete()
      }
    }
  }
}
