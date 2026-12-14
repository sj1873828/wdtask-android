package com.example.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.FilterType
import com.example.data.model.TaskItem
import com.example.data.model.TaskListProfile
import com.example.data.model.TaskOrdering
import com.example.data.model.TaskSearchAndSort
import com.example.data.model.TodoTxtParser
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TaskRepository
import com.example.data.repository.TaskRepositoryImpl
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.data.model.WebDavConfig
import com.example.data.remote.LinkMetadataExtractor
import com.example.image.TaskImageStorage
import com.example.logging.DiagnosticLogger
import com.example.notification.NotificationScheduler
import com.example.stt.SttModelInfo
import com.example.stt.SttModelManager
import com.example.stt.TranscriptionEngine
import com.example.stt.TranscriptionEventBus
import com.example.stt.TranscriptionPreferences
import com.example.ui.markdown.MarkdownFileCleaner
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class TaskViewModel(
    private val context: Context,
    private val taskRepository: TaskRepository,
    private val settingsRepository: SettingsRepository,
    private val linkMetadataExtractor: LinkMetadataExtractor,
    private val sttModelManager: SttModelManager,
    private val transcriptionEngine: TranscriptionEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(TaskUiState())
    val uiState: StateFlow<TaskUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var timeTrackerJob: Job? = null
    private var debouncedSaveJob: Job? = null
    private var networkSyncJob: Job? = null
    private var timeTrackerStartTime: Long = 0L
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var latestWebDavConfig: WebDavConfig = WebDavConfig()

    init {
        observeTasks()
        observeConfig()
        observeUiPreferences()
        observePinnedTags()
        observeTaskLists()
        observeExternalSync()
        observeTranscriptionState()
        fetchMarkdownFiles()
        // Initial sync from WebDAV (also uploads any offline pending tasks, audios, and images)
        syncWithWebDav(silent = true)
        registerNetworkCallback()
    }

    private fun observeExternalSync() {
        viewModelScope.launch {
            settingsRepository.lastSyncFlow.drop(1).collect { ts ->
                if (ts > 0L) {
                    _uiState.update { it.copy(syncStatus = SyncStatus.SAVED, errorMessage = null) }
                    fetchMarkdownFiles()
                }
            }
        }
    }

    private fun registerNetworkCallback() {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            connectivityManager = cm
            var skipInitial = isNetworkCurrentlyConnected(cm)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (skipInitial) {
                        skipInitial = false
                        return
                    }
                    schedulePendingSyncOnReconnect()
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun isNetworkCurrentlyConnected(cm: ConnectivityManager): Boolean {
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun schedulePendingSyncOnReconnect() {
        networkSyncJob?.cancel()
        networkSyncJob = viewModelScope.launch {
            delay(1500L)
            if (!taskRepository.hasPendingSyncWork()) return@launch
            _uiState.update { it.copy(syncStatus = SyncStatus.SYNCING) }
            var result = taskRepository.syncWithWebDav()
            if (result.isFailure) {
                delay(4000L)
                if (taskRepository.hasPendingSyncWork()) {
                    result = taskRepository.syncWithWebDav()
                }
            }
            if (result.isSuccess) {
                _uiState.update { it.copy(syncStatus = SyncStatus.SAVED) }
                _events.emit("Conexión recuperada: tareas y audios sincronizados")
            } else {
                DiagnosticLogger.logWarning(
                    tag = "TaskSync",
                    description = "Sincronización automática tras reconexión fallida",
                    throwable = result.exceptionOrNull()
                )
                _uiState.update { it.copy(syncStatus = SyncStatus.ERROR) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        val cm = connectivityManager
        val cb = networkCallback
        if (cm != null && cb != null) {
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
    }

    private fun observeConfig() {
        viewModelScope.launch {
            settingsRepository.configFlow.collect { cfg ->
                latestWebDavConfig = cfg
                _uiState.update {
                    it.copy(
                        showImages = cfg.showImages,
                        showFavicons = cfg.showFavicons,
                        audioTranscriptionUrl = cfg.audioTranscriptionUrl
                    )
                }
            }
        }
    }

    private fun observeTranscriptionState() {
        viewModelScope.launch {
            settingsRepository.transcriptionPreferencesFlow.collect { prefs ->
                _uiState.update { it.copy(transcriptionPreferences = prefs) }
            }
        }
        viewModelScope.launch {
            TranscriptionEventBus.activeTranscriptions.collect { activeMap ->
                _uiState.update { it.copy(activeTranscriptions = activeMap) }
            }
        }
        viewModelScope.launch {
            TranscriptionEventBus.completions.collect {
                _uiState.update { it.copy(transcriptRevision = it.transcriptRevision + 1) }
            }
        }
        viewModelScope.launch {
            TranscriptionEventBus.messages.collect { msg ->
                _events.emit(msg)
            }
        }
    }

    private fun observeUiPreferences() {
        viewModelScope.launch {
            combine(
                settingsRepository.showPinActionsFlow,
                settingsRepository.fontScaleFlow
            ) { showPin, fontScale ->
                showPin to fontScale
            }.collect { (showPin, fontScale) ->
                _uiState.update { it.copy(showPinActions = showPin, fontScale = fontScale) }
            }
        }
    }

    private fun observePinnedTags() {
        viewModelScope.launch {
            settingsRepository.pinnedTagsFlow.collect { pinned ->
                _uiState.update { it.copy(pinnedTags = pinned) }
            }
        }
    }

    private fun observeTaskLists() {
        viewModelScope.launch {
            combine(
                settingsRepository.mainConfigFlow,
                settingsRepository.mainListNameFlow,
                settingsRepository.extraListsFlow,
                settingsRepository.activeListIdFlow
            ) { mainCfg, mainName, extraLists, activeId ->
                val mainProfile = TaskListProfile(
                    id = TaskListProfile.DEFAULT_LIST_ID,
                    name = mainName,
                    serverUrl = mainCfg.serverUrl,
                    doneUrl = mainCfg.doneUrl,
                    useSameServerAuth = true,
                    username = mainCfg.username,
                    password = mainCfg.password,
                    useProxy = mainCfg.useProxy,
                    proxyUrl = mainCfg.proxyUrl
                )
                Triple(listOf(mainProfile) + extraLists, activeId, Unit)
            }.collect { (allLists, activeId, _) ->
                _uiState.update { it.copy(availableLists = allLists, activeListId = activeId) }
            }
        }
    }

    private fun observeTasks() {
        viewModelScope.launch {
            combine(taskRepository.tasksFlow, settingsRepository.notificationSettingsFlow) { tasks, notifSettings ->
                tasks to notifSettings
            }.collect { (tasks, notifSettings) ->
                _uiState.update { current ->
                    // Re-evaluate active subtask parent if present
                    val updatedParent = if (current.activeSubtaskParent != null) {
                        tasks.find { it.id == current.activeSubtaskParent.id }
                    } else null
                    val updatedSearchResults = if (
                        current.searchQuery.isNotBlank() ||
                        current.searchSelectedProjects.isNotEmpty() ||
                        current.searchSelectedContexts.isNotEmpty()
                    ) {
                        TaskSearchAndSort.executeGeneralSearch(
                            allTasks = tasks,
                            query = current.searchQuery,
                            selectedProjects = current.searchSelectedProjects,
                            selectedContexts = current.searchSelectedContexts
                        ).matchingTasks
                    } else {
                        current.searchResults
                    }
                    current.copy(
                        tasks = tasks,
                        activeSubtaskParent = updatedParent,
                        searchResults = updatedSearchResults
                    )
                }
                NotificationScheduler.scheduleAlarmsForTasks(context, tasks, notifSettings)
            }
        }
    }

    fun setFilter(filter: FilterType) {
        val defaultWeekDate = when (filter) {
            FilterType.Today -> TodoTxtParser.getTodayString()
            FilterType.Yesterday -> {
                val cal = Calendar.getInstance()
                cal.add(Calendar.DAY_OF_YEAR, -1)
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            }
            else -> null
        }
        _uiState.update {
            it.copy(
                currentFilter = filter,
                selectedWeekDate = defaultWeekDate,
                activeSubtaskParent = null,
                sectionSearchQuery = "",
                subtaskSearchQuery = ""
            )
        }
    }

    fun selectWeekDate(dateStr: String?) {
        _uiState.update { it.copy(selectedWeekDate = dateStr, activeSubtaskParent = null, subtaskSearchQuery = "") }
    }

    fun openSubtaskFocus(parentTask: TaskItem) {
        _uiState.update {
            it.copy(
                activeSubtaskParent = parentTask,
                isQuickAddVisible = false,
                subtaskSearchQuery = ""
            )
        }
    }

    fun exitSubtaskFocus() {
        _uiState.update {
            it.copy(
                activeSubtaskParent = null,
                isQuickAddVisible = false,
                subtaskSearchQuery = ""
            )
        }
    }

    fun updateSectionSearchQuery(query: String) {
        _uiState.update { it.copy(sectionSearchQuery = query) }
    }

    fun updateSubtaskSearchQuery(query: String) {
        _uiState.update { it.copy(subtaskSearchQuery = query) }
    }

    fun toggleQuickAdd() {
        _uiState.update { it.copy(isQuickAddVisible = !it.isQuickAddVisible) }
    }

    fun toggleGroup(groupKey: String) {
        _uiState.update { current ->
            val set = current.collapsedGroupKeys.toMutableSet()
            if (set.contains(groupKey)) set.remove(groupKey) else set.add(groupKey)
            current.copy(collapsedGroupKeys = set)
        }
    }

    fun toggleSubtasksExpanded(parentId: Long) {
        _uiState.update { current ->
            val set = current.expandedParentTaskIds.toMutableSet()
            if (set.contains(parentId)) set.remove(parentId) else set.add(parentId)
            current.copy(expandedParentTaskIds = set)
        }
    }

    fun submitQuickTask(input: String) {
        val trimmed = input.replace(Regex("""\s*\r?\n+\s*"""), " ").trim()
        if (trimmed.isEmpty()) return

        var processed = trimmed
        val bareUrlRegex = Regex("""https?://[^\s<>"{}|\\^`\[\]()]+""", RegexOption.IGNORE_CASE)
        val hasStructuredUrl = processed.contains("url:[", ignoreCase = true)
        val urlMatch = if (!hasStructuredUrl) bareUrlRegex.find(processed) else null

        if (processed.matches(Regex("""^https?://\S+$"""))) {
            processed = "[$processed]($processed)"
        }

        val state = _uiState.value
        val todayStr = TodoTxtParser.getTodayString()

        if (state.activeSubtaskParent != null) {
            val parent = state.activeSubtaskParent
            viewModelScope.launch {
                var parentHash = parent.projects.find { it.startsWith("id_") }
                if (parentHash == null) {
                    parentHash = "id_" + UUID.randomUUID().toString().substring(0, 5)
                    val updatedProjects = parent.projects + parentHash
                    val updatedParent = parent.copy(
                        projects = updatedProjects,
                        text = "${parent.text} +$parentHash"
                    )
                    taskRepository.updateTask(updatedParent)
                }

                val subtaskLine = "$todayStr +$parentHash/$processed"
                val parsedSub = TodoTxtParser.parse(subtaskLine)
                if (parsedSub != null) {
                    val insertedId = taskRepository.addTask(parsedSub)
                    val audioRef = extractAudioRef(processed)
                    val imageRefs = extractLocalImageRefs(processed)
                    when {
                        urlMatch != null -> {
                            val foundUrl = urlMatch.value.trimEnd('.', ',', ';', ')', ']')
                            enrichStoredTaskWithUrlMetadata(insertedId, foundUrl)
                            imageRefs.forEach { uploadImageToWebDav(it) }
                            saveToWebDavNow()
                        }
                        audioRef != null || imageRefs.isNotEmpty() -> {
                            if (audioRef != null) uploadAudioToWebDav(audioRef)
                            imageRefs.forEach { uploadImageToWebDav(it) }
                            saveToWebDavNow()
                        }
                        else -> {
                            triggerDebouncedSave()
                        }
                    }
                }
            }
            return
        }

        val parts = mutableListOf<String>()
        if (state.currentFilter == FilterType.High && !processed.matches(Regex("""^\([A-Z]\)"""))) {
            parts.add("(A)")
        }

        if (!processed.matches(Regex("""^\d{4}-\d{2}-\d{2}"""))) {
            val activeDay = state.selectedWeekDate
            if (!activeDay.isNullOrBlank() &&
                (state.currentFilter == FilterType.Today ||
                    state.currentFilter == FilterType.Yesterday ||
                    state.currentFilter == FilterType.Past7Days)
            ) {
                parts.add(activeDay)
            } else if (state.currentFilter == FilterType.Yesterday) {
                val cal = Calendar.getInstance()
                cal.add(Calendar.DAY_OF_YEAR, -1)
                parts.add(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time))
            } else {
                parts.add(todayStr)
            }
        }

        parts.add(processed)

        when (val f = state.currentFilter) {
            is FilterType.Project -> {
                if (!processed.contains("+${f.projectName}")) parts.add("+${f.projectName}")
            }
            is FilterType.Context -> {
                if (!processed.contains("@${f.contextName}")) parts.add("@${f.contextName}")
            }
            FilterType.Shared -> {
                if (!processed.contains("+compartido", ignoreCase = true)) parts.add("+compartido")
            }
            else -> {}
        }

        val fullLine = parts.joinToString(" ")
        val newTask = TodoTxtParser.parse(fullLine)
        if (newTask != null) {
            viewModelScope.launch {
                val insertedId = taskRepository.addTask(newTask)
                val audioRef = extractAudioRef(processed)
                val imageRefs = extractLocalImageRefs(processed)
                when {
                    urlMatch != null -> {
                        val foundUrl = urlMatch.value.trimEnd('.', ',', ';', ')', ']')
                        enrichStoredTaskWithUrlMetadata(insertedId, foundUrl)
                        imageRefs.forEach { uploadImageToWebDav(it) }
                        saveToWebDavNow()
                    }
                    audioRef != null || imageRefs.isNotEmpty() -> {
                        if (audioRef != null) uploadAudioToWebDav(audioRef)
                        imageRefs.forEach { uploadImageToWebDav(it) }
                        saveToWebDavNow()
                    }
                    else -> {
                        triggerDebouncedSave()
                    }
                }
            }
        }
    }

    fun addCustomTask(
        rawText: String,
        priority: String? = null,
        creationDate: String = TodoTxtParser.getTodayString(),
        dueDate: String? = null,
        startTime: String? = null,
        endTime: String? = null
    ) {
        val trimmed = rawText.replace(Regex("""\s*\r?\n+\s*"""), " ").trim()
        if (trimmed.isEmpty()) return

        var processed = trimmed
        val bareUrlRegex = Regex("""https?://[^\s<>"{}|\\^`\[\]()]+""", RegexOption.IGNORE_CASE)
        val hasStructuredUrl = processed.contains("url:[", ignoreCase = true)
        val urlMatch = if (!hasStructuredUrl) bareUrlRegex.find(processed) else null

        if (processed.matches(Regex("""^https?://\S+$"""))) {
            processed = "[$processed]($processed)"
        }

        val parts = mutableListOf<String>()
        if (!priority.isNullOrBlank() && priority in listOf("A", "B", "C")) {
            parts.add("($priority)")
        }
        parts.add(creationDate)
        parts.add(processed)
        if (!dueDate.isNullOrBlank() && !processed.contains("due:")) {
            parts.add("due:$dueDate")
        }
        if (!startTime.isNullOrBlank() && !processed.contains("start:")) {
            parts.add("start:$startTime")
        }
        if (!endTime.isNullOrBlank() && !processed.contains("end:")) {
            parts.add("end:$endTime")
        }

        val fullLine = parts.joinToString(" ")
        val newTask = TodoTxtParser.parse(fullLine)
        if (newTask != null) {
            viewModelScope.launch {
                val insertedId = taskRepository.addTask(newTask)
                val audioRef = extractAudioRef(processed)
                val imageRefs = extractLocalImageRefs(processed)
                when {
                    urlMatch != null -> {
                        val foundUrl = urlMatch.value.trimEnd('.', ',', ';', ')', ']')
                        enrichStoredTaskWithUrlMetadata(insertedId, foundUrl)
                        imageRefs.forEach { uploadImageToWebDav(it) }
                        saveToWebDavNow()
                    }
                    audioRef != null || imageRefs.isNotEmpty() -> {
                        if (audioRef != null) uploadAudioToWebDav(audioRef)
                        imageRefs.forEach { uploadImageToWebDav(it) }
                        saveToWebDavNow()
                    }
                    else -> {
                        triggerDebouncedSave()
                    }
                }
            }
        }
    }

    fun addSubtaskToParent(parent: TaskItem, subtaskInput: String) {
        addCustomSubtask(parent = parent, rawText = subtaskInput)
    }

    fun addCustomSubtask(
        parent: TaskItem,
        rawText: String,
        priority: String? = null,
        dueDate: String? = null,
        startTime: String? = null,
        endTime: String? = null
    ) {
        val trimmed = rawText.replace(Regex("""\s*\r?\n+\s*"""), " ").trim()
        if (trimmed.isEmpty()) return

        var processed = trimmed
        val bareUrlRegex = Regex("""https?://[^\s<>"{}|\\^`\[\]()]+""", RegexOption.IGNORE_CASE)
        val hasStructuredUrl = processed.contains("url:[", ignoreCase = true)
        val urlMatch = if (!hasStructuredUrl) bareUrlRegex.find(processed) else null

        if (processed.matches(Regex("""^https?://\S+$"""))) {
            processed = "[$processed]($processed)"
        }
        if (!dueDate.isNullOrBlank() && !processed.contains("due:")) {
            processed = "$processed due:$dueDate"
        }
        if (!startTime.isNullOrBlank() && !processed.contains("start:")) {
            processed = "$processed start:$startTime"
        }
        if (!endTime.isNullOrBlank() && !processed.contains("end:")) {
            processed = "$processed end:$endTime"
        }

        val todayStr = TodoTxtParser.getTodayString()
        viewModelScope.launch {
            var parentHash = parent.projects.find { it.startsWith("id_") }
            if (parentHash == null) {
                parentHash = "id_" + UUID.randomUUID().toString().substring(0, 5)
                val updatedProjects = parent.projects + parentHash
                val updatedParent = parent.copy(
                    projects = updatedProjects,
                    text = "${parent.text} +$parentHash"
                )
                taskRepository.updateTask(updatedParent)
            }

            val prioPrefix = if (!priority.isNullOrBlank() && priority in listOf("A", "B", "C")) {
                "($priority) "
            } else ""
            val subtaskLine = "${prioPrefix}$todayStr +$parentHash/$processed"
            val parsedSub = TodoTxtParser.parse(subtaskLine)
            if (parsedSub != null) {
                val insertedId = taskRepository.addTask(parsedSub)
                _uiState.update { current ->
                    current.copy(expandedParentTaskIds = current.expandedParentTaskIds + parent.id)
                }
                val audioRef = extractAudioRef(processed)
                val imageRefs = extractLocalImageRefs(processed)
                when {
                    urlMatch != null -> {
                        val foundUrl = urlMatch.value.trimEnd('.', ',', ';', ')', ']')
                        enrichStoredTaskWithUrlMetadata(insertedId, foundUrl)
                        imageRefs.forEach { uploadImageToWebDav(it) }
                        saveToWebDavNow()
                    }
                    audioRef != null || imageRefs.isNotEmpty() -> {
                        if (audioRef != null) uploadAudioToWebDav(audioRef)
                        imageRefs.forEach { uploadImageToWebDav(it) }
                        saveToWebDavNow()
                    }
                    else -> {
                        triggerDebouncedSave()
                    }
                }
            }
        }
    }

    /**
     * Imports a URL explicitly from the in-app Import URL dialog, resolving its page/video title,
     * favicon, and thumbnail image so toggling "Mostrar imágenes" / "Mostrar favicons" shows them anytime.
     */
    fun importUrlTask(rawUrl: String, noteOrTags: String = "") {
        val normalizedUrl = rawUrl.trim().let {
            if (!it.startsWith("http://", ignoreCase = true) && !it.startsWith("https://", ignoreCase = true)) {
                "https://$it"
            } else it
        }
        if (normalizedUrl.isBlank()) return

        val todayStr = TodoTxtParser.getTodayString()
        val extraNote = noteOrTags.replace(Regex("""\s*\r?\n+\s*"""), " ").trim()
        val state = _uiState.value

        val filterTag = when (val f = state.currentFilter) {
            is FilterType.Project -> if (!extraNote.contains("+${f.projectName}")) "+${f.projectName}" else null
            is FilterType.Context -> if (!extraNote.contains("@${f.contextName}")) "@${f.contextName}" else null
            FilterType.Shared -> if (!extraNote.contains("+compartido", ignoreCase = true)) "+compartido" else null
            else -> null
        }

        viewModelScope.launch {
            val metadata = linkMetadataExtractor.extract(
                rawUrl = normalizedUrl,
                extractFavicon = true,
                extractImage = true
            )
            val resolvedTitle = metadata.title?.replace("[", "(")?.replace("]", ")")?.ifBlank { null }
                ?: metadata.url

            val parts = mutableListOf<String>()
            parts.add(todayStr)
            if (extraNote.isNotBlank() && !extraNote.startsWith("+") && !extraNote.startsWith("@")) {
                parts.add(extraNote)
            }
            parts.add("title:[$resolvedTitle]")
            parts.add("url:[${metadata.url}]")
            if (!metadata.faviconUrl.isNullOrBlank()) {
                parts.add("favicon:[${metadata.faviconUrl}]")
            }
            if (!metadata.imageUrl.isNullOrBlank()) {
                parts.add("image:[${metadata.imageUrl}]")
            }
            if (extraNote.isNotBlank() && (extraNote.startsWith("+") || extraNote.startsWith("@"))) {
                parts.add(extraNote)
            }
            if (!filterTag.isNullOrBlank()) {
                parts.add(filterTag)
            }

            val parsed = TodoTxtParser.parse(parts.joinToString(" "))
            if (parsed != null) {
                taskRepository.addTask(parsed)
                saveToWebDavNow()
                _events.emit("URL importada: $resolvedTitle")
            }
        }
    }

    private suspend fun enrichStoredTaskWithUrlMetadata(taskId: Long, rawUrl: String) {
        val metadata = linkMetadataExtractor.extract(
            rawUrl = rawUrl,
            extractFavicon = true,
            extractImage = true
        )
        val stored = taskRepository.getTaskById(taskId) ?: return
        val resolvedTitle = (metadata.title ?: metadata.url)
            .replace("[", "(")
            .replace("]", ")")
            .ifBlank { metadata.url }

        val richParts = mutableListOf(
            "title:[$resolvedTitle]",
            "url:[${metadata.url}]"
        )
        if (!metadata.faviconUrl.isNullOrBlank()) {
            richParts.add("favicon:[${metadata.faviconUrl}]")
        }
        if (!metadata.imageUrl.isNullOrBlank()) {
            richParts.add("image:[${metadata.imageUrl}]")
        }
        val richBlock = richParts.joinToString(" ")

        val mdLinkPattern = Regex("""\[${Regex.escape(rawUrl)}\]\(${Regex.escape(rawUrl)}\)""")
        val bareUrlPattern = Regex(Regex.escape(rawUrl))
        val updatedText = when {
            mdLinkPattern.containsMatchIn(stored.text) -> stored.text.replace(mdLinkPattern, richBlock)
            bareUrlPattern.containsMatchIn(stored.text) -> stored.text.replace(bareUrlPattern, richBlock)
            else -> "${stored.text} $richBlock".trim()
        }

        val updatedTask = stored.copy(text = updatedText)
        val serialized = TodoTxtParser.stringify(updatedTask)
        val reparsed = TodoTxtParser.parse(serialized, id = stored.id, sortOrder = stored.sortOrder)
        taskRepository.updateTask(reparsed ?: updatedTask)
    }

    /**
     * Handles content shared from other Android apps via ACTION_SEND:
     * - Plain text -> added directly as a task with +compartido.
     * - URL only -> added as a task with page/video title, favicon, and preview image + +compartido.
     * - Text + URL -> preserves user note and extracts page/video title, favicon, and preview image.
     */
    fun handleSharedContent(sharedText: String, sharedSubject: String? = null) {
        val normalizedText = sharedText.replace(Regex("""\s*\r?\n+\s*"""), " ").trim()
        val normalizedSubject = sharedSubject?.replace(Regex("""\s*\r?\n+\s*"""), " ")?.trim()
        val combined = when {
            !normalizedSubject.isNullOrBlank() && normalizedText.isNotBlank() &&
                !normalizedText.contains(normalizedSubject, ignoreCase = true) -> "$normalizedSubject $normalizedText"
            normalizedText.isNotBlank() -> normalizedText
            !normalizedSubject.isNullOrBlank() -> normalizedSubject
            else -> ""
        }.trim()

        if (combined.isEmpty()) return

        val urlRegex = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)
        val urlMatch = urlRegex.find(combined)
        val todayStr = TodoTxtParser.getTodayString()

        if (urlMatch == null) {
            val withTag = if (combined.contains("+compartido", ignoreCase = true)) {
                combined
            } else {
                "$combined +compartido"
            }
            val newTask = TodoTxtParser.parse("$todayStr $withTag")
            if (newTask != null) {
                viewModelScope.launch {
                    taskRepository.addTask(newTask)
                    _uiState.update { it.copy(currentFilter = FilterType.Shared, activeSubtaskParent = null) }
                    saveToWebDavNow()
                    _events.emit("Tarea añadida en Compartido")
                }
            }
            return
        }

        val foundUrl = urlMatch.value.trimEnd('.', ',', ';', ')', ']')
        val remainingText = combined.replace(urlMatch.value, "").replace(Regex("""\s{2,}"""), " ").trim()
        val hasExtraText = remainingText.isNotBlank()

        viewModelScope.launch {
            val safeTitle = if (hasExtraText) {
                remainingText.replace("[", "(").replace("]", ")")
            } else {
                foundUrl
            }

            val initialContent = "title:[$safeTitle] url:[$foundUrl] +compartido"
            val initialTask = TodoTxtParser.parse("$todayStr $initialContent")
            if (initialTask != null) {
                val insertedId = taskRepository.addTask(initialTask)
                _uiState.update { it.copy(currentFilter = FilterType.Shared, activeSubtaskParent = null) }

                // Always extract title, favicon, and preview image so toggling display options works anytime
                val metadata = linkMetadataExtractor.extract(
                    rawUrl = foundUrl,
                    extractFavicon = true,
                    extractImage = true
                )
                val fetchedTitle = metadata.title?.replace("[", "(")?.replace("]", ")")?.trim()?.takeIf { it.isNotBlank() }
                val resolvedTitle = fetchedTitle ?: safeTitle

                val extraPrefix = if (hasExtraText && fetchedTitle != null &&
                    !fetchedTitle.contains(remainingText, ignoreCase = true) &&
                    !remainingText.contains(fetchedTitle, ignoreCase = true) &&
                    normalizedSubject != remainingText
                ) {
                    remainingText
                } else null

                val enrichedParts = mutableListOf<String>()
                if (!extraPrefix.isNullOrBlank()) {
                    enrichedParts.add(extraPrefix)
                }
                enrichedParts.add("title:[$resolvedTitle]")
                enrichedParts.add("url:[${metadata.url}]")
                if (!metadata.faviconUrl.isNullOrBlank()) {
                    enrichedParts.add("favicon:[${metadata.faviconUrl}]")
                }
                if (!metadata.imageUrl.isNullOrBlank()) {
                    enrichedParts.add("image:[${metadata.imageUrl}]")
                }
                enrichedParts.add("+compartido")
                val enrichedContent = enrichedParts.joinToString(" ")

                val stored = taskRepository.getTaskById(insertedId)
                if (stored != null) {
                    val enrichedLine = listOfNotNull(stored.creationDate, enrichedContent).joinToString(" ")
                    val reparsed = TodoTxtParser.parse(enrichedLine, id = stored.id, sortOrder = stored.sortOrder)
                    if (reparsed != null) {
                        taskRepository.updateTask(reparsed)
                    } else {
                        taskRepository.updateTask(stored.copy(text = enrichedContent))
                    }
                }

                saveToWebDavNow()
                _events.emit(
                    if (hasExtraText) "Enlace y texto añadidos en Compartido"
                    else "URL importada en Compartido"
                )
            }
        }
    }

    private fun extractAudioRef(text: String): String? =
        Regex("""audio:\[(.*?)\]""").find(text)?.groupValues?.getOrNull(1)
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != "undefined" }

    private fun extractLocalImageRefs(text: String): List<String> =
        com.example.data.repository.TaskRepositoryImpl.extractLocalImageRefs(text)

    private suspend fun uploadAudioToWebDav(audioRef: String) {
        _uiState.update { it.copy(syncStatus = SyncStatus.SYNCING) }
        val result = taskRepository.uploadAudioFile(audioRef)
        if (result.isSuccess) {
            _events.emit("Audio subido a la carpeta /audio/ en WebDAV")
        } else {
            DiagnosticLogger.logWarning(
                tag = "TaskMedia",
                description = "No se pudo subir archivo de audio a WebDAV; pendiente para reintento",
                throwable = result.exceptionOrNull()
            )
            _events.emit("Audio guardado en local; se subirá automáticamente al recuperar la conexión")
        }
    }

    private suspend fun uploadImageToWebDav(imageRef: String) {
        _uiState.update { it.copy(syncStatus = SyncStatus.SYNCING) }
        val result = taskRepository.uploadImageFile(imageRef)
        if (result.isSuccess) {
            _events.emit("Imagen subida a la carpeta /imagen/ en WebDAV")
        } else {
            DiagnosticLogger.logWarning(
                tag = "TaskMedia",
                description = "No se pudo subir imagen a WebDAV; pendiente para reintento",
                throwable = result.exceptionOrNull()
            )
            _events.emit("Imagen guardada en local; se subirá automáticamente al recuperar la conexión")
        }
    }

    suspend fun ensureLocalImageAvailable(imageRef: String): File? {
        val localFile = TaskImageStorage.resolveImageFile(context, imageRef)
        if (localFile.exists() && localFile.length() > 0L) return localFile
        return taskRepository.downloadImageFile(imageRef).getOrNull()
    }

    private suspend fun saveToWebDavNow() {
        debouncedSaveJob?.cancel()
        _uiState.update { it.copy(syncStatus = SyncStatus.SYNCING) }
        val res = taskRepository.saveToWebDav()
        if (res.isSuccess) {
            _uiState.update { it.copy(syncStatus = SyncStatus.SAVED) }
        } else {
            DiagnosticLogger.logError(
                tag = "TaskSync",
                description = "Error al guardar lista de tareas en WebDAV",
                throwable = res.exceptionOrNull()
            )
            _uiState.update { it.copy(syncStatus = SyncStatus.UNSAVED) }
        }
    }

    fun toggleTaskCompleted(task: TaskItem) {
        viewModelScope.launch {
            val nowCompleted = !task.isCompleted
            val updated = task.copy(
                isCompleted = nowCompleted,
                completionDate = if (nowCompleted) TodoTxtParser.getTodayString() else null
            )
            taskRepository.updateTask(updated)

            // If task is completed and has recurrence, spawn next task
            if (updated.isCompleted && !task.hasRecurrence.isNullOrEmpty()) {
                val recurrenceTask = TodoTxtParser.parse(task.originalLine.removePrefix("x "))
                if (recurrenceTask != null) {
                    taskRepository.addTask(recurrenceTask.copy(isCompleted = false, completionDate = null))
                }
            }

            // Cascade to subtasks
            val allTasks = _uiState.value.tasks
            val subtasks = getSubtasksForTask(task, allTasks)
            subtasks.forEach { sub ->
                if (sub.isCompleted != updated.isCompleted) {
                    taskRepository.updateTask(
                        sub.copy(
                            isCompleted = updated.isCompleted,
                            completionDate = updated.completionDate
                        )
                    )
                }
            }

            triggerDebouncedSave()
        }
    }

    fun updateTask(task: TaskItem) {
        viewModelScope.launch {
            val previousAudioRef = taskRepository.getTaskById(task.id)?.text?.let(::extractAudioRef)
            val serialized = TodoTxtParser.stringify(task)
            val reparsed = TodoTxtParser.parse(serialized, id = task.id, sortOrder = task.sortOrder)
            val finalTask = reparsed ?: task
            taskRepository.updateTask(finalTask)
            val newAudioRef = extractAudioRef(finalTask.text)
            if (newAudioRef != null && newAudioRef != previousAudioRef) {
                uploadAudioToWebDav(newAudioRef)
            }
            extractLocalImageRefs(finalTask.text).forEach { imageRef ->
                uploadImageToWebDav(imageRef)
            }
            saveToWebDavNow()
        }
    }

    fun deleteTask(id: Long) {
        viewModelScope.launch {
            if (_uiState.value.activeSubtaskParent?.id == id) {
                _uiState.update { it.copy(activeSubtaskParent = null) }
            }
            taskRepository.deleteTask(id)
            triggerDebouncedSave()
        }
    }

    fun setTaskPriority(task: TaskItem, newPriority: String?) {
        viewModelScope.launch {
            val updated = task.copy(priority = newPriority)
            taskRepository.updateTask(updated)
            triggerDebouncedSave()
        }
    }

    fun reorderGroupTasks(reorderedGroup: List<TaskItem>) {
        if (reorderedGroup.isEmpty()) return
        val currentTasks = _uiState.value.tasks
        val updatedAll = TaskOrdering.applyGroupReorderToAllTasks(currentTasks, reorderedGroup)
        val sortedAll = updatedAll.sortedWith(TaskOrdering.PriorityAndManualOrderComparator)
        _uiState.update { current ->
            val updatedParent = current.activeSubtaskParent?.let { parent ->
                sortedAll.find { it.id == parent.id } ?: parent
            }
            current.copy(tasks = sortedAll, activeSubtaskParent = updatedParent)
        }
        viewModelScope.launch {
            taskRepository.reorderTasks(sortedAll)
            triggerDebouncedSave(800L)
        }
    }

    fun setTaskProject(task: TaskItem, newProject: String?) {
        viewModelScope.launch {
            val cleanProjects = if (newProject == null) {
                task.projects.filter { it.startsWith("id_") }
            } else {
                task.projects.filter { it.startsWith("id_") } + newProject
            }
            var newText = task.text.replace(Regex("""\+[^\s/]+"""), "").trim()
            if (!newProject.isNullOrEmpty()) {
                newText = "+$newProject $newText"
            }
            val updated = task.copy(projects = cleanProjects, text = newText)
            taskRepository.updateTask(updated)
            triggerDebouncedSave()
        }
    }

    fun setTaskContext(task: TaskItem, newContext: String?) {
        viewModelScope.launch {
            val cleanContexts = if (newContext == null) emptyList() else listOf(newContext)
            var newText = task.text.replace(Regex("""@[^\s/]+"""), "").trim()
            if (!newContext.isNullOrEmpty()) {
                newText = "$newText @$newContext"
            }
            val updated = task.copy(contexts = cleanContexts, text = newText)
            taskRepository.updateTask(updated)
            triggerDebouncedSave()
        }
    }

    fun rescheduleTask(task: TaskItem, newDueDate: String?) {
        viewModelScope.launch {
            var syncedText = task.text.replace(Regex("""due:\d{4}-\d{2}-\d{2}"""), "")
                .replace(Regex("""\s{2,}"""), " ")
                .trim()
            if (!newDueDate.isNullOrBlank()) {
                syncedText = "$syncedText due:$newDueDate".trim()
            }
            val updated = task.copy(dueDate = newDueDate, text = syncedText)
            taskRepository.updateTask(updated)
            saveToWebDavNow()
        }
    }

    fun rescheduleTaskWithTime(task: TaskItem, newDueDate: String?, newStartTime: String?) {
        viewModelScope.launch {
            var syncedText = task.text
                .replace(Regex("""due:\d{4}-\d{2}-\d{2}"""), "")
                .replace(Regex("""start:\d{1,2}:\d{2}"""), "")
                .replace(Regex("""\s{2,}"""), " ")
                .trim()
            val cleanDue = newDueDate?.trim()?.ifBlank { null }
            val cleanStart = newStartTime?.trim()?.ifBlank { null }
            if (cleanDue != null) {
                syncedText = "$syncedText due:$cleanDue".trim()
            }
            if (cleanStart != null) {
                syncedText = "$syncedText start:$cleanStart".trim()
            }
            val updated = task.copy(dueDate = cleanDue, startTime = cleanStart, text = syncedText)
            val serialized = TodoTxtParser.stringify(updated)
            val reparsed = TodoTxtParser.parse(serialized, id = task.id, sortOrder = task.sortOrder)
            taskRepository.updateTask(reparsed ?: updated)
            saveToWebDavNow()
        }
    }

    fun toggleTimeTracker(taskId: Long) {
        if (_uiState.value.activeTimeTrackingTaskId == taskId) {
            stopTimeTracker()
        } else {
            startTimeTracker(taskId)
        }
    }

    private fun startTimeTracker(taskId: Long) {
        stopTimeTracker()
        val task = _uiState.value.tasks.find { it.id == taskId } ?: return
        val now = Date()
        val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
        val startTimeStr = timeFormat.format(now)

        viewModelScope.launch {
            taskRepository.updateTask(task.copy(startTime = startTimeStr, endTime = null))
            _uiState.update { it.copy(activeTimeTrackingTaskId = taskId, activeTimeElapsedSeconds = 0L) }
            timeTrackerStartTime = System.currentTimeMillis()

            timeTrackerJob = launch {
                while (isActive) {
                    delay(1000)
                    val elapsed = (System.currentTimeMillis() - timeTrackerStartTime) / 1000
                    _uiState.update { it.copy(activeTimeElapsedSeconds = elapsed) }
                }
            }
            triggerDebouncedSave()
        }
    }

    private fun stopTimeTracker() {
        val activeId = _uiState.value.activeTimeTrackingTaskId ?: return
        timeTrackerJob?.cancel()
        timeTrackerJob = null

        val task = _uiState.value.tasks.find { it.id == activeId }
        if (task != null && timeTrackerStartTime > 0L) {
            val now = Date()
            val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
            val endTimeStr = timeFormat.format(now)
            val elapsedMinutes = ((System.currentTimeMillis() - timeTrackerStartTime) / 60000).toInt()
            val newSpent = task.spentMinutes + elapsedMinutes

            viewModelScope.launch {
                taskRepository.updateTask(task.copy(endTime = endTimeStr, spentMinutes = newSpent))
                triggerDebouncedSave()
            }
        }

        _uiState.update { it.copy(activeTimeTrackingTaskId = null, activeTimeElapsedSeconds = 0L) }
        timeTrackerStartTime = 0L
    }

    fun syncWithWebDav(silent: Boolean = false) {
        viewModelScope.launch {
            val hadPendingBefore = taskRepository.hasPendingSyncWork()
            _uiState.update { it.copy(syncStatus = SyncStatus.SYNCING) }
            val result = taskRepository.syncWithWebDav()
            if (result.isSuccess) {
                _uiState.update { it.copy(syncStatus = SyncStatus.SAVED) }
                fetchMarkdownFiles()
                if (!silent) {
                    _events.emit("Sincronización completada con éxito")
                } else if (hadPendingBefore && !taskRepository.hasPendingSyncWork()) {
                    _events.emit("Tareas y audios pendientes subidos al servidor")
                }
            } else {
                DiagnosticLogger.logError(
                    tag = "TaskSync",
                    description = "Error en sincronización WebDAV (${if (silent) "automática" else "manual"})",
                    throwable = result.exceptionOrNull()
                )
                _uiState.update { it.copy(syncStatus = SyncStatus.ERROR, errorMessage = result.exceptionOrNull()?.message) }
                if (!silent) _events.emit("Error de sincronización: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    fun reuploadMissingAudios() {
        viewModelScope.launch {
            _uiState.update { it.copy(syncStatus = SyncStatus.SYNCING) }
            val result = taskRepository.reuploadMissingAudios()
            if (result.isSuccess) {
                val report = result.getOrThrow()
                _uiState.update {
                    it.copy(
                        syncStatus = if (report.failed == 0) SyncStatus.SAVED else SyncStatus.ERROR
                    )
                }
                val msg = when {
                    report.totalLocal == 0 -> "No hay archivos de audio guardados en la aplicación"
                    report.uploaded == 0 && report.failed == 0 ->
                        "Todos los audios (${report.totalLocal}) ya están en el servidor"
                    report.failed == 0 ->
                        "Se subieron ${report.uploaded} audio(s) faltantes al servidor"
                    else ->
                        "Subidos ${report.uploaded} audio(s); no se pudieron subir ${report.failed}"
                }
                _events.emit(msg)
            } else {
                DiagnosticLogger.logError(
                    tag = "TaskMedia",
                    description = "Fallo al resubir audios pendientes desde listado",
                    throwable = result.exceptionOrNull()
                )
                _uiState.update { it.copy(syncStatus = SyncStatus.ERROR) }
                val detail = result.exceptionOrNull()?.message ?: "Error de conexión"
                _events.emit("Error al resubir audios: $detail")
            }
        }
    }

    private fun triggerDebouncedSave(delayMs: Long = 2000L) {
        _uiState.update { it.copy(syncStatus = SyncStatus.UNSAVED) }
        debouncedSaveJob?.cancel()
        debouncedSaveJob = viewModelScope.launch {
            delay(delayMs)
            val res = taskRepository.saveToWebDav()
            if (res.isSuccess) {
                _uiState.update { it.copy(syncStatus = SyncStatus.SAVED) }
            } else {
                DiagnosticLogger.logWarning(
                    tag = "TaskSync",
                    description = "Error en guardado diferido hacia WebDAV",
                    throwable = res.exceptionOrNull()
                )
                _uiState.update { it.copy(syncStatus = SyncStatus.ERROR) }
            }
        }
    }

    fun archiveCompletedTasks() {
        viewModelScope.launch {
            val result = taskRepository.archiveCompletedTasks()
            if (result.isSuccess) {
                _events.emit("Se archivaron ${result.getOrNull()} tareas en done.txt")
            } else {
                DiagnosticLogger.logError(
                    tag = "TaskArchive",
                    description = "Error al archivar tareas completadas en done.txt",
                    throwable = result.exceptionOrNull()
                )
                _events.emit("Error al archivar: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    fun deleteCompletedTasks() {
        viewModelScope.launch {
            taskRepository.deleteCompletedTasks()
            _events.emit("Tareas completadas eliminadas")
        }
    }

    fun performSearch(
        query: String = _uiState.value.searchQuery,
        selectedProjects: Set<String> = _uiState.value.searchSelectedProjects,
        selectedContexts: Set<String> = _uiState.value.searchSelectedContexts
    ) {
        val result = TaskSearchAndSort.executeGeneralSearch(
            allTasks = _uiState.value.tasks,
            query = query,
            selectedProjects = selectedProjects,
            selectedContexts = selectedContexts
        )
        _uiState.update {
            it.copy(
                searchQuery = query,
                searchSelectedProjects = selectedProjects,
                searchSelectedContexts = selectedContexts,
                searchResults = result.matchingTasks
            )
        }
    }

    fun toggleSearchProjectFilter(projectName: String) {
        val current = _uiState.value.searchSelectedProjects.toMutableSet()
        if (!current.add(projectName)) {
            current.remove(projectName)
        }
        performSearch(selectedProjects = current)
    }

    fun toggleSearchContextFilter(contextName: String) {
        val current = _uiState.value.searchSelectedContexts.toMutableSet()
        if (!current.add(contextName)) {
            current.remove(contextName)
        }
        performSearch(selectedContexts = current)
    }

    fun clearSearchFilters() {
        performSearch(
            query = _uiState.value.searchQuery,
            selectedProjects = emptySet(),
            selectedContexts = emptySet()
        )
    }

    fun refreshMarkdownFiles() {
        fetchMarkdownFiles()
    }

    private fun fetchMarkdownFiles() {
        viewModelScope.launch {
            val result = taskRepository.fetchMarkdownFiles()
            if (result.isSuccess) {
                _uiState.update { it.copy(availableMarkdownFiles = result.getOrDefault(emptyList())) }
            }
        }
    }

    fun createMarkdownFile(rawName: String, onCreated: (String) -> Unit = {}) {
        val cleanedBase = rawName.trim()
            .removeSuffix(".md")
            .replace(Regex("""[^a-zA-Z0-9_\-.]"""), "_")
            .replace(Regex("""_{2,}"""), "_")
            .trim('_', '.')
        if (cleanedBase.isBlank()) return
        val fileName = "$cleanedBase.md"
        viewModelScope.launch {
            val res = taskRepository.saveMarkdownContent(fileName, "# $fileName\n")
            if (res.isSuccess) {
                _uiState.update { current ->
                    val updated = (current.availableMarkdownFiles + fileName).distinct().sorted()
                    current.copy(availableMarkdownFiles = updated)
                }
                fetchMarkdownFiles()
                _events.emit("Archivo $fileName creado y adjuntado")
                onCreated(fileName)
            } else {
                DiagnosticLogger.logError(
                    tag = "TaskMarkdown",
                    description = "Error al crear archivo Markdown en WebDAV",
                    throwable = res.exceptionOrNull()
                )
                val detail = res.exceptionOrNull()?.message ?: "Error de conexión"
                _events.emit("No se pudo crear $fileName: $detail")
            }
        }
    }

    suspend fun deleteMarkdownFileAndUnlink(filename: String): Result<Unit> {
        val cleanName = filename.trim()
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Nombre vacío"))
        val res = taskRepository.deleteMarkdownFile(cleanName)
        if (res.isSuccess) {
            val allTasks = taskRepository.tasksFlow.first()
            var anyTaskUpdated = false
            allTasks.forEach { task ->
                if (task.mdLinks.any { it.equals(cleanName, ignoreCase = true) } ||
                    task.text.contains("[$cleanName]", ignoreCase = true)
                ) {
                    val updatedText = task.text
                        .replace(Regex("""\[${Regex.escape(cleanName)}\]""", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("""\s{2,}"""), " ")
                        .trim()
                    val candidate = task.copy(text = updatedText)
                    val serialized = TodoTxtParser.stringify(candidate)
                    val reparsed = TodoTxtParser.parse(serialized, id = task.id, sortOrder = task.sortOrder)
                    taskRepository.updateTask(reparsed ?: candidate)
                    anyTaskUpdated = true
                }
            }
            if (anyTaskUpdated) {
                saveToWebDavNow()
            }
            _uiState.update { current ->
                current.copy(
                    availableMarkdownFiles = current.availableMarkdownFiles.filterNot {
                        it.equals(cleanName, ignoreCase = true)
                    }
                )
            }
            fetchMarkdownFiles()
            _events.emit("Archivo $cleanName eliminado")
        } else {
            DiagnosticLogger.logError(
                tag = "TaskMarkdown",
                description = "Error al eliminar archivo Markdown '$cleanName'",
                throwable = res.exceptionOrNull()
            )
            _events.emit("No se pudo eliminar $cleanName: ${res.exceptionOrNull()?.message ?: "Error"}")
        }
        return res
    }

    suspend fun findOrphanMarkdownFiles(): Result<List<String>> {
        val remoteRes = taskRepository.fetchMarkdownFiles()
        if (remoteRes.isFailure) {
            return Result.failure(remoteRes.exceptionOrNull() ?: Exception("No se pudieron listar archivos .md"))
        }
        val remoteFiles = remoteRes.getOrDefault(emptyList())
        _uiState.update { it.copy(availableMarkdownFiles = remoteFiles) }
        val allTasks = taskRepository.tasksFlow.first()
        val orphans = MarkdownFileCleaner.findOrphanMarkdownFiles(remoteFiles, allTasks)
        return Result.success(orphans)
    }

    suspend fun deleteOrphanMarkdownFiles(orphans: List<String>): Result<Int> {
        if (orphans.isEmpty()) return Result.success(0)
        var deletedCount = 0
        var lastError: Throwable? = null
        orphans.forEach { filename ->
            val res = taskRepository.deleteMarkdownFile(filename)
            if (res.isSuccess) {
                deletedCount++
            } else {
                lastError = res.exceptionOrNull()
            }
        }
        val currentRemote = taskRepository.fetchMarkdownFiles()
        if (currentRemote.isSuccess) {
            _uiState.update { it.copy(availableMarkdownFiles = currentRemote.getOrDefault(emptyList())) }
        } else {
            val lowerOrphans = orphans.map { it.lowercase(Locale.ROOT) }.toSet()
            _uiState.update { current ->
                current.copy(
                    availableMarkdownFiles = current.availableMarkdownFiles.filterNot {
                        it.lowercase(Locale.ROOT) in lowerOrphans
                    }
                )
            }
        }
        return if (deletedCount == 0 && lastError != null) {
            _events.emit("Error al limpiar markdowns huérfanos: ${lastError?.message}")
            Result.failure(lastError!!)
        } else {
            val msg = if (lastError == null) {
                if (deletedCount == 1) "Se eliminó 1 markdown huérfano"
                else "Se eliminaron $deletedCount markdowns huérfanos"
            } else {
                "Eliminados $deletedCount de ${orphans.size} markdowns huérfanos"
            }
            _events.emit(msg)
            Result.success(deletedCount)
        }
    }

    fun navigateToLinkedTask(target: TaskItem) {
        val allTasks = _uiState.value.tasks
        val targetToFocus = if (target.isSubtask && !target.parentKey.isNullOrBlank()) {
            val pKey = target.parentKey
            allTasks.firstOrNull { candidate ->
                !candidate.isSubtask && when {
                    pKey.startsWith("+") -> candidate.projects.contains(pKey.substring(1))
                    pKey.startsWith("@") -> candidate.contexts.contains(pKey.substring(1))
                    else -> false
                }
            }
        } else {
            target
        }
        if (targetToFocus != null) {
            _uiState.update {
                it.copy(
                    currentFilter = FilterType.All,
                    activeSubtaskParent = targetToFocus,
                    isQuickAddVisible = false,
                    sectionSearchQuery = "",
                    subtaskSearchQuery = ""
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    currentFilter = FilterType.All,
                    activeSubtaskParent = null,
                    isQuickAddVisible = false,
                    sectionSearchQuery = "",
                    subtaskSearchQuery = ""
                )
            }
        }
    }

    fun toggleShowImages() {
        viewModelScope.launch {
            val currentConfig = settingsRepository.configFlow.first()
            val newShowImages = !currentConfig.showImages
            settingsRepository.updateDisplayOptions(newShowImages, currentConfig.showFavicons)
            _events.emit(if (newShowImages) "Imágenes activadas" else "Imágenes ocultas")
        }
    }

    fun toggleShowFavicons() {
        viewModelScope.launch {
            val currentConfig = settingsRepository.configFlow.first()
            val newShowFavicons = !currentConfig.showFavicons
            settingsRepository.updateDisplayOptions(currentConfig.showImages, newShowFavicons)
            _events.emit(if (newShowFavicons) "Favicons activados" else "Favicons ocultos")
        }
    }

    fun toggleShowPinActions() {
        viewModelScope.launch {
            val next = !_uiState.value.showPinActions
            settingsRepository.setShowPinActions(next)
            _events.emit(
                if (next) "Modo anclar activado en Proyectos y Contextos"
                else "Iconos de anclar ocultos"
            )
        }
    }

    fun increaseFontScale() {
        viewModelScope.launch {
            val current = _uiState.value.fontScale
            val next = (((current + 0.1f) * 10f).let { kotlin.math.round(it) } / 10f).coerceIn(0.75f, 1.55f)
            settingsRepository.setFontScale(next)
        }
    }

    fun decreaseFontScale() {
        viewModelScope.launch {
            val current = _uiState.value.fontScale
            val next = (((current - 0.1f) * 10f).let { kotlin.math.round(it) } / 10f).coerceIn(0.75f, 1.55f)
            settingsRepository.setFontScale(next)
        }
    }

    fun togglePinTag(tag: String) {
        viewModelScope.launch {
            settingsRepository.togglePinnedTag(tag)
        }
    }

    fun selectTaskList(listId: String) {
        viewModelScope.launch {
            val targetName = _uiState.value.availableLists.find { it.id == listId }?.name ?: "Lista"
            _uiState.update { it.copy(activeSubtaskParent = null, syncStatus = SyncStatus.SYNCING) }
            debouncedSaveJob?.cancel()
            val result = taskRepository.switchTaskList(listId)
            fetchMarkdownFiles()
            if (result.isSuccess) {
                _uiState.update { it.copy(syncStatus = SyncStatus.SAVED) }
                _events.emit("Lista cambiada a: $targetName")
            } else {
                DiagnosticLogger.logWarning(
                    tag = "TaskLists",
                    description = "Fallo al sincronizar al cambiar a la lista '$targetName'",
                    throwable = result.exceptionOrNull()
                )
                _uiState.update { it.copy(syncStatus = SyncStatus.ERROR) }
                _events.emit("Lista \"$targetName\" cargada (sin conexión WebDAV)")
            }
        }
    }

    fun getSubtasksForTask(parent: TaskItem, allTasks: List<TaskItem>): List<TaskItem> {
        val parentProjects = parent.projects
        val parentContexts = parent.contexts
        return allTasks.filter { sub ->
            if (!sub.isSubtask || sub.parentKey == null) return@filter false
            val pKey = sub.parentKey
            if (pKey.startsWith("+")) {
                val proj = pKey.substring(1)
                parentProjects.contains(proj)
            } else if (pKey.startsWith("@")) {
                val ctx = pKey.substring(1)
                parentContexts.contains(ctx)
            } else false
        }.sortedWith(TaskOrdering.PriorityAndManualOrderComparator)
    }

    fun getSttModelManager(): SttModelManager = sttModelManager

    fun getLocalSttModels(): List<SttModelInfo> = sttModelManager.listLocalModels()

    fun getWebDavConfigSnapshot(): WebDavConfig = latestWebDavConfig

    fun updateTranscriptionPreferences(updated: TranscriptionPreferences) {
        viewModelScope.launch {
            settingsRepository.updateTranscriptionPreferences(updated)
        }
    }

    fun getUntranscribedAudioRefs(): List<String> {
        val seen = linkedSetOf<String>()
        _uiState.value.tasks.forEach { task ->
            TaskRepositoryImpl.extractAudioRefs(task.text).forEach { ref ->
                if (TranscriptionEngine.readExistingTranscript(context, ref) == null) {
                    seen.add(ref)
                }
            }
        }
        return seen.toList()
    }

    fun startAudioTranscription(
        audioRef: String,
        model: SttModelInfo,
        preferences: TranscriptionPreferences
    ) {
        viewModelScope.launch {
            settingsRepository.updateTranscriptionPreferences(preferences)
            val cfg = settingsRepository.configFlow.first()
            latestWebDavConfig = cfg
            val previousTranscript = TranscriptionEngine.readExistingTranscript(context, audioRef)?.second
            val res = transcriptionEngine.transcribeAudio(
                audioRef = audioRef,
                model = model,
                prefs = preferences,
                webDavConfig = cfg
            )
            if (res.isSuccess) {
                val txtFile = res.getOrThrow()
                val newTranscript = runCatching { txtFile.readText(Charsets.UTF_8).trim() }
                    .getOrNull()
                    .orEmpty()
                if (newTranscript.isNotBlank()) {
                    applyTranscriptToMatchingTasks(
                        audioRef = audioRef,
                        transcript = newTranscript,
                        previousTranscript = previousTranscript
                    )
                }
            } else {
                DiagnosticLogger.logError(
                    tag = "SttTranscription",
                    description = "Error al transcribir audio con modelo '${model.name}'",
                    throwable = res.exceptionOrNull()
                )
            }
        }
    }

    fun startBatchAudioTranscription(
        audioRefs: List<String>,
        model: SttModelInfo,
        preferences: TranscriptionPreferences
    ) {
        val pendingRefs = audioRefs.distinct().filter { ref ->
            TranscriptionEngine.readExistingTranscript(context, ref) == null &&
                _uiState.value.activeTranscriptions[ref]?.isRunning != true
        }
        if (pendingRefs.isEmpty()) {
            viewModelScope.launch {
                _events.emit("Todos los audios ya tienen transcripción")
            }
            return
        }
        viewModelScope.launch {
            settingsRepository.updateTranscriptionPreferences(preferences)
            val cfg = settingsRepository.configFlow.first()
            latestWebDavConfig = cfg
            var successCount = 0
            var failCount = 0
            var anyUpdated = false

            pendingRefs.forEach { audioRef ->
                val res = transcriptionEngine.transcribeAudio(
                    audioRef = audioRef,
                    model = model,
                    prefs = preferences,
                    webDavConfig = cfg
                )
                if (res.isSuccess) {
                    successCount++
                    val txtFile = res.getOrThrow()
                    val newTranscript = runCatching { txtFile.readText(Charsets.UTF_8).trim() }
                        .getOrNull()
                        .orEmpty()
                    if (newTranscript.isNotBlank()) {
                        val updated = applyTranscriptToMatchingTasks(
                            audioRef = audioRef,
                            transcript = newTranscript,
                            previousTranscript = null,
                            saveImmediately = false
                        )
                        if (updated) anyUpdated = true
                    }
                } else {
                    failCount++
                    DiagnosticLogger.logError(
                        tag = "SttTranscription",
                        description = "Error en transcripción en lote de '$audioRef'",
                        throwable = res.exceptionOrNull()
                    )
                }
            }

            if (anyUpdated) {
                saveToWebDavNow()
            }

            val summary = if (failCount == 0) {
                "Transcripción completada: $successCount audio(s)"
            } else {
                "Transcritos $successCount de ${pendingRefs.size} audio(s) ($failCount con error)"
            }
            _events.emit(summary)
        }
    }

    private suspend fun applyTranscriptToMatchingTasks(
        audioRef: String,
        transcript: String,
        previousTranscript: String?,
        saveImmediately: Boolean = true
    ): Boolean {
        val targetFileName = audioRef.substringAfterLast('/').trim()
        val allTasks = taskRepository.tasksFlow.first()
        var anyUpdated = false
        allTasks.forEach { task ->
            val taskAudioRefs = TaskRepositoryImpl.extractAudioRefs(task.text)
            val matchesAudio = taskAudioRefs.any { ref ->
                ref.equals(audioRef, ignoreCase = true) ||
                    (targetFileName.isNotEmpty() && ref.substringAfterLast('/').trim() == targetFileName)
            }
            if (matchesAudio) {
                val updatedText = TranscriptionEngine.applyTranscriptToTaskText(
                    taskText = task.text,
                    transcript = transcript,
                    previousTranscript = previousTranscript
                )
                if (updatedText != task.text) {
                    val candidate = task.copy(text = updatedText)
                    val serialized = TodoTxtParser.stringify(candidate)
                    val reparsed = TodoTxtParser.parse(serialized, id = task.id, sortOrder = task.sortOrder)
                    taskRepository.updateTask(reparsed ?: candidate)
                    anyUpdated = true
                }
            }
        }
        if (anyUpdated && saveImmediately) {
            saveToWebDavNow()
        }
        return anyUpdated
    }

    companion object {
        fun provideFactory(
            context: Context,
            taskRepository: TaskRepository,
            settingsRepository: SettingsRepository,
            linkMetadataExtractor: LinkMetadataExtractor,
            sttModelManager: SttModelManager,
            transcriptionEngine: TranscriptionEngine
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TaskViewModel(
                    context = context,
                    taskRepository = taskRepository,
                    settingsRepository = settingsRepository,
                    linkMetadataExtractor = linkMetadataExtractor,
                    sttModelManager = sttModelManager,
                    transcriptionEngine = transcriptionEngine
                ) as T
            }
        }
    }
}
