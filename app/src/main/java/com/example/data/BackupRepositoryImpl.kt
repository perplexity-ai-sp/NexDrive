package com.example.data

import com.example.core.backup.BackupScheduler
import com.example.core.common.DiagnosticLevel
import com.example.core.common.DiagnosticLogger
import com.example.core.database.BackupConfigurationEntity
import com.example.core.database.BackupHistoryEntity
import com.example.core.database.NexDriveDatabase
import com.example.domain.BackupConfiguration
import com.example.domain.BackupFrequency
import com.example.domain.BackupHistoryItem
import com.example.domain.BackupRepository
import com.example.domain.CloudRepository
import com.example.domain.StorageRepository
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import com.nexdrive.telegram.tdlib.TdOperationResult
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

object BackupExclusionMatcher {
  fun parseExcludedExtensions(csv: String): Set<String> =
    csv
      .split(',')
      .map { it.trim().lowercase().removePrefix(".") }
      .filter { it.isNotEmpty() }
      .toSet()

  fun isExcluded(fileName: String, excludedExtensions: Set<String>): Boolean {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return ext.isNotEmpty() && ext in excludedExtensions
  }
}

class BackupRepositoryImpl(
  private val database: NexDriveDatabase,
  private val storageRepository: StorageRepository,
  private val cloudRepository: CloudRepository,
  private val scheduler: BackupScheduler,
  private val logger: DiagnosticLogger,
) : BackupRepository {

  override fun observeConfigurations(): Flow<List<BackupConfiguration>> =
    database.backupDao().observeConfigurations().map { list -> list.map { it.toDomain() } }

  override fun observeHistory(): Flow<List<BackupHistoryItem>> =
    database.backupDao().observeHistory(30).map { list ->
      list.map {
        BackupHistoryItem(
          id = it.id,
          configurationId = it.configurationId,
          startedAtMillis = it.startedAtMillis,
          finishedAtMillis = it.finishedAtMillis,
          uploadedCount = it.uploadedCount,
          failedCount = it.failedCount,
          status = it.status,
          summary = it.summary,
        )
      }
    }

  override suspend fun saveConfiguration(
    folderUri: String,
    folderDisplayName: String,
    wifiOnly: Boolean,
    chargingOnly: Boolean,
    frequency: BackupFrequency,
    excludedExtensionsCsv: String,
    maxConcurrentTransfers: Int,
  ): Result<BackupConfiguration> = runCatching {
    val cleanName = folderDisplayName.trim().ifBlank { "Workspace" }
    val entity =
      BackupConfigurationEntity(
        id = "bkcfg_${UUID.randomUUID()}",
        folderUri = folderUri,
        folderDisplayName = cleanName,
        enabled = true,
        wifiOnly = wifiOnly,
        chargingOnly = chargingOnly,
        frequency = frequency.name,
        excludedExtensionsCsv = excludedExtensionsCsv.trim(),
        maxConcurrentTransfers = maxConcurrentTransfers.coerceIn(1, 4),
        updatedAtMillis = System.currentTimeMillis(),
      )
    database.backupDao().upsertConfiguration(entity)
    val domain = entity.toDomain()
    scheduler.syncSchedule(domain)
    logger.log("Backup", "Saved backup rule for $cleanName (${frequency.name}, wifi=$wifiOnly)")
    domain
  }

  override suspend fun setConfigurationEnabled(configId: String, enabled: Boolean) {
    val existing = database.backupDao().getConfigurationById(configId) ?: return
    val updated = existing.copy(enabled = enabled, updatedAtMillis = System.currentTimeMillis())
    database.backupDao().upsertConfiguration(updated)
    scheduler.syncSchedule(updated.toDomain())
  }

  override suspend fun deleteConfiguration(configId: String) {
    scheduler.cancelSchedule(configId)
    database.backupDao().deleteConfiguration(configId)
    logger.log("Backup", "Deleted backup rule $configId")
  }

  override suspend fun runBackupNow(configId: String): Result<BackupHistoryItem> = runCatching {
    val config =
      database.backupDao().getConfigurationById(configId)
        ?: error("Backup configuration not found")

    val startedAt = System.currentTimeMillis()
    val excluded = BackupExclusionMatcher.parseExcludedExtensions(config.excludedExtensionsCsv)
    val targetPath = config.folderUri.ifBlank { null }
    val entries = storageRepository.listDirectory(targetPath, showHidden = false).getOrThrow()
    val candidates =
      entries.filter { !it.isDirectory && !BackupExclusionMatcher.isExcluded(it.name, excluded) }

    var uploadedCount = 0
    var failedCount = 0
    var lastFailure: String? = null

    for (file in candidates) {
      val res =
        cloudRepository.queueUploadToCloud(
          localFile = file,
          folderId = "backup_${config.id}",
          driveType = TdLogicalDriveType.SAVED_MESSAGES,
        )
      when (res) {
        is TdOperationResult.Success -> uploadedCount++
        is TdOperationResult.Failure -> {
          failedCount++
          lastFailure = res.message
        }
      }
    }

    val status =
      when {
        candidates.isEmpty() -> "NO_FILES"
        failedCount == 0 -> "QUEUED"
        uploadedCount == 0 -> "AWAITING_TDLIB"
        else -> "PARTIAL"
      }
    val summary =
      when {
        candidates.isEmpty() -> "No eligible files found in ${config.folderDisplayName}"
        failedCount > 0 ->
          "${config.folderDisplayName}: $uploadedCount queued, $failedCount failed (${lastFailure ?: "TDLib required"})"
        else -> "${config.folderDisplayName}: queued $uploadedCount file(s) for upload"
      }

    val entry =
      BackupHistoryEntity(
        id = "bkhist_${UUID.randomUUID()}",
        configurationId = config.id,
        startedAtMillis = startedAt,
        finishedAtMillis = System.currentTimeMillis(),
        uploadedCount = uploadedCount,
        failedCount = failedCount,
        status = status,
        summary = summary,
      )
    database.backupDao().upsertHistory(entry)
    logger.log(
      "Backup",
      summary,
      if (failedCount > 0) DiagnosticLevel.WARN else DiagnosticLevel.INFO,
    )
    BackupHistoryItem(
      id = entry.id,
      configurationId = entry.configurationId,
      startedAtMillis = entry.startedAtMillis,
      finishedAtMillis = entry.finishedAtMillis,
      uploadedCount = entry.uploadedCount,
      failedCount = entry.failedCount,
      status = entry.status,
      summary = entry.summary,
    )
  }

  private fun BackupConfigurationEntity.toDomain(): BackupConfiguration =
    BackupConfiguration(
      id = id,
      folderUri = folderUri,
      folderDisplayName = folderDisplayName,
      enabled = enabled,
      wifiOnly = wifiOnly,
      chargingOnly = chargingOnly,
      frequency = runCatching { BackupFrequency.valueOf(frequency) }.getOrDefault(BackupFrequency.MANUAL),
      excludedExtensionsCsv = excludedExtensionsCsv,
      maxConcurrentTransfers = maxConcurrentTransfers,
      updatedAtMillis = updatedAtMillis,
    )
}
