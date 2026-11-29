package com.example.core.common

import android.content.Context
import com.example.core.backup.BackupScheduler
import com.example.core.database.NexDriveDatabase
import com.example.core.security.AppSecurityManager
import com.example.core.security.SecureCredentialStore
import com.example.core.storage.ArchiveEngine
import com.example.core.storage.DeviceStorageInspector
import com.example.core.storage.SafStorageScanner
import com.example.core.storage.StorageAnalysisEngine
import com.example.data.BackupRepositoryImpl
import com.example.data.CloudRepositoryImpl
import com.example.data.PreferencesRepositoryImpl
import com.example.data.SearchRepositoryImpl
import com.example.data.StorageRepositoryImpl
import com.example.domain.BackupRepository
import com.example.domain.CloudRepository
import com.example.domain.PreferencesRepository
import com.example.domain.SearchRepository
import com.example.domain.StorageRepository
import com.nexdrive.telegram.tdlib.DefaultTdLibClientBoundary
import com.nexdrive.telegram.tdlib.TdLibClientBoundary

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  val diagnosticLogger = DiagnosticLogger()
  val database: NexDriveDatabase by lazy { NexDriveDatabase.getInstance(appContext) }
  val preferencesRepository: PreferencesRepository by lazy { PreferencesRepositoryImpl(appContext) }
  val storageInspector: DeviceStorageInspector by lazy { DeviceStorageInspector(appContext) }
  val safScanner: SafStorageScanner by lazy { SafStorageScanner(appContext, storageInspector) }
  val archiveEngine: ArchiveEngine by lazy { ArchiveEngine(appContext, storageInspector.workspaceRootDir) }
  val analysisEngine: StorageAnalysisEngine by lazy { StorageAnalysisEngine(appContext, safScanner) }
  val credentialStore: SecureCredentialStore by lazy { SecureCredentialStore(appContext) }
  val appSecurityManager: AppSecurityManager by lazy { AppSecurityManager(appContext) }
  val backupScheduler: BackupScheduler by lazy { BackupScheduler(appContext) }
  val tdLibBoundary: TdLibClientBoundary by lazy { DefaultTdLibClientBoundary() }

  val storageRepository: StorageRepository by lazy {
    StorageRepositoryImpl(
      database = database,
      inspector = storageInspector,
      scanner = safScanner,
      archiveEngine = archiveEngine,
      analysisEngine = analysisEngine,
      preferencesRepository = preferencesRepository,
      logger = diagnosticLogger,
    )
  }

  val cloudRepository: CloudRepository by lazy {
    CloudRepositoryImpl(
      context = appContext,
      database = database,
      credentialStore = credentialStore,
      tdLibBoundary = tdLibBoundary,
      preferencesRepository = preferencesRepository,
      logger = diagnosticLogger,
    )
  }

  val backupRepository: BackupRepository by lazy {
    BackupRepositoryImpl(
      database = database,
      storageRepository = storageRepository,
      cloudRepository = cloudRepository,
      scheduler = backupScheduler,
      logger = diagnosticLogger,
    )
  }

  val searchRepository: SearchRepository by lazy { SearchRepositoryImpl(database) }
}
