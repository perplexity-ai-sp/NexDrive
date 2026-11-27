package com.example.core.common

import android.content.Context
import com.example.core.database.NexDriveDatabase
import com.example.core.security.SecureCredentialStore
import com.example.core.storage.DeviceStorageInspector
import com.example.core.storage.SafStorageScanner
import com.example.data.CloudRepositoryImpl
import com.example.data.PreferencesRepositoryImpl
import com.example.data.SearchRepositoryImpl
import com.example.data.StorageRepositoryImpl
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
  val credentialStore: SecureCredentialStore by lazy { SecureCredentialStore(appContext) }
  val tdLibBoundary: TdLibClientBoundary by lazy { DefaultTdLibClientBoundary() }

  val storageRepository: StorageRepository by lazy {
    StorageRepositoryImpl(
      database = database,
      inspector = storageInspector,
      scanner = safScanner,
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
      logger = diagnosticLogger,
    )
  }

  val searchRepository: SearchRepository by lazy { SearchRepositoryImpl(database) }
}
