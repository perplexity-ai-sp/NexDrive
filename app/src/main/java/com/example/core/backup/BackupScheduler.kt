package com.example.core.backup

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import com.example.domain.BackupConfiguration
import com.example.domain.BackupFrequency

/**
 * Schedules OS-managed periodic backup jobs via Android JobScheduler honoring Wi-Fi and charging constraints.
 */
class BackupScheduler(private val context: Context) {

  fun syncSchedule(config: BackupConfiguration) {
    val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
    val jobId = jobIdFor(config.id)

    if (!config.enabled || config.frequency == BackupFrequency.MANUAL) {
      scheduler.cancel(jobId)
      return
    }

    val intervalMillis =
      when (config.frequency) {
        BackupFrequency.DAILY -> 24L * 60L * 60L * 1000L
        BackupFrequency.WEEKLY -> 7L * 24L * 60L * 60L * 1000L
        BackupFrequency.MANUAL -> return
      }

    val extras = PersistableBundle().apply { putString(EXTRA_CONFIG_ID, config.id) }
    val networkType =
      if (config.wifiOnly) JobInfo.NETWORK_TYPE_UNMETERED
      else JobInfo.NETWORK_TYPE_ANY

    val jobInfo =
      JobInfo.Builder(jobId, ComponentName(context, NexDriveBackupJobService::class.java))
        .setRequiredNetworkType(networkType)
        .setRequiresCharging(config.chargingOnly)
        .setPeriodic(intervalMillis)
        .setPersisted(true)
        .setExtras(extras)
        .build()

    scheduler.schedule(jobInfo)
  }

  fun cancelSchedule(configId: String) {
    context.getSystemService(JobScheduler::class.java)?.cancel(jobIdFor(configId))
  }

  private fun jobIdFor(configId: String): Int = 41_000 + (configId.hashCode() and 0x0FFF)

  companion object {
    const val EXTRA_CONFIG_ID = "backup_config_id"
  }
}
