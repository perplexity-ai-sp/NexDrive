package com.example.data

import com.example.core.common.FileCategoryClassifier
import com.example.core.database.NexDriveDatabase
import com.example.core.database.SearchHistoryEntity
import com.example.domain.FileCategory
import com.example.domain.FileNode
import com.example.domain.FileSource
import com.example.domain.SearchRepository
import com.example.domain.SearchScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

class SearchRepositoryImpl(private val database: NexDriveDatabase) : SearchRepository {

  override fun observeRecentSearches(): Flow<List<String>> =
    database.searchHistoryDao().observeRecentQueries()

  override fun searchFiles(query: String, scope: SearchScope): Flow<List<FileNode>> {
    val cleanQuery = query.trim()
    val localFlow =
      if (scope == SearchScope.CLOUD) flowOf(emptyList())
      else database.localFileDao().search(cleanQuery)
    val cloudFlow =
      if (scope == SearchScope.LOCAL) flowOf(emptyList())
      else database.cloudIndexDao().searchFiles(cleanQuery)

    return combine(localFlow, cloudFlow, database.favoriteDao().observeFavoriteIds()) {
      localItems,
      cloudItems,
      favIds ->
      val favSet = favIds.toSet()
      val mappedLocal =
        localItems.map { item ->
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
      val mappedCloud =
        cloudItems.map { item ->
          val id = "cloud:${item.id}"
          FileNode(
            id = id,
            name = item.name,
            uriOrPath = "tg://folder/${item.folderId}/${item.id}",
            parentUriOrPath = item.folderId,
            isDirectory = false,
            sizeBytes = item.sizeBytes,
            lastModifiedMillis = item.updatedAtMillis,
            mimeType = item.mimeType,
            extension = FileCategoryClassifier.extensionOf(item.name),
            category = runCatching { FileCategory.valueOf(item.category) }.getOrDefault(FileCategory.OTHER),
            source = FileSource.TELEGRAM_CLOUD,
            isHidden = false,
            isFavorite = id in favSet,
          )
        }
      mappedLocal + mappedCloud
    }
  }

  override suspend fun recordSearchQuery(query: String) {
    val clean = query.trim()
    if (clean.length < 2) return
    database.searchHistoryDao().insertQuery(
      SearchHistoryEntity(query = clean, searchedAtMillis = System.currentTimeMillis()),
    )
  }

  override suspend fun clearSearchHistory() {
    database.searchHistoryDao().clearAll()
  }
}
