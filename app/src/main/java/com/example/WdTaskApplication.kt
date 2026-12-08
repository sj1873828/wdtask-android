package com.example

import android.app.Application
import com.example.di.AppContainer
import com.example.di.DefaultAppContainer
import com.example.logging.DiagnosticLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Main Application class initializing the manual dependency container and diagnostic logger.
 */
class WdTaskApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        DiagnosticLogger.init(this)
        container = DefaultAppContainer(this)
        appScope.launch {
            runCatching {
                val persisted = container.settingsRepository.diagnosticLogsEnabledFlow.first()
                DiagnosticLogger.setEnabled(persisted)
            }
        }
    }
}
