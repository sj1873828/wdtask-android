package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.NotificationSettings
import com.example.data.model.TaskListProfile
import com.example.data.model.WebDavConfig
import com.example.logging.DiagnosticLogger
import com.example.stt.TranscriptionPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "wdtask_preferences")

class PreferencesDataStore(private val context: Context) {

    companion object {
        val KEY_SERVER_URL = stringPreferencesKey("server_url")
        val KEY_DONE_URL = stringPreferencesKey("done_url")
        val KEY_PROXY_URL = stringPreferencesKey("proxy_url")
        val KEY_USE_PROXY = booleanPreferencesKey("use_proxy")
        val KEY_DAV_USER = stringPreferencesKey("dav_user")
        val KEY_DAV_PASS = stringPreferencesKey("dav_pass")
        val KEY_THEME = stringPreferencesKey("theme")
        val KEY_SHOW_IMAGES = booleanPreferencesKey("show_images")
        val KEY_SHOW_FAVICONS = booleanPreferencesKey("show_favicons")
        val KEY_LAST_SYNC = longPreferencesKey("last_sync_timestamp")

        val KEY_NOTIF_ENABLED = booleanPreferencesKey("notif_enabled")
        val KEY_NOTIF_ON_START = booleanPreferencesKey("notif_on_start")
        val KEY_NOTIF_ON_DUE = booleanPreferencesKey("notif_on_due")
        val KEY_NOTIF_DAYS_BEFORE = intPreferencesKey("notif_days_before")
        val KEY_NOTIF_DEFAULT_TIME = stringPreferencesKey("notif_default_time")

        val KEY_PINNED_TAGS = stringPreferencesKey("pinned_tags_json")
        val KEY_SHOW_PIN_ACTIONS = booleanPreferencesKey("show_pin_actions")
        val KEY_FONT_SCALE = floatPreferencesKey("app_font_scale")
        val KEY_EXTRA_LISTS = stringPreferencesKey("extra_lists_json")
        val KEY_ACTIVE_LIST_ID = stringPreferencesKey("active_list_id")
        val KEY_MAIN_LIST_NAME = stringPreferencesKey("main_list_name")
        val KEY_OPEN_ON_DASHBOARD = booleanPreferencesKey("open_on_dashboard")
        val KEY_AUDIO_TRANSCRIPTION_URL = stringPreferencesKey("audio_transcription_url")
        val KEY_PENDING_AUDIO_UPLOADS = stringPreferencesKey("pending_audio_uploads_json")
        val KEY_PENDING_IMAGE_UPLOADS = stringPreferencesKey("pending_image_uploads_json")

        val KEY_STT_WHISPER_WEBDAV_URL = stringPreferencesKey("stt_whisper_webdav_url")
        val KEY_STT_ONNX_WEBDAV_URL = stringPreferencesKey("stt_onnx_webdav_url")
        val KEY_STT_SELECTED_MODEL_ID = stringPreferencesKey("stt_selected_model_id")
        val KEY_STT_LANGUAGE = stringPreferencesKey("stt_language")
        val KEY_STT_TRIM_SILENCES = booleanPreferencesKey("stt_trim_silences")
        val KEY_STT_FAST_MODE = booleanPreferencesKey("stt_fast_mode")
        val KEY_STT_SEGMENT_MINUTES = intPreferencesKey("stt_segment_minutes")
        val KEY_DIAGNOSTIC_LOGS_ENABLED = booleanPreferencesKey("diagnostic_logs_enabled")
    }

    data class PendingAudioUpload(
        val listId: String,
        val audioRef: String
    )

    data class PendingImageUpload(
        val listId: String,
        val imageRef: String
    )

    private fun listCacheKey(listId: String) = stringPreferencesKey("list_cache_$listId")

