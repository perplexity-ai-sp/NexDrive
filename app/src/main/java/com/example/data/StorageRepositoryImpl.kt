package com.example.data

import android.net.Uri
import com.example.core.common.DiagnosticLogger
import com.example.core.common.FileCategoryClassifier
import com.example.core.database.FavoriteEntity
import com.example.core.database.LocalFileEntity
import com.example.core.database.NexDriveDatabase
import com.example.core.database.RecentFileEntity
import com.example.core.storage.DeviceStorageInspector
import com.example.core.storage.SafStorageScanner
import com.example.domain.ActivityRecord
import com.example.domain.CategoryStats
import com.example.domain.DeviceStorageOverview
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.domain.PreferencesRepository
import com.example.domain.StorageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class StorageRepositoryImpl(
  private val database: NexDriveDatabase,
  private val inspector: DeviceStorageInspector,
  private val scanner: SafStorageScanner,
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
    }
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
