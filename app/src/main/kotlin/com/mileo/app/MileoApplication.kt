package com.mileo.app

import android.app.Application
import android.content.Context
import com.mileo.app.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Application entry point initializing [AppContainer] and seeding first-launch demo data. */
class MileoApplication : Application() {

  lateinit var container: AppContainer
    private set

  private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    applicationScope.launch {
      container.repository.ensureDemoDataSeeded()
    }
  }

  companion object {
    fun container(context: Context): AppContainer =
      (context.applicationContext as MileoApplication).container
  }
}