    val mainConfigFlow: Flow<WebDavConfig> = context.dataStore.data.map { prefs ->
        WebDavConfig(
            serverUrl = prefs[KEY_SERVER_URL] ?: "http://192.168.1.116/dav/todo/todo.txt",
            doneUrl = prefs[KEY_DONE_URL] ?: "http://192.168.1.116/dav/todo/done.txt",
            proxyUrl = prefs[KEY_PROXY_URL] ?: "http://192.168.1.116:94",
            useProxy = prefs[KEY_USE_PROXY] ?: false,
            username = prefs[KEY_DAV_USER] ?: "",
            password = prefs[KEY_DAV_PASS] ?: "",
            showImages = prefs[KEY_SHOW_IMAGES] ?: true,
            showFavicons = prefs[KEY_SHOW_FAVICONS] ?: true,
            audioTranscriptionUrl = prefs[KEY_AUDIO_TRANSCRIPTION_URL]?.takeIf { it.isNotBlank() }
                ?: "http://192.168.1.116:8439/",
            sttWhisperWebDavUrl = prefs[KEY_STT_WHISPER_WEBDAV_URL]?.takeIf { it.isNotBlank() }
                ?: WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL,
            sttOnnxWebDavUrl = prefs[KEY_STT_ONNX_WEBDAV_URL] ?: ""
        )
    }

    val extraListsFlow: Flow<List<TaskListProfile>> = context.dataStore.data.map { prefs ->
        parseListsJson(prefs[KEY_EXTRA_LISTS])
    }

