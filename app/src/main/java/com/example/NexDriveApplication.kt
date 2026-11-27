package com.example

import android.app.Application
import com.example.core.common.AppContainer

class NexDriveApplication : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }
}
