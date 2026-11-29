package com.example

import android.app.Application
import com.example.core.common.AppContainer
import com.example.core.common.DiagnosticLevel
import com.example.core.common.DiagnosticLogger
import java.io.File

class NexDriveApplication : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)

    val crashFile = File(filesDir, "last_crash.log")
    if (crashFile.exists()) {
      runCatching {
        val summary = crashFile.readText(Charsets.UTF_8).take(1200)
        if (summary.isNotBlank()) {
          container.diagnosticLogger.log("CrashRecovery", summary, DiagnosticLevel.ERROR)
        }
        crashFile.delete()
      }
    }

    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      runCatching {
        val trace = throwable.stackTraceToString().take(1500)
        val redacted = DiagnosticLogger.redactSensitive("Thread=${thread.name}: $trace")
        crashFile.writeText(redacted, Charsets.UTF_8)
      }
      previousHandler?.uncaughtException(thread, throwable)
    }
  }
}
