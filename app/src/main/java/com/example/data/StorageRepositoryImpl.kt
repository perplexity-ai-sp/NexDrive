package com.example.data

import android.net.Uri
import com.example.core.common.DiagnosticLogger
import com.example.core.common.FileCategoryClassifier
import com.example.core.database.FavoriteEntity
import com.example.core.database.FileMetadataEntity
import com.example.core.database.LocalFileEntity
import com.example.core.database.NexDriveDatabase
import com.example.core.database.RecentFileEntity
import com.example.core.database.TrashItemEntity
import com.example.core.security.FileVaultCryptoEngine
import com.example.core.storage.ArchiveEngine
import com.example.core.storage.DeviceStorageInspector
import com.example.core.storage.SafStorageScanner
import com.example.core.storage.StorageAnalysisEngine
import com.example.domain.ActivityRecord
import com.example.domain.CategoryStats
import com.example.domain.DeviceStorageOverview
import com.example.domain.DuplicateGroup
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.domain.PreferencesRepository
import com.example.domain.StorageRepository
import com.example.domain.TrashItemNode
import com.example.domain.ZipEntryInfo
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class StorageRepositoryImpl(
  private val database: NexDriveDatabase,
  private val inspector: DeviceStorageInspector,
  private val scanner: SafStorageScanner,
  private val archiveEngine: ArchiveEngine,
  private val analysisEngine: StorageAnalysisEngine,
  private val preferencesRepository: PreferencesRepository,
  private val logger: DiagnosticLogger,
) : StorageRepository {

  private val statsRefreshTrigger = MutableStateFlow(0L)

  override fun observeDeviceOverview(): Flow<DeviceStorageOverview> {
    return combine(database.localFileDao().observeAll(), statsRefreshTrigger) { indexed, _ ->
      val raw = inspector.readStorageStats()
      val nonDirs = indexed.filterNot { it.isDirectory }
      val categoryMap =
        FileCategory.entries.associateWith { category ->
          val matching = nonDirs.filter { it.category == category.name }
          CategoryStats(
            category = category,
            fileCount = matching.size,
            totalBytes = matching.sumOf { it.sizeBytes },
          )
        }
      DeviceStorageOverview(
        totalBytes = raw.totalBytes,
        usedBytes = raw.usedBytes,
        availableBytes = raw.availableBytes,
        appCacheBytes = raw.appCacheBytes,
        indexedLocalBytes = nonDirs.sumOf { it.sizeBytes },
        categoryCounts = categoryMap,
      )
    }.flowOn(Dispatchers.IO)
  }

  override fun observeRecentFiles(limit: Int): Flow<List<FileNode>> {
    return combine(
      database.recentFileDao().observeRecent(limit),
      database.favoriteDao().observeFavoriteIds(),
    ) { recents, favIds ->
      val favSet = favIds.toSet()
      recents.map { entity ->
        FileNode(
          id = entity.itemId,
          name = entity.name,
          uriOrPath = entity.uriOrPath,
          parentUriOrPath = entity.parentUriOrPath,
          isDirectory = entity.isDirectory,
          sizeBytes = entity.sizeBytes,
          lastModifiedMillis = entity.accessedAtMillis,
          mimeType = entity.mimeType,
          extension = FileCategoryClassifier.extensionOf(entity.name),
          category = runCatching { FileCategory.valueOf(entity.category) }.getOrDefault(FileCategory.OTHER),
          source = runCatching { FileSource.valueOf(entity.source) }.getOrDefault(FileSource.LOCAL_WORKSPACE),
          isHidden = entity.name.startsWith("."),
          isFavorite = entity.itemId in favSet,
        )
      }
    }
  }

  override fun observeFavorites(): Flow<List<FileNode>> {
    return database.favoriteDao().observeAll().map { items ->
      items.map { entity ->
        FileNode(
          id = entity.itemId,
          name = entity.name,
          uriOrPath = entity.uriOrPath,
          parentUriOrPath = entity.parentUriOrPath,
          isDirectory = entity.isDirectory,
          sizeBytes = entity.sizeBytes,
          lastModifiedMillis = entity.addedAtMillis,
          mimeType = entity.mimeType,
          extension = FileCategoryClassifier.extensionOf(entity.name),
          category = runCatching { FileCategory.valueOf(entity.category) }.getOrDefault(FileCategory.OTHER),
          source = runCatching { FileSource.valueOf(entity.source) }.getOrDefault(FileSource.LOCAL_WORKSPACE),
          isHidden = entity.name.startsWith("."),
          isFavorite = true,
        )
      }
    }
  }

  override fun observeRecentActivities(limit: Int): Flow<List<ActivityRecord>> {
    return combine(
      database.transferTaskDao().observeRecentTransfers(limit),
      database.backupDao().observeHistory(limit),
    ) { transfers, backups ->
      val transferRecords =
        transfers.map { task ->
          ActivityRecord(
            id = "tr:${task.id}",
            title = "${task.direction}: ${task.fileName}",
            subtitle = task.status,
            timestampMillis = task.updatedAtMillis,
            isCloudEvent = true,
          )
        }
      val backupRecords =
        backups.map { entry ->
          ActivityRecord(
            id = "bk:${entry.id}",
            title = "Backup: ${entry.status}",
            subtitle = entry.summary,
            timestampMillis = entry.finishedAtMillis ?: entry.startedAtMillis,
            isCloudEvent = true,
          )
        }
      (transferRecords + backupRecords).sortedByDescending { it.timestampMillis }.take(limit)
    }
  }

  override fun observeRecycleBinCount(): Flow<Int> = database.metadataAndTrashDao().observeTrashCount()

  override fun observeTrashItems(): Flow<List<TrashItemNode>> {
    return database.metadataAndTrashDao().observeTrashItems().map { list ->
      list.map { item ->
        TrashItemNode(
          id = item.id,
          originalName = item.originalName,
          originalPath = item.originalPath,
          trashFilePath = item.trashFilePath,
          sizeBytes = item.sizeBytes,
          mimeType = item.mimeType,
          deletedAtMillis = item.deletedAtMillis,
        )
      }
    }
  }

  override fun observeAllLocalFiles(): Flow<List<FileNode>> {
    return combine(
      database.localFileDao().observeAll(),
      database.favoriteDao().observeFavoriteIds(),
    ) { entries, favIds ->
      val favSet = favIds.toSet()
      entries.map { item ->
        FileNode(
          id = item.id,
          name = item.name,
          uriOrPath = item.uriOrPath,
          parentUriOrPath = item.parentPath,
          isDirectory = item.isDirectory,
          sizeBytes = item.sizeBytes,
          lastModifiedMillis = item.lastModifiedMillis,
          mimeType = item.mimeType,
          extension = item.extension,
          category = runCatching { FileCategory.valueOf(item.category) }.getOrDefault(FileCategory.OTHER),
          source = runCatching { FileSource.valueOf(item.source) }.getOrDefault(FileSource.LOCAL_WORKSPACE),
          isHidden = item.isHidden,
          isFavorite = item.id in favSet,
        )
      }
    }
  }

  override suspend fun refreshStorageIndex() {
    val safRoots = preferencesRepository.safRoots.first()
    val scanned = scanner.scanAllIndexableFiles(safRoots)
    val now = System.currentTimeMillis()
    val entities =
      scanned.map { node ->
        LocalFileEntity(
          id = node.id,
          name = node.name,
          uriOrPath = node.uriOrPath,
          parentPath = node.parentUriOrPath,
          isDirectory = node.isDirectory,
          sizeBytes = node.sizeBytes,
          lastModifiedMillis = node.lastModifiedMillis,
          mimeType = node.mimeType,
          extension = node.extension,
          category = node.category.name,
          source = node.source.name,
          isHidden = node.isHidden,
          indexedAtMillis = now,
        )
      }
    database.localFileDao().clearAll()
    if (entities.isNotEmpty()) {
      database.localFileDao().upsertAll(entities)
    }
    statsRefreshTrigger.value = now
    logger.log("Storage", "Indexed ${entities.size} local entries across ${safRoots.size} SAF roots")
  }

  override suspend fun listDirectory(
    directoryUriOrPath: String?,
    showHidden: Boolean,
  ): Result<List<FileNode>> {
    val favIds = database.favoriteDao().observeFavoriteIds().first().toSet()
    return if (directoryUriOrPath != null && directoryUriOrPath.startsWith("content://")) {
      scanner.listSafDirectory(directoryUriOrPath, showHidden, favIds)
    } else {
      runCatching { scanner.listWorkspaceDirectory(directoryUriOrPath, showHidden, favIds) }
    }
  }

  override suspend fun createFolder(parentUriOrPath: String?, folderName: String): Result<FileNode> {
    val result = scanner.createFolder(parentUriOrPath, folderName)
    if (result.isSuccess) {
      refreshStorageIndex()
      logger.log("Storage", "Created directory: ${result.getOrNull()?.name}")
    }
    return result
  }

  override suspend fun createFile(
    parentUriOrPath: String?,
    fileName: String,
    initialContent: String,
  ): Result<FileNode> {
    val result = scanner.createFile(parentUriOrPath, fileName, initialContent)
    result.getOrNull()?.let { created ->
      recordRecentAccess(created)
      refreshStorageIndex()
      logger.log("Storage", "Created file: ${created.name}")
    }
    return result
  }

  override suspend fun renameItem(file: FileNode, newName: String): Result<FileNode> {
    val result = scanner.renameItem(file, newName)
    result.getOrNull()?.let { updated ->
      if (file.isFavorite) {
        database.favoriteDao().remove(file.id)
        toggleFavorite(updated.copy(isFavorite = false))
      }
      database.recentFileDao().remove(file.id)
      recordRecentAccess(updated)
      refreshStorageIndex()
      logger.log("Storage", "Renamed item to ${updated.name}")
    }
    return result
  }

  override suspend fun copyItems(
    items: List<FileNode>,
    destinationParentUriOrPath: String?,
  ): Result<Int> {
    return runCatching {
      var successCount = 0
      for (item in items) {
        scanner.copyItem(item, destinationParentUriOrPath).getOrThrow()
        successCount++
      }
      refreshStorageIndex()
      logger.log("Storage", "Copied $successCount item(s)")
      successCount
    }
  }

  override suspend fun moveItems(
    items: List<FileNode>,
    destinationParentUriOrPath: String?,
  ): Result<Int> {
    return runCatching {
      var successCount = 0
      for (item in items) {
        val moved = scanner.moveItem(item, destinationParentUriOrPath).getOrThrow()
        if (item.isFavorite) {
          database.favoriteDao().remove(item.id)
          toggleFavorite(moved.copy(isFavorite = false))
        }
        database.recentFileDao().remove(item.id)
        successCount++
      }
      refreshStorageIndex()
      logger.log("Storage", "Moved $successCount item(s)")
      successCount
    }
  }

  override suspend fun deleteItems(items: List<FileNode>, moveToTrash: Boolean): Result<Int> {
    return runCatching {
      var count = 0
      val now = System.currentTimeMillis()
      for (item in items) {
        if (moveToTrash && item.source == FileSource.LOCAL_WORKSPACE) {
          val trashed = scanner.moveWorkspaceItemToTrash(item).getOrThrow()
          database.metadataAndTrashDao().upsertTrashItem(
            TrashItemEntity(
              id = trashed.trashId,
              originalName = trashed.originalName,
              originalPath = trashed.originalPath,
              trashFilePath = trashed.trashFilePath,
              sizeBytes = trashed.sizeBytes,
              mimeType = trashed.mimeType,
              deletedAtMillis = now,
            ),
          )
        } else {
          scanner.deleteItemPermanently(item).getOrThrow()
        }
        database.favoriteDao().remove(item.id)
        database.recentFileDao().remove(item.id)
        count++
      }
      refreshStorageIndex()
      logger.log("Storage", "Deleted $count item(s) (trash=$moveToTrash)")
      count
    }
  }

  override suspend fun computeSha256(file: FileNode): Result<String> = scanner.computeSha256(file)

  override suspend fun findLargeFiles(minSizeBytes: Long): Result<List<FileNode>> = runCatching {
    val safRoots = preferencesRepository.safRoots.first()
    scanner
      .scanAllIndexableFiles(safRoots)
      .filter { !it.isDirectory && it.sizeBytes >= minSizeBytes }
      .sortedByDescending { it.sizeBytes }
  }

  override suspend fun findDuplicateFiles(): Result<List<DuplicateGroup>> {
    val safRoots = preferencesRepository.safRoots.first()
    val allFiles = scanner.scanAllIndexableFiles(safRoots)
    return analysisEngine.findDuplicateFiles(allFiles)
  }

  override suspend fun findEmptyFolders(): Result<List<FileNode>> {
    val safRoots = preferencesRepository.safRoots.first()
    val allEntries = scanner.scanAllIndexableFiles(safRoots)
    return analysisEngine.findEmptyFolders(allEntries, inspector.workspaceRootDir)
  }

  override suspend fun compressToZip(items: List<FileNode>, archiveName: String): Result<FileNode> {
    val result = archiveEngine.compressToZip(items, archiveName)
    return result.map { zipFile ->
      val node = scanner.fileToNode(zipFile, inspector.workspaceRootDir.absolutePath, emptySet())
      recordRecentAccess(node)
      refreshStorageIndex()
      logger.log("Archive", "Created ZIP archive ${zipFile.name}")
      node
    }
  }

  override suspend fun inspectZipArchive(file: FileNode): Result<List<ZipEntryInfo>> =
    archiveEngine.inspectZip(file)

  override suspend fun extractZipArchive(
    file: FileNode,
    destinationFolderName: String,
  ): Result<FileNode> {
    val result = archiveEngine.extractZip(file, destinationFolderName)
    return result.map { folder ->
      val node = scanner.fileToNode(folder, inspector.workspaceRootDir.absolutePath, emptySet())
      refreshStorageIndex()
      logger.log("Archive", "Extracted ${file.name} to ${folder.name}")
      node
    }
  }

  override suspend fun readTextPreview(file: FileNode, maxBytes: Int): Result<String> =
    analysisEngine.readTextPreview(file, maxBytes)

  override suspend fun encryptFileWithPassphrase(
    file: FileNode,
    passphrase: CharArray,
  ): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(!file.isDirectory) { "Select an individual file to encrypt" }
        val vaultDir = File(inspector.workspaceRootDir, "Vault").apply { if (!exists()) mkdirs() }
        val destFile = scanner.uniqueWorkspaceTarget(vaultDir, "${file.name}.nxenc")
        scanner.openInputStreamForNode(file).use { input ->
          FileOutputStream(destFile).use { output ->
            FileVaultCryptoEngine.encryptStream(input, output, file.name, passphrase)
          }
        }
        val node = scanner.fileToNode(destFile, vaultDir.absolutePath, emptySet())
        database.metadataAndTrashDao().upsertMetadata(
          FileMetadataEntity(
            itemId = node.id,
            sha256 = null,
            widthPx = null,
            heightPx = null,
            durationMillis = null,
            encryptedWithAesGcm = true,
            lastScannedMillis = System.currentTimeMillis(),
          ),
        )
        refreshStorageIndex()
        logger.log("Vault", "Encrypted ${file.name} with AES-256-GCM")
        node
      }
    }

  override suspend fun decryptFileWithPassphrase(
    file: FileNode,
    passphrase: CharArray,
  ): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(!file.isDirectory) { "Select an encrypted .nxenc file to decrypt" }
        val restoredDir =
          File(inspector.workspaceRootDir, "Decrypted").apply { if (!exists()) mkdirs() }
        val tempOut = File(restoredDir, "tmp_${System.currentTimeMillis()}")
        val originalName =
          try {
            scanner.openInputStreamForNode(file).use { input ->
              FileOutputStream(tempOut).use { output ->
                FileVaultCryptoEngine.decryptStream(input, output, passphrase)
              }
            }
          } catch (t: Throwable) {
            tempOut.delete()
            throw IllegalStateException("Decryption failed: invalid passphrase or corrupted file", t)
          }
        val safeName = originalName.trim().replace("/", "_").replace("\\", "_").ifBlank { "decrypted.bin" }
        val finalTarget = scanner.uniqueWorkspaceTarget(restoredDir, safeName)
        if (!tempOut.renameTo(finalTarget)) {
          tempOut.copyTo(finalTarget, overwrite = true)
          tempOut.delete()
        }
        val node = scanner.fileToNode(finalTarget, restoredDir.absolutePath, emptySet())
        recordRecentAccess(node)
        refreshStorageIndex()
        logger.log("Vault", "Decrypted file to $safeName")
        node
      }
    }

  override suspend fun restoreTrashItem(itemId: String): Result<Unit> {
    return runCatching {
      val item =
        database.metadataAndTrashDao().getTrashItemById(itemId)
          ?: error("Trash item not found")
      scanner.restoreTrashedFile(item.trashFilePath, item.originalPath).getOrThrow()
      database.metadataAndTrashDao().deleteTrashItemById(itemId)
      refreshStorageIndex()
      logger.log("Trash", "Restored ${item.originalName}")
    }
  }

  override suspend fun deleteTrashItemForever(itemId: String): Result<Unit> {
    return runCatching {
      val item = database.metadataAndTrashDao().getTrashItemById(itemId)
      if (item != null) {
        scanner.deleteFilePath(item.trashFilePath).getOrThrow()
      }
      database.metadataAndTrashDao().deleteTrashItemById(itemId)
      logger.log("Trash", "Permanently deleted item")
    }
  }

  override suspend fun emptyTrash(): Result<Unit> {
    return runCatching {
      val all = database.metadataAndTrashDao().observeTrashItems().first()
      for (item in all) {
        scanner.deleteFilePath(item.trashFilePath)
      }
      database.metadataAndTrashDao().clearAllTrash()
      logger.log("Trash", "Emptied local Recycle Bin (${all.size} items)")
    }
  }

  override suspend fun importMediaUri(targetDirPath: String?, sourceUri: Uri): Result<FileNode> {
    val result = scanner.importUriToWorkspace(targetDirPath, sourceUri)
    result.getOrNull()?.let { created ->
      recordRecentAccess(created)
      refreshStorageIndex()
      logger.log("Storage", "Imported media item into workspace (${created.sizeBytes} bytes)")
    }
    return result
  }

  override suspend fun toggleFavorite(file: FileNode) {
    val dao = database.favoriteDao()
    if (dao.isFavorite(file.id)) {
      dao.remove(file.id)
    } else {
      dao.upsert(
        FavoriteEntity(
          itemId = file.id,
          name = file.name,
          uriOrPath = file.uriOrPath,
          parentUriOrPath = file.parentUriOrPath,
          isDirectory = file.isDirectory,
          sizeBytes = file.sizeBytes,
          mimeType = file.mimeType,
          category = file.category.name,
          source = file.source.name,
          addedAtMillis = System.currentTimeMillis(),
        ),
      )
    }
  }

  override suspend fun recordRecentAccess(file: FileNode) {
    database.recentFileDao().upsert(
      RecentFileEntity(
        itemId = file.id,
        name = file.name,
        uriOrPath = file.uriOrPath,
        parentUriOrPath = file.parentUriOrPath,
        isDirectory = file.isDirectory,
        sizeBytes = file.sizeBytes,
        mimeType = file.mimeType,
        category = file.category.name,
        source = file.source.name,
        accessedAtMillis = System.currentTimeMillis(),
      ),
    )
  }

  override suspend fun clearAppCache(): Long {
    val freed = inspector.clearAppCache()
    statsRefreshTrigger.value = System.currentTimeMillis()
    logger.log("Storage", "Cleared app cache ($freed bytes)")
    return freed
  }
}
