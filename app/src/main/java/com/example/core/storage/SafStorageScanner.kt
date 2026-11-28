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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TrashedFileResult(
  val trashId: String,
  val originalName: String,
  val originalPath: String,
  val trashFilePath: String,
  val sizeBytes: Long,
  val mimeType: String,
)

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
        .map { file -> fileToNode(file, target.absolutePath, favoriteIds) }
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
          docToNode(child, treeOrDocUri, favoriteIds)
        }
      }
    }

  suspend fun createFolder(parentUriOrPath: String?, folderName: String): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val sanitized = sanitizeName(folderName)
        require(sanitized.isNotEmpty()) { "Folder name cannot be empty" }

        if (isContentUri(parentUriOrPath)) {
          val parentDoc =
            DocumentFile.fromTreeUri(context, Uri.parse(parentUriOrPath))
              ?: error("Parent SAF directory unavailable")
          val uniqueName = uniqueSafName(parentDoc, sanitized, isDirectory = true)
          val created = parentDoc.createDirectory(uniqueName) ?: error("Could not create SAF folder")
          docToNode(created, parentUriOrPath!!, emptySet())
        } else {
          val parentDir = resolveWorkspaceDir(parentUriOrPath)
          val newDir = uniqueWorkspaceTarget(parentDir, sanitized)
          if (!newDir.mkdirs()) {
            error("Unable to create directory")
          }
          fileToNode(newDir, parentDir.absolutePath, emptySet())
        }
      }
    }

  suspend fun createFile(
    parentUriOrPath: String?,
    fileName: String,
    initialContent: String = "",
  ): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val sanitized = sanitizeName(fileName)
        require(sanitized.isNotEmpty()) { "File name cannot be empty" }
        val ext = FileCategoryClassifier.extensionOf(sanitized)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "text/plain"

        if (isContentUri(parentUriOrPath)) {
          val parentDoc =
            DocumentFile.fromTreeUri(context, Uri.parse(parentUriOrPath))
              ?: error("Parent SAF directory unavailable")
          val uniqueName = uniqueSafName(parentDoc, sanitized, isDirectory = false)
          val created = parentDoc.createFile(mime, uniqueName) ?: error("Could not create SAF file")
          if (initialContent.isNotEmpty()) {
            context.contentResolver.openOutputStream(created.uri)?.use { out ->
              out.write(initialContent.toByteArray(Charsets.UTF_8))
            }
          }
          docToNode(created, parentUriOrPath!!, emptySet())
        } else {
          val parentDir = resolveWorkspaceDir(parentUriOrPath)
          val targetFile = uniqueWorkspaceTarget(parentDir, sanitized)
          targetFile.writeText(initialContent, Charsets.UTF_8)
          fileToNode(targetFile, parentDir.absolutePath, emptySet())
        }
      }
    }

  suspend fun renameItem(file: FileNode, newName: String): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val sanitized = sanitizeName(newName)
        require(sanitized.isNotEmpty()) { "New name cannot be empty" }

        if (file.source == FileSource.LOCAL_SAF) {
          val uri = Uri.parse(file.uriOrPath)
          val doc =
            DocumentFile.fromSingleUri(context, uri)
              ?: DocumentFile.fromTreeUri(context, uri)
              ?: error("Unable to open SAF item")
          if (!doc.renameTo(sanitized)) {
            error("SAF provider refused rename")
          }
          docToNode(doc, file.parentUriOrPath, if (file.isFavorite) setOf("saf:${doc.uri}") else emptySet())
            .copy(isFavorite = file.isFavorite)
        } else {
          val current = File(file.uriOrPath)
          require(current.exists()) { "File does not exist" }
          val parent = current.parentFile ?: inspector.workspaceRootDir
          val target = File(parent, sanitized)
          require(!target.exists()) { "An item named '$sanitized' already exists" }
          if (!current.renameTo(target)) {
            error("Unable to rename item")
          }
          fileToNode(target, parent.absolutePath, emptySet()).copy(isFavorite = file.isFavorite)
        }
      }
    }

  suspend fun copyItem(item: FileNode, destinationParentUriOrPath: String?): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (item.isDirectory) {
          val srcNorm = item.uriOrPath.trimEnd('/')
          val dstNorm = (destinationParentUriOrPath ?: inspector.workspaceRootDir.absolutePath).trimEnd('/')
          require(srcNorm != dstNorm && !dstNorm.startsWith("$srcNorm/")) {
            "Cannot copy a folder into itself"
          }
        }
        if (isContentUri(destinationParentUriOrPath)) {
          val destParent =
            DocumentFile.fromTreeUri(context, Uri.parse(destinationParentUriOrPath))
              ?: error("Destination SAF folder unavailable")
          copyIntoSaf(item, destParent, destinationParentUriOrPath!!)
        } else {
          val destDir = resolveWorkspaceDir(destinationParentUriOrPath)
          copyIntoWorkspace(item, destDir)
        }
      }
    }

  suspend fun moveItem(item: FileNode, destinationParentUriOrPath: String?): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (item.source == FileSource.LOCAL_WORKSPACE && !isContentUri(destinationParentUriOrPath)) {
          val src = File(item.uriOrPath)
          val destParent = resolveWorkspaceDir(destinationParentUriOrPath)
          val dest = uniqueWorkspaceTarget(destParent, src.name)
          require(src.canonicalPath != destParent.canonicalPath && !destParent.canonicalPath.startsWith("${src.canonicalPath}/")) {
            "Cannot move a folder into itself"
          }
          if (src.renameTo(dest)) {
            return@runCatching fileToNode(dest, destParent.absolutePath, emptySet())
              .copy(isFavorite = item.isFavorite)
          }
        }
        val copied = copyItem(item, destinationParentUriOrPath).getOrThrow()
        deleteItemPermanently(item).getOrThrow()
        copied.copy(isFavorite = item.isFavorite)
      }
    }

  suspend fun moveWorkspaceItemToTrash(item: FileNode): Result<TrashedFileResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(item.source == FileSource.LOCAL_WORKSPACE) { "Only local workspace items support Recycle Bin" }
        val src = File(item.uriOrPath)
        require(src.exists()) { "Source item no longer exists" }
        val trashId = UUID.randomUUID().toString()
        val trashDest = File(inspector.trashRootDir, "${trashId}_${src.name}")
        val size = computeRecursiveSize(src)
        if (!src.renameTo(trashDest)) {
          copyFileRecursive(src, trashDest)
          src.deleteRecursively()
        }
        TrashedFileResult(
          trashId = trashId,
          originalName = item.name,
          originalPath = item.uriOrPath,
          trashFilePath = trashDest.absolutePath,
          sizeBytes = size,
          mimeType = item.mimeType,
        )
      }
    }

  suspend fun restoreTrashedFile(trashFilePath: String, originalPath: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trashed = File(trashFilePath)
        require(trashed.exists()) { "Trashed item no longer exists on disk" }
        val desired = File(originalPath)
        val parent = desired.parentFile?.apply { mkdirs() } ?: inspector.workspaceRootDir
        val finalTarget = uniqueWorkspaceTarget(parent, desired.name)
        if (!trashed.renameTo(finalTarget)) {
          copyFileRecursive(trashed, finalTarget)
          trashed.deleteRecursively()
        }
        Unit
      }
    }

  suspend fun deleteFilePath(path: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val file = File(path)
        if (file.exists()) {
          file.deleteRecursively()
        }
        Unit
      }
    }

  suspend fun deleteItemPermanently(item: FileNode): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (item.source == FileSource.LOCAL_SAF) {
          val uri = Uri.parse(item.uriOrPath)
          val doc =
            DocumentFile.fromSingleUri(context, uri)
              ?: DocumentFile.fromTreeUri(context, uri)
              ?: error("SAF item unavailable")
          if (!doc.delete()) {
            error("Unable to delete SAF item")
          }
        } else {
          val file = File(item.uriOrPath)
          if (file.exists() && !file.deleteRecursively()) {
            error("Unable to delete workspace item")
          }
        }
        Unit
      }
    }

  suspend fun computeSha256(file: FileNode): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(!file.isDirectory) { "SHA-256 checksum requires a file, not a folder" }
        val digest = MessageDigest.getInstance("SHA-256")
        openInputStreamForNode(file).use { input ->
          val buffer = ByteArray(8192)
          var read = input.read(buffer)
          while (read != -1) {
            digest.update(buffer, 0, read)
            read = input.read(buffer)
          }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
      }
    }

  suspend fun importUriToWorkspace(targetDirPath: String?, sourceUri: Uri): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val displayName = resolveDisplayName(sourceUri) ?: "imported_${System.currentTimeMillis()}"
        val targetDir = resolveWorkspaceDir(targetDirPath)
        val destination = uniqueWorkspaceTarget(targetDir, displayName)
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
          FileOutputStream(destination).use { output -> input.copyTo(output) }
        } ?: error("Unable to open selected media stream")

        val ext = FileCategoryClassifier.extensionOf(destination.name)
        val mime =
          context.contentResolver.getType(sourceUri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
        fileToNode(destination, targetDir.absolutePath, emptySet()).copy(mimeType = mime)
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

  private fun copyIntoWorkspace(item: FileNode, destDir: File): FileNode {
    val target = uniqueWorkspaceTarget(destDir, item.name)
    if (item.source == FileSource.LOCAL_WORKSPACE) {
      copyFileRecursive(File(item.uriOrPath), target)
    } else {
      val srcDoc =
        DocumentFile.fromTreeUri(context, Uri.parse(item.uriOrPath))
          ?: DocumentFile.fromSingleUri(context, Uri.parse(item.uriOrPath))
          ?: error("Unable to read SAF source")
      copySafToLocalFile(srcDoc, target)
    }
    return fileToNode(target, destDir.absolutePath, emptySet())
  }

  private fun copyIntoSaf(item: FileNode, destParent: DocumentFile, destParentUri: String): FileNode {
    val uniqueName = uniqueSafName(destParent, item.name, item.isDirectory)
    if (item.isDirectory) {
      val createdDir = destParent.createDirectory(uniqueName) ?: error("Could not create SAF folder")
      if (item.source == FileSource.LOCAL_WORKSPACE) {
        File(item.uriOrPath).listFiles()?.forEach { child ->
          val childNode = fileToNode(child, item.uriOrPath, emptySet())
          copyIntoSaf(childNode, createdDir, createdDir.uri.toString())
        }
      } else {
        val srcDoc = DocumentFile.fromTreeUri(context, Uri.parse(item.uriOrPath))
        srcDoc?.listFiles()?.forEach { child ->
          val childNode = docToNode(child, item.uriOrPath, emptySet())
          copyIntoSaf(childNode, createdDir, createdDir.uri.toString())
        }
      }
      return docToNode(createdDir, destParentUri, emptySet())
    } else {
      val createdFile =
        destParent.createFile(item.mimeType.ifBlank { "application/octet-stream" }, uniqueName)
          ?: error("Could not create SAF file")
      openInputStreamForNode(item).use { input ->
        context.contentResolver.openOutputStream(createdFile.uri)?.use { output ->
          copyStream(input, output)
        } ?: error("Unable to open destination SAF stream")
      }
      return docToNode(createdFile, destParentUri, emptySet())
    }
  }

  private fun copySafToLocalFile(srcDoc: DocumentFile, dest: File) {
    if (srcDoc.isDirectory) {
      dest.mkdirs()
      srcDoc.listFiles().forEach { child ->
        val name = child.name ?: return@forEach
        copySafToLocalFile(child, File(dest, name))
      }
    } else {
      context.contentResolver.openInputStream(srcDoc.uri)?.use { input ->
        FileOutputStream(dest).use { output -> copyStream(input, output) }
      } ?: error("Unable to read SAF file stream")
    }
  }

  private fun copyFileRecursive(src: File, dest: File) {
    if (src.isDirectory) {
      dest.mkdirs()
      src.listFiles()?.forEach { child -> copyFileRecursive(child, File(dest, child.name)) }
    } else {
      FileInputStream(src).use { input ->
        FileOutputStream(dest).use { output -> copyStream(input, output) }
      }
    }
  }

  private fun copyStream(input: InputStream, output: OutputStream) {
    val buffer = ByteArray(16 * 1024)
    var read = input.read(buffer)
    while (read != -1) {
      output.write(buffer, 0, read)
      read = input.read(buffer)
    }
  }

  fun openInputStreamForNode(file: FileNode): InputStream {
    return if (file.source == FileSource.LOCAL_SAF) {
      context.contentResolver.openInputStream(Uri.parse(file.uriOrPath))
        ?: error("Unable to read SAF file")
    } else {
      FileInputStream(File(file.uriOrPath))
    }
  }

  private fun resolveWorkspaceDir(path: String?): File {
    val root = inspector.workspaceRootDir
    if (path.isNullOrBlank() || isContentUri(path)) return root
    val candidate = File(path)
    return if (candidate.canonicalPath.startsWith(root.canonicalPath) && candidate.exists() && candidate.isDirectory) {
      candidate
    } else {
      root
    }
  }

  fun uniqueWorkspaceTarget(parentDir: File, desiredName: String): File {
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

  private fun uniqueSafName(parentDoc: DocumentFile, desiredName: String, isDirectory: Boolean): String {
    val existingNames = parentDoc.listFiles().mapNotNull { it.name }.toSet()
    if (desiredName !in existingNames) return desiredName
    val dot = if (!isDirectory) desiredName.lastIndexOf('.') else -1
    val base = if (dot > 0) desiredName.substring(0, dot) else desiredName
    val ext = if (dot > 0) desiredName.substring(dot) else ""
    var counter = 1
    var candidate = "$base ($counter)$ext"
    while (candidate in existingNames) {
      counter++
      candidate = "$base ($counter)$ext"
    }
    return candidate
  }

  private fun computeRecursiveSize(file: File): Long {
    if (file.isFile) return file.length()
    return file.listFiles()?.sumOf { computeRecursiveSize(it) } ?: 0L
  }

  private fun sanitizeName(raw: String): String =
    raw.trim().replace("/", "_").replace("\\", "_")

  private fun isContentUri(path: String?): Boolean =
    path != null && path.startsWith("content://")

  fun fileToNode(file: File, parentPath: String, favoriteIds: Set<String>): FileNode {
    val ext = if (file.isDirectory) "" else FileCategoryClassifier.extensionOf(file.name)
    val mime =
      if (file.isDirectory) "inode/directory"
      else MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    val id = "ws:${file.absolutePath}"
    return FileNode(
      id = id,
      name = file.name,
      uriOrPath = file.absolutePath,
      parentUriOrPath = parentPath,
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

  private fun docToNode(doc: DocumentFile, parentUri: String, favoriteIds: Set<String>): FileNode {
    val name = doc.name ?: "Unnamed"
    val isDir = doc.isDirectory
    val ext = if (isDir) "" else FileCategoryClassifier.extensionOf(name)
    val mime = doc.type ?: if (isDir) "inode/directory" else "application/octet-stream"
    val uriStr = doc.uri.toString()
    val id = "saf:$uriStr"
    return FileNode(
      id = id,
      name = name,
      uriOrPath = uriStr,
      parentUriOrPath = parentUri,
      isDirectory = isDir,
      sizeBytes = if (isDir) 0L else doc.length(),
      lastModifiedMillis = doc.lastModified(),
      mimeType = mime,
      extension = ext,
      category = FileCategoryClassifier.classify(name, mime, isDir),
      source = FileSource.LOCAL_SAF,
      isHidden = name.startsWith("."),
      isFavorite = id in favoriteIds,
    )
  }

  private fun scanWorkspaceRecursive(dir: File, out: MutableList<FileNode>, depth: Int) {
    if (depth > 3 || out.size >= MAX_INDEX_ITEMS) return
    val children = dir.listFiles() ?: return
    for (child in children) {
      if (out.size >= MAX_INDEX_ITEMS) break
      out += fileToNode(child, dir.absolutePath, emptySet())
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
      if (child.name == null) continue
      out += docToNode(child, parentUri, emptySet())
      if (child.isDirectory) {
        scanSafRecursive(child, child.uri.toString(), out, depth + 1)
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
