package com.example.core.backup

import android.app.job.JobParameters
import android.app.job.JobService
import com.example.NexDriveApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class NexDriveBackupJobService : JobService() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onStartJob(params: JobParameters?): Boolean {
    val configId = params?.extras?.getString(BackupScheduler.EXTRA_CONFIG_ID) ?: return false
    val app = application as? NexDriveApplication ?: return false
    serviceScope.launch {
      try {
        app.container.backupRepository.runBackupNow(configId)
      } finally {
        jobFinished(params, false)
      }
    }
    return true
  }

  override fun onStopJob(params: JobParameters?): Boolean {
    return true
  }

  override fun onDestroy() {
    serviceScope.cancel()
    super.onDestroy()
  }
}
