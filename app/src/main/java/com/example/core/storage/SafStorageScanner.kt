package com.example.core.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import com.example.core.common.FileCategoryClassifier
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.domain.SafRootInfo
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SafStorageScanner(
  private val context: Context,
  private val inspector: DeviceStorageInspector,
) {

  suspend fun listWorkspaceDirectory(
    dirPath: String?,
    showHidden: Boolean,
    favoriteIds: Set<String>,
  ): List<FileNode> =
    withContext(Dispatchers.IO) {
      val root = inspector.workspaceRootDir
      val target =
        if (dirPath.isNullOrBlank()) root
        else {
          val candidate = File(dirPath)
          if (candidate.canonicalPath.startsWith(root.canonicalPath) && candidate.exists()) candidate
          else root
        }
      val children = target.listFiles()?.toList().orEmpty()
      children
        .filter { showHidden || !it.name.startsWith(".") }
        .map { file ->
          val ext = if (file.isDirectory) "" else FileCategoryClassifier.extensionOf(file.name)
          val mime =
            if (file.isDirectory) "inode/directory"
            else MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
          val id = "ws:${file.absolutePath}"
          FileNode(
            id = id,
            name = file.name,
            uriOrPath = file.absolutePath,
            parentUriOrPath = target.absolutePath,
            isDirectory = file.isDirectory,
            sizeBytes = if (file.isDirectory) 0L else file.length(),
            lastModifiedMillis = file.lastModified(),
            mimeType = mime,
            extension = ext,
            category = FileCategoryClassifier.classify(file.name, mime, file.isDirectory),
            source = FileSource.LOCAL_WORKSPACE,
            isHidden = file.name.startsWith("."),
            isFavorite = id in favoriteIds,
          )
        }
    }

  suspend fun listSafDirectory(
    treeOrDocUri: String,
    showHidden: Boolean,
    favoriteIds: Set<String>,
  ): Result<List<FileNode>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val parsedUri = Uri.parse(treeOrDocUri)
        val doc =
          DocumentFile.fromTreeUri(context, parsedUri)
            ?: DocumentFile.fromSingleUri(context, parsedUri)
            ?: error("Unable to open SAF directory")

        if (!doc.canRead()) {
          error("Permission denied for selected SAF directory")
        }

        doc.listFiles().mapNotNull { child ->
          val name = child.name ?: return@mapNotNull null
          val hidden = name.startsWith(".")
          if (!showHidden && hidden) return@mapNotNull null
          val isDir = child.isDirectory
          val ext = if (isDir) "" else FileCategoryClassifier.extensionOf(name)
          val mime = child.type ?: if (isDir) "inode/directory" else "application/octet-stream"
          val uriStr = child.uri.toString()
          val id = "saf:$uriStr"
          FileNode(
            id = id,
            name = name,
            uriOrPath = uriStr,
            parentUriOrPath = treeOrDocUri,
            isDirectory = isDir,
            sizeBytes = if (isDir) 0L else child.length(),
            lastModifiedMillis = child.lastModified(),
            mimeType = mime,
            extension = ext,
            category = FileCategoryClassifier.classify(name, mime, isDir),
            source = FileSource.LOCAL_SAF,
            isHidden = hidden,
            isFavorite = id in favoriteIds,
          )
        }
      }
    }

  suspend fun createFolder(parentUriOrPath: String?, folderName: String): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val sanitized = folderName.trim().replace("/", "_")
        require(sanitized.isNotEmpty()) { "Folder name cannot be empty" }

        if (parentUriOrPath != null && parentUriOrPath.startsWith("content://")) {
          val parentDoc =
            DocumentFile.fromTreeUri(context, Uri.parse(parentUriOrPath))
              ?: error("Parent SAF directory unavailable")
          val created = parentDoc.createDirectory(sanitized) ?: error("Could not create SAF folder")
          val uriStr = created.uri.toString()
          FileNode(
            id = "saf:$uriStr",
            name = created.name ?: sanitized,
            uriOrPath = uriStr,
            parentUriOrPath = parentUriOrPath,
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedMillis = created.lastModified(),
            mimeType = "inode/directory",
            extension = "",
            category = FileCategoryClassifier.classify(sanitized, null, true),
            source = FileSource.LOCAL_SAF,
            isHidden = sanitized.startsWith("."),
          )
        } else {
          val parentDir =
            if (parentUriOrPath.isNullOrBlank()) inspector.workspaceRootDir else File(parentUriOrPath)
          val newDir = File(parentDir, sanitized)
          if (!newDir.exists() && !newDir.mkdirs()) {
            error("Unable to create directory")
          }
          FileNode(
            id = "ws:${newDir.absolutePath}",
            name = newDir.name,
            uriOrPath = newDir.absolutePath,
            parentUriOrPath = parentDir.absolutePath,
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedMillis = newDir.lastModified(),
            mimeType = "inode/directory",
            extension = "",
            category = FileCategoryClassifier.classify(newDir.name, null, true),
            source = FileSource.LOCAL_WORKSPACE,
            isHidden = newDir.name.startsWith("."),
          )
        }
      }
    }

  suspend fun importUriToWorkspace(targetDirPath: String?, sourceUri: Uri): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val displayName = resolveDisplayName(sourceUri) ?: "imported_${System.currentTimeMillis()}"
        val targetDir =
          if (!targetDirPath.isNullOrBlank() && !targetDirPath.startsWith("content://")) {
            File(targetDirPath).takeIf { it.exists() && it.isDirectory } ?: inspector.workspaceRootDir
          } else {
            inspector.workspaceRootDir
          }
        var destination = File(targetDir, displayName)
        var counter = 1
        while (destination.exists()) {
          val base = displayName.substringBeforeLast('.')
          val ext = FileCategoryClassifier.extensionOf(displayName)
          val suffix = if (ext.isNotEmpty()) ".$ext" else ""
          destination = File(targetDir, "${base}_$counter$suffix")
          counter++
        }
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
          FileOutputStream(destination).use { output -> input.copyTo(output) }
        } ?: error("Unable to open selected media stream")

        val ext = FileCategoryClassifier.extensionOf(destination.name)
        val mime =
          context.contentResolver.getType(sourceUri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
        FileNode(
          id = "ws:${destination.absolutePath}",
          name = destination.name,
          uriOrPath = destination.absolutePath,
          parentUriOrPath = targetDir.absolutePath,
          isDirectory = false,
          sizeBytes = destination.length(),
          lastModifiedMillis = destination.lastModified(),
          mimeType = mime,
          extension = ext,
          category = FileCategoryClassifier.classify(destination.name, mime, false),
          source = FileSource.LOCAL_WORKSPACE,
          isHidden = destination.name.startsWith("."),
        )
      }
    }

  suspend fun scanAllIndexableFiles(safRoots: List<SafRootInfo>): List<FileNode> =
    withContext(Dispatchers.IO) {
      val results = mutableListOf<FileNode>()
      scanWorkspaceRecursive(inspector.workspaceRootDir, results, depth = 0)
      for (root in safRoots) {
        runCatching {
          val doc = DocumentFile.fromTreeUri(context, Uri.parse(root.uriString))
          if (doc != null && doc.canRead()) {
            scanSafRecursive(doc, root.uriString, results, depth = 0)
          }
        }
      }
      results
    }

  private fun scanWorkspaceRecursive(dir: File, out: MutableList<FileNode>, depth: Int) {
    if (depth > 3 || out.size >= MAX_INDEX_ITEMS) return
    val children = dir.listFiles() ?: return
    for (child in children) {
      if (out.size >= MAX_INDEX_ITEMS) break
      val ext = if (child.isDirectory) "" else FileCategoryClassifier.extensionOf(child.name)
      val mime =
        if (child.isDirectory) "inode/directory"
        else MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
      out +=
        FileNode(
          id = "ws:${child.absolutePath}",
          name = child.name,
          uriOrPath = child.absolutePath,
          parentUriOrPath = dir.absolutePath,
          isDirectory = child.isDirectory,
          sizeBytes = if (child.isDirectory) 0L else child.length(),
          lastModifiedMillis = child.lastModified(),
          mimeType = mime,
          extension = ext,
          category = FileCategoryClassifier.classify(child.name, mime, child.isDirectory),
          source = FileSource.LOCAL_WORKSPACE,
          isHidden = child.name.startsWith("."),
        )
      if (child.isDirectory) {
        scanWorkspaceRecursive(child, out, depth + 1)
      }
    }
  }

  private fun scanSafRecursive(
    doc: DocumentFile,
    parentUri: String,
    out: MutableList<FileNode>,
    depth: Int,
  ) {
    if (depth > 2 || out.size >= MAX_INDEX_ITEMS) return
    for (child in doc.listFiles()) {
      if (out.size >= MAX_INDEX_ITEMS) break
      val name = child.name ?: continue
      val isDir = child.isDirectory
      val ext = if (isDir) "" else FileCategoryClassifier.extensionOf(name)
      val mime = child.type ?: if (isDir) "inode/directory" else "application/octet-stream"
      val uriStr = child.uri.toString()
      out +=
        FileNode(
          id = "saf:$uriStr",
          name = name,
          uriOrPath = uriStr,
          parentUriOrPath = parentUri,
          isDirectory = isDir,
          sizeBytes = if (isDir) 0L else child.length(),
          lastModifiedMillis = child.lastModified(),
          mimeType = mime,
          extension = ext,
          category = FileCategoryClassifier.classify(name, mime, isDir),
          source = FileSource.LOCAL_SAF,
          isHidden = name.startsWith("."),
        )
      if (isDir) {
        scanSafRecursive(child, uriStr, out, depth + 1)
      }
    }
  }

  private fun resolveDisplayName(uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
      if (it.moveToFirst()) {
        val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0) return it.getString(index)
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
  }

  companion object {
    private const val MAX_INDEX_ITEMS = 1200
  }
}
