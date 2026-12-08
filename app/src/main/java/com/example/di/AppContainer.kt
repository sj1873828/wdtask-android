package com.example.di

import android.content.Context
import com.example.data.local.PreferencesDataStore
import com.example.data.local.WdTaskDatabase
import com.example.data.remote.LinkMetadataExtractor
import com.example.data.remote.WebDavClient
import com.example.data.repository.SettingsRepository
import com.example.data.repository.SettingsRepositoryImpl
import com.example.data.repository.TaskRepository
import com.example.data.repository.TaskRepositoryImpl
import com.example.stt.SttModelManager
import com.example.stt.TranscriptionEngine

/**
 * Dependency Injection container for the wdtask application.
 * Provides singleton instances without the overhead of heavy reflection or code generation.
 */
interface AppContainer {
    val context: Context
    val taskRepository: TaskRepository
    val settingsRepository: SettingsRepository
    val preferencesDataStore: PreferencesDataStore
    val linkMetadataExtractor: LinkMetadataExtractor
    val sttModelManager: SttModelManager
    val transcriptionEngine: TranscriptionEngine
}

class DefaultAppContainer(private val appContext: Context) : AppContainer {

    override val context: Context = appContext.applicationContext

    private val database: WdTaskDatabase by lazy {
        WdTaskDatabase.getInstance(appContext)
    }

    override val preferencesDataStore: PreferencesDataStore by lazy {
        PreferencesDataStore(appContext)
    }

    private val webDavClient: WebDavClient by lazy {
        WebDavClient()
    }

    override val linkMetadataExtractor: LinkMetadataExtractor by lazy {
        LinkMetadataExtractor()
    }

    override val sttModelManager: SttModelManager by lazy {
        SttModelManager(
            context = context,
            webDavClient = webDavClient
        )
    }

    override val transcriptionEngine: TranscriptionEngine by lazy {
        TranscriptionEngine(
            context = context,
            modelManager = sttModelManager,
            webDavClient = webDavClient
        )
    }

    override val taskRepository: TaskRepository by lazy {
        TaskRepositoryImpl(
            context = context,
            taskDao = database.taskDao(),
            webDavClient = webDavClient,
            preferencesDataStore = preferencesDataStore
        )
    }

    override val settingsRepository: SettingsRepository by lazy {
        SettingsRepositoryImpl(
            preferencesDataStore = preferencesDataStore
        )
    }
}
