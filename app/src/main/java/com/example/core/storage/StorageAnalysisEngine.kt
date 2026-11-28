package com.example.core.storage

import android.content.Context
import android.net.Uri
import com.example.domain.DuplicateGroup
import com.example.domain.FileNode
import com.example.domain.FileSource
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs real on-device storage diagnostics:
 * - Two-pass Size + SHA-256 Duplicate Finder
 * - Empty Folder Detector
 * - Safe Text/Code Preview Loader
 */
class StorageAnalysisEngine(
  private val context: Context,
  private val scanner: SafStorageScanner,
) {

  suspend fun findDuplicateFiles(allFiles: List<FileNode>): Result<List<DuplicateGroup>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val candidates =
          allFiles
            .filter { !it.isDirectory && it.sizeBytes > 0L }
            .groupBy { it.sizeBytes }
            .filterValues { it.size > 1 }

        val groups = mutableListOf<DuplicateGroup>()
        for ((sizeBytes, sameSizeFiles) in candidates) {
          val byHash = mutableMapOf<String, MutableList<FileNode>>()
          for (node in sameSizeFiles) {
            val hash = scanner.computeSha256(node).getOrNull() ?: continue
            byHash.getOrPut(hash) { mutableListOf() }.add(node)
          }
          for ((hash, matches) in byHash) {
            if (matches.size > 1) {
              groups += DuplicateGroup(sha256 = hash, sizeBytes = sizeBytes, files = matches)
            }
          }
        }
        groups.sortedByDescending { it.reclaimableBytes }
      }
    }

  suspend fun findEmptyFolders(allEntries: List<FileNode>, workspaceRoot: File): Result<List<FileNode>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val emptyDirs = mutableListOf<FileNode>()
        for (entry in allEntries) {
          if (!entry.isDirectory) continue
          if (entry.source == FileSource.LOCAL_WORKSPACE) {
            val dir = File(entry.uriOrPath)
            if (dir.exists() && dir.isDirectory && dir.canonicalPath != workspaceRoot.canonicalPath) {
              if (dir.listFiles()?.isEmpty() == true) {
                emptyDirs += entry
              }
            }
          }
        }
        emptyDirs
      }
    }

  suspend fun readTextPreview(file: FileNode, maxBytes: Int = 65_536): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(!file.isDirectory) { "Folders cannot be previewed as text" }
        openStream(file).use { input ->
          val buffer = ByteArray(maxBytes)
          val read = input.read(buffer)
          if (read <= 0) "" else String(buffer, 0, read, Charsets.UTF_8)
        }
      }
    }

  private fun openStream(file: FileNode): InputStream {
    return if (file.source == FileSource.LOCAL_SAF) {
      context.contentResolver.openInputStream(Uri.parse(file.uriOrPath))
        ?: error("Unable to open SAF stream")
    } else {
      FileInputStream(File(file.uriOrPath))
    }
  }
}
