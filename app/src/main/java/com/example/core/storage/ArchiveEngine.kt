package com.example.core.storage

import android.content.Context
import android.net.Uri
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.domain.ZipEntryInfo
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Handles real ZIP archive creation, inspection, and Zip-Slip-safe extraction inside NexDrive Workspace.
 */
class ArchiveEngine(
  private val context: Context,
  private val workspaceRootDir: File,
) {

  suspend fun compressToZip(items: List<FileNode>, archiveName: String): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(items.isNotEmpty()) { "Select at least one file or folder to archive" }
        val cleanName = archiveName.trim().replace("/", "_").replace("\\", "_")
        require(cleanName.isNotEmpty()) { "Archive name cannot be empty" }
        val finalName = if (cleanName.endsWith(".zip", ignoreCase = true)) cleanName else "$cleanName.zip"
        val destZip = uniqueWorkspaceFile(workspaceRootDir, finalName)

        ZipOutputStream(BufferedOutputStream(FileOutputStream(destZip))).use { zipOut ->
          val seenEntries = mutableSetOf<String>()
          for (item in items) {
            if (item.source == FileSource.LOCAL_WORKSPACE) {
              val srcFile = File(item.uriOrPath)
              if (srcFile.exists()) {
                writeFileToZip(srcFile, srcFile.name, zipOut, seenEntries)
              }
            } else if (item.source == FileSource.LOCAL_SAF && !item.isDirectory) {
              val entryName = uniqueEntryName(item.name, seenEntries)
              zipOut.putNextEntry(ZipEntry(entryName))
              context.contentResolver.openInputStream(Uri.parse(item.uriOrPath))?.use { input ->
                input.copyTo(zipOut)
              }
              zipOut.closeEntry()
            }
          }
        }
        destZip
      }
    }

  suspend fun inspectZip(file: FileNode): Result<List<ZipEntryInfo>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val entries = mutableListOf<ZipEntryInfo>()
        openStream(file).use { raw ->
          ZipInputStream(BufferedInputStream(raw)).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null && entries.size < MAX_INSPECT_ENTRIES) {
              entries +=
                ZipEntryInfo(
                  entryName = entry.name,
                  sizeBytes = entry.size.coerceAtLeast(0L),
                  compressedBytes = entry.compressedSize.coerceAtLeast(0L),
                  isDirectory = entry.isDirectory,
                )
              zipIn.closeEntry()
              entry = zipIn.nextEntry
            }
          }
        }
        entries
      }
    }

  suspend fun extractZip(file: FileNode, destinationFolderName: String): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanFolder = destinationFolderName.trim().replace("/", "_").replace("\\", "_")
        require(cleanFolder.isNotEmpty()) { "Destination folder name cannot be empty" }
        val targetRoot = uniqueWorkspaceFile(workspaceRootDir, cleanFolder)
        if (!targetRoot.mkdirs()) {
          error("Could not create extraction directory")
        }
        val canonicalRoot = targetRoot.canonicalPath

        openStream(file).use { raw ->
          ZipInputStream(BufferedInputStream(raw)).use { zipIn ->
            var entry = zipIn.nextEntry
            var extractedCount = 0
            while (entry != null && extractedCount < MAX_EXTRACT_ENTRIES) {
              val resolved = File(targetRoot, entry.name)
              val canonicalDest = resolved.canonicalPath
              // Zip Slip protection
              if (!canonicalDest.startsWith("$canonicalRoot/") && canonicalDest != canonicalRoot) {
                throw SecurityException("Blocked unsafe ZIP entry path: ${entry.name}")
              }
              if (entry.isDirectory) {
                resolved.mkdirs()
              } else {
                resolved.parentFile?.mkdirs()
                FileOutputStream(resolved).use { out -> zipIn.copyTo(out) }
              }
              zipIn.closeEntry()
              extractedCount++
              entry = zipIn.nextEntry
            }
          }
        }
        targetRoot
      }
    }

  private fun writeFileToZip(
    file: File,
    entryPath: String,
    zipOut: ZipOutputStream,
    seen: MutableSet<String>,
  ) {
    if (file.isDirectory) {
      val dirEntry = if (entryPath.endsWith("/")) entryPath else "$entryPath/"
      if (seen.add(dirEntry)) {
        zipOut.putNextEntry(ZipEntry(dirEntry))
        zipOut.closeEntry()
      }
      file.listFiles()?.forEach { child ->
        writeFileToZip(child, "$dirEntry${child.name}", zipOut, seen)
      }
    } else {
      val unique = uniqueEntryName(entryPath, seen)
      zipOut.putNextEntry(ZipEntry(unique))
      FileInputStream(file).use { it.copyTo(zipOut) }
      zipOut.closeEntry()
    }
  }

  private fun uniqueEntryName(desired: String, seen: MutableSet<String>): String {
    if (seen.add(desired)) return desired
    var idx = 1
    while (!seen.add("${idx}_$desired")) idx++
    return "${idx}_$desired"
  }

  private fun uniqueWorkspaceFile(parentDir: File, desiredName: String): File {
    var candidate = File(parentDir, desiredName)
    if (!candidate.exists()) return candidate
    val dot = desiredName.lastIndexOf('.')
    val base = if (dot > 0) desiredName.substring(0, dot) else desiredName
    val ext = if (dot > 0) desiredName.substring(dot) else ""
    var counter = 1
    while (candidate.exists()) {
      candidate = File(parentDir, "$base ($counter)$ext")
      counter++
    }
    return candidate
  }

  private fun openStream(file: FileNode): InputStream {
    return if (file.source == FileSource.LOCAL_SAF) {
      context.contentResolver.openInputStream(Uri.parse(file.uriOrPath))
        ?: error("Unable to open SAF archive")
    } else {
      FileInputStream(File(file.uriOrPath))
    }
  }

  companion object {
    private const val MAX_INSPECT_ENTRIES = 500
    private const val MAX_EXTRACT_ENTRIES = 2000
  }
}
