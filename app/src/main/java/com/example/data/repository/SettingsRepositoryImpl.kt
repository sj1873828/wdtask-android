package com.example.data.repository

import com.example.data.local.PreferencesDataStore
import com.example.data.model.NotificationSettings
import com.example.data.model.TaskListProfile
import com.example.data.model.WebDavConfig
import com.example.stt.TranscriptionPreferences
import kotlinx.coroutines.flow.Flow

class SettingsRepositoryImpl(
    private val preferencesDataStore: PreferencesDataStore
) : SettingsRepository {

    override val configFlow: Flow<WebDavConfig> = preferencesDataStore.configFlow
    override val mainConfigFlow: Flow<WebDavConfig> = preferencesDataStore.mainConfigFlow
    override val themeFlow: Flow<String> = preferencesDataStore.themeFlow
    override val lastSyncFlow: Flow<Long> = preferencesDataStore.lastSyncFlow
    override val notificationSettingsFlow: Flow<NotificationSettings> = preferencesDataStore.notificationSettingsFlow
    override val pinnedTagsFlow: Flow<List<String>> = preferencesDataStore.pinnedTagsFlow
    override val showPinActionsFlow: Flow<Boolean> = preferencesDataStore.showPinActionsFlow
    override val fontScaleFlow: Flow<Float> = preferencesDataStore.fontScaleFlow
    override val extraListsFlow: Flow<List<TaskListProfile>> = preferencesDataStore.extraListsFlow
    override val activeListIdFlow: Flow<String> = preferencesDataStore.activeListIdFlow
    override val mainListNameFlow: Flow<String> = preferencesDataStore.mainListNameFlow
    override val openOnDashboardFlow: Flow<Boolean> = preferencesDataStore.openOnDashboardFlow
    override val diagnosticLogsEnabledFlow: Flow<Boolean> = preferencesDataStore.diagnosticLogsEnabledFlow
    override val transcriptionPreferencesFlow: Flow<TranscriptionPreferences> =
        preferencesDataStore.transcriptionPreferencesFlow

    override suspend fun updateConfig(config: WebDavConfig) {
        preferencesDataStore.updateConfig(config)
    }

    override suspend fun updateDisplayOptions(showImages: Boolean, showFavicons: Boolean) {
        preferencesDataStore.updateDisplayOptions(showImages, showFavicons)
    }

    override suspend fun setTheme(theme: String) {
        preferencesDataStore.setTheme(theme)
    }

    override suspend fun updateLastSync(timestamp: Long) {
        preferencesDataStore.updateLastSync(timestamp)
    }

    override suspend fun updateNotificationSettings(settings: NotificationSettings) {
        preferencesDataStore.updateNotificationSettings(settings)
    }

    override suspend fun togglePinnedTag(tag: String) {
        preferencesDataStore.togglePinnedTag(tag)
    }

    override suspend fun setShowPinActions(enabled: Boolean) {
        preferencesDataStore.setShowPinActions(enabled)
    }

    override suspend fun setFontScale(scale: Float) {
        preferencesDataStore.setFontScale(scale)
    }

    override suspend fun saveExtraLists(lists: List<TaskListProfile>) {
        preferencesDataStore.saveExtraLists(lists)
    }

    override suspend fun setActiveListId(listId: String) {
        preferencesDataStore.setActiveListId(listId)
    }

    override suspend fun setMainListName(name: String) {
        preferencesDataStore.setMainListName(name)
    }

    override suspend fun setOpenOnDashboard(enabled: Boolean) {
        preferencesDataStore.setOpenOnDashboard(enabled)
    }

    override suspend fun setDiagnosticLogsEnabled(enabled: Boolean) {
        preferencesDataStore.setDiagnosticLogsEnabled(enabled)
    }

    override suspend fun updateTranscriptionPreferences(updated: TranscriptionPreferences) {
        preferencesDataStore.updateTranscriptionPreferences(updated)
    }

    override suspend fun exportParametersJson(): String {
        return preferencesDataStore.exportParametersJson()
    }

    override suspend fun importParametersJson(rawJson: String): Result<Unit> {
        return preferencesDataStore.importParametersJson(rawJson)
    }
}