    val activeListIdFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_LIST_ID] ?: TaskListProfile.DEFAULT_LIST_ID
    }

    val mainListNameFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_MAIN_LIST_NAME]?.takeIf { it.isNotBlank() } ?: "Principal"
    }

    val pinnedTagsFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        parsePinnedTagsJson(prefs[KEY_PINNED_TAGS])
    }

    val showPinActionsFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_SHOW_PIN_ACTIONS] ?: false
    }

    val fontScaleFlow: Flow<Float> = context.dataStore.data.map { prefs ->
        (prefs[KEY_FONT_SCALE] ?: 1.0f).coerceIn(0.75f, 1.55f)
    }

    val openOnDashboardFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_OPEN_ON_DASHBOARD] ?: false
    }

    val diagnosticLogsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DIAGNOSTIC_LOGS_ENABLED] ?: false
    }

    /**
     * Emits the effective WebDavConfig for the currently active list.
     */
    val configFlow: Flow<WebDavConfig> = context.dataStore.data.map { prefs ->
        val base = WebDavConfig(
            serverUrl = prefs[KEY_SERVER_URL] ?: "http://192.168.1.116/dav/todo/todo.txt",
            doneUrl = prefs[KEY_DONE_URL] ?: "http://192.168.1.116/dav/todo/done.txt",
            proxyUrl = prefs[KEY_PROXY_URL] ?: "http://192.168.1.116:94",
            useProxy = prefs[KEY_USE_PROXY] ?: false,
            username = prefs[KEY_DAV_USER] ?: "",
            password = prefs[KEY_DAV_PASS] ?: "",
            showImages = prefs[KEY_SHOW_IMAGES] ?: true,
            showFavicons = prefs[KEY_SHOW_FAVICONS] ?: true,
            audioTranscriptionUrl = prefs[KEY_AUDIO_TRANSCRIPTION_URL]?.takeIf { it.isNotBlank() }
                ?: "http://192.168.1.116:8439/",
            sttWhisperWebDavUrl = prefs[KEY_STT_WHISPER_WEBDAV_URL]?.takeIf { it.isNotBlank() }
                ?: WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL,
            sttOnnxWebDavUrl = prefs[KEY_STT_ONNX_WEBDAV_URL] ?: ""
        )
        val activeId = prefs[KEY_ACTIVE_LIST_ID] ?: TaskListProfile.DEFAULT_LIST_ID
        val extraLists = parseListsJson(prefs[KEY_EXTRA_LISTS])
        val activeProfile = extraLists.find { it.id == activeId }
        if (activeProfile != null) {
            base.copy(
                serverUrl = activeProfile.serverUrl,
                doneUrl = activeProfile.doneUrl,
                username = if (activeProfile.useSameServerAuth) base.username else activeProfile.username,
                password = if (activeProfile.useSameServerAuth) base.password else activeProfile.password,
                useProxy = if (activeProfile.useSameServerAuth) base.useProxy else activeProfile.useProxy,
                proxyUrl = if (activeProfile.useSameServerAuth) base.proxyUrl else activeProfile.proxyUrl
            )
        } else {
            base
        }
    }

    val themeFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_THEME] ?: "light"
    }

    val lastSyncFlow: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_SYNC] ?: 0L
    }

    val notificationSettingsFlow: Flow<NotificationSettings> = context.dataStore.data.map { prefs ->
        NotificationSettings(
            enabled = prefs[KEY_NOTIF_ENABLED] ?: true,
            notifyOnStart = prefs[KEY_NOTIF_ON_START] ?: true,
            notifyOnDue = prefs[KEY_NOTIF_ON_DUE] ?: true,
            reminderDaysBefore = prefs[KEY_NOTIF_DAYS_BEFORE] ?: 1,
            defaultReminderTime = prefs[KEY_NOTIF_DEFAULT_TIME] ?: "09:00"
        )
    }

    suspend fun updateNotificationSettings(settings: NotificationSettings) {
        context.dataStore.edit { prefs ->
            prefs[KEY_NOTIF_ENABLED] = settings.enabled
            prefs[KEY_NOTIF_ON_START] = settings.notifyOnStart
            prefs[KEY_NOTIF_ON_DUE] = settings.notifyOnDue
            prefs[KEY_NOTIF_DAYS_BEFORE] = settings.reminderDaysBefore
            prefs[KEY_NOTIF_DEFAULT_TIME] = settings.defaultReminderTime
        }
    }

    val transcriptionPreferencesFlow: Flow<TranscriptionPreferences> = context.dataStore.data.map { prefs ->
        TranscriptionPreferences(
            selectedModelId = prefs[KEY_STT_SELECTED_MODEL_ID] ?: "",
            languageCode = prefs[KEY_STT_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "es",
            trimSilences = prefs[KEY_STT_TRIM_SILENCES] ?: true,
            fastMode = prefs[KEY_STT_FAST_MODE] ?: false,
            segmentMinutes = prefs[KEY_STT_SEGMENT_MINUTES] ?: 0
        )
    }

    suspend fun updateTranscriptionPreferences(updated: TranscriptionPreferences) {
        context.dataStore.edit { prefs ->
            prefs[KEY_STT_SELECTED_MODEL_ID] = updated.selectedModelId
            prefs[KEY_STT_LANGUAGE] = updated.languageCode.trim().ifBlank { "es" }
            prefs[KEY_STT_TRIM_SILENCES] = updated.trimSilences
            prefs[KEY_STT_FAST_MODE] = updated.fastMode
            prefs[KEY_STT_SEGMENT_MINUTES] = updated.segmentMinutes.coerceAtLeast(0)
        }
    }

    suspend fun updateConfig(config: WebDavConfig) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SERVER_URL] = config.serverUrl
            prefs[KEY_DONE_URL] = config.doneUrl
            prefs[KEY_PROXY_URL] = config.proxyUrl
            prefs[KEY_USE_PROXY] = config.useProxy
            prefs[KEY_DAV_USER] = config.username
            prefs[KEY_DAV_PASS] = config.password
            prefs[KEY_SHOW_IMAGES] = config.showImages
            prefs[KEY_SHOW_FAVICONS] = config.showFavicons
            prefs[KEY_AUDIO_TRANSCRIPTION_URL] = config.audioTranscriptionUrl.trim()
                .ifBlank { "http://192.168.1.116:8439/" }
            prefs[KEY_STT_WHISPER_WEBDAV_URL] = config.sttWhisperWebDavUrl.trim()
                .ifBlank { WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL }
            prefs[KEY_STT_ONNX_WEBDAV_URL] = config.sttOnnxWebDavUrl.trim()
        }
    }

    suspend fun exportParametersJson(): String {
        val prefs = context.dataStore.data.first()
        val snapshot = ExportableSettingsSnapshot(
            serverUrl = prefs[KEY_SERVER_URL] ?: "http://192.168.1.116/dav/todo/todo.txt",
            doneUrl = prefs[KEY_DONE_URL] ?: "http://192.168.1.116/dav/todo/done.txt",
            proxyUrl = prefs[KEY_PROXY_URL] ?: "http://192.168.1.116:94",
            useProxy = prefs[KEY_USE_PROXY] ?: false,
            davUser = prefs[KEY_DAV_USER] ?: "",
            davPass = prefs[KEY_DAV_PASS] ?: "",
            theme = prefs[KEY_THEME] ?: "light",
            showImages = prefs[KEY_SHOW_IMAGES] ?: true,
            showFavicons = prefs[KEY_SHOW_FAVICONS] ?: true,
            notifEnabled = prefs[KEY_NOTIF_ENABLED] ?: true,
            notifOnStart = prefs[KEY_NOTIF_ON_START] ?: true,
            notifOnDue = prefs[KEY_NOTIF_ON_DUE] ?: true,
            notifDaysBefore = prefs[KEY_NOTIF_DAYS_BEFORE] ?: 1,
            notifDefaultTime = prefs[KEY_NOTIF_DEFAULT_TIME] ?: "09:00",
            pinnedTags = parsePinnedTagsJson(prefs[KEY_PINNED_TAGS]),
            showPinActions = prefs[KEY_SHOW_PIN_ACTIONS] ?: false,
            appFontScale = (prefs[KEY_FONT_SCALE] ?: 1.0f).coerceIn(0.75f, 1.55f),
            extraLists = parseListsJson(prefs[KEY_EXTRA_LISTS]),
            activeListId = prefs[KEY_ACTIVE_LIST_ID] ?: TaskListProfile.DEFAULT_LIST_ID,
            mainListName = prefs[KEY_MAIN_LIST_NAME]?.takeIf { it.isNotBlank() } ?: "Principal",
            openOnDashboard = prefs[KEY_OPEN_ON_DASHBOARD] ?: false,
            audioTranscriptionUrl = prefs[KEY_AUDIO_TRANSCRIPTION_URL]?.takeIf { it.isNotBlank() }
                ?: "http://192.168.1.116:8439/",
            sttWhisperWebDavUrl = prefs[KEY_STT_WHISPER_WEBDAV_URL]?.takeIf { it.isNotBlank() }
                ?: WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL,
            sttOnnxWebDavUrl = prefs[KEY_STT_ONNX_WEBDAV_URL] ?: "",
            sttSelectedModelId = prefs[KEY_STT_SELECTED_MODEL_ID] ?: "",
            sttLanguage = prefs[KEY_STT_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "es",
            sttTrimSilences = prefs[KEY_STT_TRIM_SILENCES] ?: true,
            sttFastMode = prefs[KEY_STT_FAST_MODE] ?: false,
            sttSegmentMinutes = prefs[KEY_STT_SEGMENT_MINUTES] ?: 0,
            diagnosticLogsEnabled = prefs[KEY_DIAGNOSTIC_LOGS_ENABLED] ?: false
        )
        return SettingsJsonCodec.encode(snapshot)
    }

    suspend fun importParametersJson(rawJson: String): Result<Unit> {
        val prefs = context.dataStore.data.first()
        val currentSnapshot = ExportableSettingsSnapshot(
            serverUrl = prefs[KEY_SERVER_URL] ?: "http://192.168.1.116/dav/todo/todo.txt",
            doneUrl = prefs[KEY_DONE_URL] ?: "http://192.168.1.116/dav/todo/done.txt",
            proxyUrl = prefs[KEY_PROXY_URL] ?: "http://192.168.1.116:94",
            useProxy = prefs[KEY_USE_PROXY] ?: false,
            davUser = prefs[KEY_DAV_USER] ?: "",
            davPass = prefs[KEY_DAV_PASS] ?: "",
            theme = prefs[KEY_THEME] ?: "light",
            showImages = prefs[KEY_SHOW_IMAGES] ?: true,
            showFavicons = prefs[KEY_SHOW_FAVICONS] ?: true,
            notifEnabled = prefs[KEY_NOTIF_ENABLED] ?: true,
            notifOnStart = prefs[KEY_NOTIF_ON_START] ?: true,
            notifOnDue = prefs[KEY_NOTIF_ON_DUE] ?: true,
            notifDaysBefore = prefs[KEY_NOTIF_DAYS_BEFORE] ?: 1,
            notifDefaultTime = prefs[KEY_NOTIF_DEFAULT_TIME] ?: "09:00",
            pinnedTags = parsePinnedTagsJson(prefs[KEY_PINNED_TAGS]),
            showPinActions = prefs[KEY_SHOW_PIN_ACTIONS] ?: false,
            appFontScale = (prefs[KEY_FONT_SCALE] ?: 1.0f).coerceIn(0.75f, 1.55f),
            extraLists = parseListsJson(prefs[KEY_EXTRA_LISTS]),
            activeListId = prefs[KEY_ACTIVE_LIST_ID] ?: TaskListProfile.DEFAULT_LIST_ID,
            mainListName = prefs[KEY_MAIN_LIST_NAME]?.takeIf { it.isNotBlank() } ?: "Principal",
            openOnDashboard = prefs[KEY_OPEN_ON_DASHBOARD] ?: false,
            audioTranscriptionUrl = prefs[KEY_AUDIO_TRANSCRIPTION_URL]?.takeIf { it.isNotBlank() }
                ?: "http://192.168.1.116:8439/",
            sttWhisperWebDavUrl = prefs[KEY_STT_WHISPER_WEBDAV_URL]?.takeIf { it.isNotBlank() }
                ?: WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL,
            sttOnnxWebDavUrl = prefs[KEY_STT_ONNX_WEBDAV_URL] ?: "",
            sttSelectedModelId = prefs[KEY_STT_SELECTED_MODEL_ID] ?: "",
            sttLanguage = prefs[KEY_STT_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "es",
            sttTrimSilences = prefs[KEY_STT_TRIM_SILENCES] ?: true,
            sttFastMode = prefs[KEY_STT_FAST_MODE] ?: false,
            sttSegmentMinutes = prefs[KEY_STT_SEGMENT_MINUTES] ?: 0,
            diagnosticLogsEnabled = prefs[KEY_DIAGNOSTIC_LOGS_ENABLED] ?: false
        )

        val validatedRes = SettingsJsonCodec.decodeAndValidate(rawJson, currentSnapshot)
        if (validatedRes.isFailure) {
            return Result.failure(validatedRes.exceptionOrNull() ?: IllegalArgumentException("JSON inválido"))
        }
        val validated = validatedRes.getOrThrow()

        context.dataStore.edit { editPrefs ->
            editPrefs[KEY_SERVER_URL] = validated.serverUrl
            editPrefs[KEY_DONE_URL] = validated.doneUrl
            editPrefs[KEY_PROXY_URL] = validated.proxyUrl
            editPrefs[KEY_USE_PROXY] = validated.useProxy
            editPrefs[KEY_DAV_USER] = validated.davUser
            editPrefs[KEY_DAV_PASS] = validated.davPass
            editPrefs[KEY_THEME] = validated.theme
            editPrefs[KEY_SHOW_IMAGES] = validated.showImages
            editPrefs[KEY_SHOW_FAVICONS] = validated.showFavicons
            editPrefs[KEY_NOTIF_ENABLED] = validated.notifEnabled
            editPrefs[KEY_NOTIF_ON_START] = validated.notifOnStart
            editPrefs[KEY_NOTIF_ON_DUE] = validated.notifOnDue
            editPrefs[KEY_NOTIF_DAYS_BEFORE] = validated.notifDaysBefore
            editPrefs[KEY_NOTIF_DEFAULT_TIME] = validated.notifDefaultTime
            editPrefs[KEY_PINNED_TAGS] = serializePinnedTagsJson(validated.pinnedTags)
            editPrefs[KEY_SHOW_PIN_ACTIONS] = validated.showPinActions
            editPrefs[KEY_FONT_SCALE] = validated.appFontScale
            editPrefs[KEY_EXTRA_LISTS] = serializeListsJson(validated.extraLists)
            val resolvedActiveId = if (validated.activeListId != TaskListProfile.DEFAULT_LIST_ID &&
                validated.extraLists.none { it.id == validated.activeListId }
            ) {
                TaskListProfile.DEFAULT_LIST_ID
            } else {
                validated.activeListId
            }
            editPrefs[KEY_ACTIVE_LIST_ID] = resolvedActiveId
            editPrefs[KEY_MAIN_LIST_NAME] = validated.mainListName
            editPrefs[KEY_OPEN_ON_DASHBOARD] = validated.openOnDashboard
            editPrefs[KEY_AUDIO_TRANSCRIPTION_URL] = validated.audioTranscriptionUrl.trim()
                .ifBlank { "http://192.168.1.116:8439/" }
            editPrefs[KEY_STT_WHISPER_WEBDAV_URL] = validated.sttWhisperWebDavUrl.trim()
                .ifBlank { WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL }
            editPrefs[KEY_STT_ONNX_WEBDAV_URL] = validated.sttOnnxWebDavUrl.trim()
            editPrefs[KEY_STT_SELECTED_MODEL_ID] = validated.sttSelectedModelId
            editPrefs[KEY_STT_LANGUAGE] = validated.sttLanguage
            editPrefs[KEY_STT_TRIM_SILENCES] = validated.sttTrimSilences
            editPrefs[KEY_STT_FAST_MODE] = validated.sttFastMode
            editPrefs[KEY_STT_SEGMENT_MINUTES] = validated.sttSegmentMinutes
            editPrefs[KEY_DIAGNOSTIC_LOGS_ENABLED] = validated.diagnosticLogsEnabled
        }
        DiagnosticLogger.setEnabled(validated.diagnosticLogsEnabled)
        return Result.success(Unit)
    }

    suspend fun updateDisplayOptions(showImages: Boolean, showFavicons: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SHOW_IMAGES] = showImages
            prefs[KEY_SHOW_FAVICONS] = showFavicons
        }
    }

    suspend fun setTheme(theme: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_THEME] = theme
        }
    }

    suspend fun updateLastSync(timestamp: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_SYNC] = timestamp
        }
    }

    suspend fun togglePinnedTag(tag: String) {
        context.dataStore.edit { prefs ->
            val current = parsePinnedTagsJson(prefs[KEY_PINNED_TAGS]).toMutableList()
            val existingIdx = current.indexOfFirst { it.equals(tag, ignoreCase = true) }
            if (existingIdx >= 0) {
                current.removeAt(existingIdx)
            } else {
                current.add(tag)
            }
            prefs[KEY_PINNED_TAGS] = serializePinnedTagsJson(current)
        }
    }

    suspend fun setShowPinActions(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SHOW_PIN_ACTIONS] = enabled
        }
    }

    suspend fun setFontScale(scale: Float) {
        context.dataStore.edit { prefs ->
            prefs[KEY_FONT_SCALE] = scale.coerceIn(0.75f, 1.55f)
        }
    }

    suspend fun saveExtraLists(lists: List<TaskListProfile>) {
        context.dataStore.edit { prefs ->
            prefs[KEY_EXTRA_LISTS] = serializeListsJson(lists)
            val activeId = prefs[KEY_ACTIVE_LIST_ID] ?: TaskListProfile.DEFAULT_LIST_ID
            if (activeId != TaskListProfile.DEFAULT_LIST_ID && lists.none { it.id == activeId }) {
                prefs[KEY_ACTIVE_LIST_ID] = TaskListProfile.DEFAULT_LIST_ID
            }
        }
    }

    suspend fun setActiveListId(listId: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_LIST_ID] = listId
        }
    }

    suspend fun setMainListName(name: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_MAIN_LIST_NAME] = name.trim().ifBlank { "Principal" }
        }
    }

    suspend fun setOpenOnDashboard(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_OPEN_ON_DASHBOARD] = enabled
        }
    }

    suspend fun setDiagnosticLogsEnabled(enabled: Boolean) {
        DiagnosticLogger.setEnabled(enabled)
        context.dataStore.edit { prefs ->
            prefs[KEY_DIAGNOSTIC_LOGS_ENABLED] = enabled
        }
    }

    suspend fun getListCache(listId: String): String? {
        return context.dataStore.data.first()[listCacheKey(listId)]
    }

    suspend fun saveListCache(listId: String, content: String) {
        context.dataStore.edit { prefs ->
            prefs[listCacheKey(listId)] = content
        }
    }

    suspend fun addPendingAudioUpload(listId: String, audioRef: String) {
        val normalizedRef = audioRef.trim()
        val fileName = normalizedRef.substringAfterLast('/').trim()
        if (fileName.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parsePendingAudioUploadsJson(prefs[KEY_PENDING_AUDIO_UPLOADS]).toMutableList()
            val alreadyQueued = current.any {
                it.listId == listId && it.audioRef.substringAfterLast('/').trim() == fileName
            }
            if (!alreadyQueued) {
                current.add(PendingAudioUpload(listId = listId, audioRef = normalizedRef))
                prefs[KEY_PENDING_AUDIO_UPLOADS] = serializePendingAudioUploadsJson(current)
            }
        }
    }

    suspend fun removePendingAudioUpload(listId: String, audioRef: String) {
        val fileName = audioRef.trim().substringAfterLast('/').trim()
        if (fileName.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parsePendingAudioUploadsJson(prefs[KEY_PENDING_AUDIO_UPLOADS])
            val updated = current.filterNot {
                it.listId == listId && it.audioRef.substringAfterLast('/').trim() == fileName
            }
            prefs[KEY_PENDING_AUDIO_UPLOADS] = serializePendingAudioUploadsJson(updated)
        }
    }

    suspend fun removePendingAudioUploadByFilename(audioRef: String) {
        val fileName = audioRef.trim().substringAfterLast('/').trim()
        if (fileName.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parsePendingAudioUploadsJson(prefs[KEY_PENDING_AUDIO_UPLOADS])
            val updated = current.filterNot {
                it.audioRef.substringAfterLast('/').trim() == fileName
            }
            prefs[KEY_PENDING_AUDIO_UPLOADS] = serializePendingAudioUploadsJson(updated)
        }
    }

    suspend fun getPendingAudioUploads(listId: String): List<String> {
        val prefs = context.dataStore.data.first()
        return parsePendingAudioUploadsJson(prefs[KEY_PENDING_AUDIO_UPLOADS])
            .filter { it.listId == listId }
            .map { it.audioRef }
    }

    suspend fun hasPendingAudioUploads(listId: String): Boolean {
        return getPendingAudioUploads(listId).isNotEmpty()
    }

    suspend fun addPendingImageUpload(listId: String, imageRef: String) {
        val normalizedRef = imageRef.trim()
        val fileName = normalizedRef.substringAfterLast('/').trim()
        if (fileName.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parsePendingImageUploadsJson(prefs[KEY_PENDING_IMAGE_UPLOADS]).toMutableList()
            val alreadyQueued = current.any {
                it.listId == listId && it.imageRef.substringAfterLast('/').trim() == fileName
            }
            if (!alreadyQueued) {
                current.add(PendingImageUpload(listId = listId, imageRef = normalizedRef))
                prefs[KEY_PENDING_IMAGE_UPLOADS] = serializePendingImageUploadsJson(current)
            }
        }
    }

    suspend fun removePendingImageUpload(listId: String, imageRef: String) {
        val fileName = imageRef.trim().substringAfterLast('/').trim()
        if (fileName.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parsePendingImageUploadsJson(prefs[KEY_PENDING_IMAGE_UPLOADS])
            val updated = current.filterNot {
                it.listId == listId && it.imageRef.substringAfterLast('/').trim() == fileName
            }
            prefs[KEY_PENDING_IMAGE_UPLOADS] = serializePendingImageUploadsJson(updated)
        }
    }

    suspend fun removePendingImageUploadByFilename(imageRef: String) {
        val fileName = imageRef.trim().substringAfterLast('/').trim()
        if (fileName.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parsePendingImageUploadsJson(prefs[KEY_PENDING_IMAGE_UPLOADS])
            val updated = current.filterNot {
                it.imageRef.substringAfterLast('/').trim() == fileName
            }
            prefs[KEY_PENDING_IMAGE_UPLOADS] = serializePendingImageUploadsJson(updated)
        }
    }

    suspend fun getPendingImageUploads(listId: String): List<String> {
        val prefs = context.dataStore.data.first()
        return parsePendingImageUploadsJson(prefs[KEY_PENDING_IMAGE_UPLOADS])
            .filter { it.listId == listId }
            .map { it.imageRef }
    }

    suspend fun hasPendingImageUploads(listId: String): Boolean {
        return getPendingImageUploads(listId).isNotEmpty()
    }

    private fun parsePinnedTagsJson(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializePinnedTagsJson(tags: List<String>): String {
        val arr = JSONArray()
        tags.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun parseListsJson(raw: String?): List<TaskListProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    val serverUrl = obj.optString("serverUrl").trim()
                    val doneUrl = obj.optString("doneUrl").trim()
                    if (id.isNotEmpty() && name.isNotEmpty() && serverUrl.isNotEmpty()) {
                        add(
                            TaskListProfile(
                                id = id,
                                name = name,
                                serverUrl = serverUrl,
                                doneUrl = doneUrl,
                                useSameServerAuth = obj.optBoolean("useSameServerAuth", true),
                                username = obj.optString("username", ""),
                                password = obj.optString("password", ""),
                                useProxy = obj.optBoolean("useProxy", false),
                                proxyUrl = obj.optString("proxyUrl", "http://192.168.1.116:94")
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeListsJson(lists: List<TaskListProfile>): String {
        val arr = JSONArray()
        lists.forEach { list ->
            val obj = JSONObject().apply {
                put("id", list.id)
                put("name", list.name)
                put("serverUrl", list.serverUrl)
                put("doneUrl", list.doneUrl)
                put("useSameServerAuth", list.useSameServerAuth)
                put("username", list.username)
                put("password", list.password)
                put("useProxy", list.useProxy)
                put("proxyUrl", list.proxyUrl)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parsePendingAudioUploadsJson(raw: String?): List<PendingAudioUpload> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val listId = obj.optString("listId").trim()
                    val audioRef = obj.optString("audioRef").trim()
                    if (listId.isNotEmpty() && audioRef.isNotEmpty()) {
                        add(PendingAudioUpload(listId = listId, audioRef = audioRef))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializePendingAudioUploadsJson(items: List<PendingAudioUpload>): String {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("listId", item.listId)
                put("audioRef", item.audioRef)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parsePendingImageUploadsJson(raw: String?): List<PendingImageUpload> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val listId = obj.optString("listId").trim()
                    val imageRef = obj.optString("imageRef").trim()
                    if (listId.isNotEmpty() && imageRef.isNotEmpty()) {
                        add(PendingImageUpload(listId = listId, imageRef = imageRef))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializePendingImageUploadsJson(items: List<PendingImageUpload>): String {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("listId", item.listId)
                put("imageRef", item.imageRef)
            }
            arr.put(obj)
        }
        return arr.toString()
    }
}
