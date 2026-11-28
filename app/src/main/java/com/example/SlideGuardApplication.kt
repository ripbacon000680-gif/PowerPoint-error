package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.monitor.SystemHealthMonitor

class SlideGuardApplication : Application(), ComponentCallbacks2 {

  lateinit var systemHealthMonitor: SystemHealthMonitor
    private set

  override fun onCreate() {
    super.onCreate()
    systemHealthMonitor = SystemHealthMonitor.getInstance(this)
    systemHealthMonitor.start()
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (::systemHealthMonitor.isInitialized) {
      systemHealthMonitor.onTrimMemoryLevel(level)
    }
  }
}
