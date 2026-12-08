package com.example.data.repository

import com.example.data.model.NotificationSettings
import com.example.data.model.TaskListProfile
import com.example.data.model.WebDavConfig
import com.example.stt.TranscriptionPreferences
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val configFlow: Flow<WebDavConfig>
    val mainConfigFlow: Flow<WebDavConfig>
    val themeFlow: Flow<String>
    val lastSyncFlow: Flow<Long>
    val notificationSettingsFlow: Flow<NotificationSettings>
    val pinnedTagsFlow: Flow<List<String>>
    val showPinActionsFlow: Flow<Boolean>
    val fontScaleFlow: Flow<Float>
    val extraListsFlow: Flow<List<TaskListProfile>>
    val activeListIdFlow: Flow<String>
    val mainListNameFlow: Flow<String>
    val openOnDashboardFlow: Flow<Boolean>
    val diagnosticLogsEnabledFlow: Flow<Boolean>
    val transcriptionPreferencesFlow: Flow<TranscriptionPreferences>
    suspend fun updateConfig(config: WebDavConfig)
    suspend fun updateDisplayOptions(showImages: Boolean, showFavicons: Boolean)
    suspend fun setTheme(theme: String)
    suspend fun updateLastSync(timestamp: Long = System.currentTimeMillis())
    suspend fun updateNotificationSettings(settings: NotificationSettings)
    suspend fun togglePinnedTag(tag: String)
    suspend fun setShowPinActions(enabled: Boolean)
    suspend fun setFontScale(scale: Float)
    suspend fun saveExtraLists(lists: List<TaskListProfile>)
    suspend fun setActiveListId(listId: String)
    suspend fun setMainListName(name: String)
    suspend fun setOpenOnDashboard(enabled: Boolean)
    suspend fun setDiagnosticLogsEnabled(enabled: Boolean)
    suspend fun updateTranscriptionPreferences(updated: TranscriptionPreferences)
    suspend fun exportParametersJson(): String
    suspend fun importParametersJson(rawJson: String): Result<Unit>
}
