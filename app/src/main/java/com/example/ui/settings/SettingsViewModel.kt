package com.example.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.NotificationSettings
import com.example.data.model.TaskListProfile
import com.example.data.model.WebDavConfig
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TaskRepository
import com.example.logging.DiagnosticLogger
import com.example.notification.NotificationHelper
import com.example.notification.NotificationScheduler
import com.example.notification.ReminderDisplayData
import com.example.notification.ReminderDisplayFormatter
import com.example.stt.SttModelManager
import com.example.stt.TranscriptionPreferences
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val config: WebDavConfig = WebDavConfig(),
    val mainListName: String = "Principal",
    val extraLists: List<TaskListProfile> = emptyList(),
    val activeListId: String = TaskListProfile.DEFAULT_LIST_ID,
    val currentTheme: String = "light",
    val notificationSettings: NotificationSettings = NotificationSettings(),
    val transcriptionPreferences: TranscriptionPreferences = TranscriptionPreferences(),
    val openOnDashboard: Boolean = false,
    val diagnosticLogsEnabled: Boolean = false,
    val diagnosticLogSizeBytes: Long = 0L,
    val isTesting: Boolean = false,
    val isReuploadingAudios: Boolean = false,
    val testSuccess: Boolean? = null,
    val connectionDiagnosticHint: String? = null,
    val suggestedServerUrl: String? = null,
    val suggestedDoneUrl: String? = null,
    val suggestedUseProxy: Boolean? = null,
    val lastSyncFormatted: String = ""
) {
    val allLists: List<TaskListProfile>
        get() = listOf(
            TaskListProfile(
                id = TaskListProfile.DEFAULT_LIST_ID,
                name = mainListName,
                serverUrl = config.serverUrl,
                doneUrl = config.doneUrl,
                useSameServerAuth = true,
                username = config.username,
                password = config.password,
                useProxy = config.useProxy,
                proxyUrl = config.proxyUrl
            )
        ) + extraLists
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val taskRepository: TaskRepository,
    val sttModelManager: SttModelManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            settingsRepository.mainConfigFlow.collect { cfg ->
                _uiState.update { it.copy(config = cfg) }
            }
        }
        viewModelScope.launch {
            settingsRepository.mainListNameFlow.collect { name ->
                _uiState.update { it.copy(mainListName = name) }
            }
        }
        viewModelScope.launch {
            settingsRepository.extraListsFlow.collect { lists ->
                _uiState.update { it.copy(extraLists = lists) }
            }
        }
        viewModelScope.launch {
            settingsRepository.activeListIdFlow.collect { activeId ->
                _uiState.update { it.copy(activeListId = activeId) }
            }
        }
        viewModelScope.launch {
            settingsRepository.themeFlow.collect { th ->
                _uiState.update { it.copy(currentTheme = th) }
            }
        }
        viewModelScope.launch {
            settingsRepository.notificationSettingsFlow.collect { notif ->
                _uiState.update { it.copy(notificationSettings = notif) }
            }
        }
        viewModelScope.launch {
            settingsRepository.openOnDashboardFlow.collect { enabled ->
                _uiState.update { it.copy(openOnDashboard = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.transcriptionPreferencesFlow.collect { prefs ->
                _uiState.update { it.copy(transcriptionPreferences = prefs) }
            }
        }
        viewModelScope.launch {
            settingsRepository.diagnosticLogsEnabledFlow.collect { enabled ->
                _uiState.update {
                    it.copy(
                        diagnosticLogsEnabled = enabled,
                        diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()
                    )
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.lastSyncFlow.collect { ts ->
                val str = if (ts > 0L) {
                    java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(ts))
                } else "Nunca"
                _uiState.update { it.copy(lastSyncFormatted = str) }
            }
        }
    }

    fun updateConfig(updated: WebDavConfig) {
        viewModelScope.launch {
            settingsRepository.updateConfig(updated)
            _events.emit("Configuración guardada")
        }
    }

    fun updateNotificationSettings(context: Context, updated: NotificationSettings) {
        viewModelScope.launch {
            settingsRepository.updateNotificationSettings(updated)
            val currentTasks = taskRepository.tasksFlow.first()
            NotificationScheduler.scheduleAlarmsForTasks(context, currentTasks, updated)
            _events.emit("Recordatorios y notificaciones actualizados")
        }
    }

    fun testNotification(context: Context) {
        viewModelScope.launch {
            val sampleTask = taskRepository.tasksFlow.first().firstOrNull { !it.isCompleted }
            val display = if (sampleTask != null) {
                ReminderDisplayFormatter.formatTask(sampleTask)
            } else {
                ReminderDisplayData(
                    listTitle = "Recordatorios",
                    taskTitle = "Revisar recordatorios pendientes de hoy",
                    subtitle = "Vista desplegable de recordatorio",
                    dateTimeLabel = "Mañana, 09:00",
                    priority = "B"
                )
            }
            NotificationHelper.showTaskNotification(
                context = context,
                notificationId = 9999,
                title = display.listTitle,
                content = display.taskTitle,
                taskId = sampleTask?.id ?: 0L,
                displayData = display
            )
            _events.emit("Notificación de prueba enviada (despliega la barra para verla)")
        }
    }

    fun setTheme(theme: String) {
        viewModelScope.launch {
            settingsRepository.setTheme(theme)
        }
    }

    fun setOpenOnDashboard(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setOpenOnDashboard(enabled)
        }
    }

    fun setDiagnosticLogsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDiagnosticLogsEnabled(enabled)
            _uiState.update {
                it.copy(
                    diagnosticLogsEnabled = enabled,
                    diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()
                )
            }
            _events.emit(
                if (enabled) "Registro de diagnóstico habilitado"
                else "Registro de diagnóstico deshabilitado"
            )
        }
    }

    fun refreshDiagnosticLogSize() {
        _uiState.update { it.copy(diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()) }
    }

    fun copyDiagnosticLogs(context: Context) {
        viewModelScope.launch {
            val content = DiagnosticLogger.readLogs()
            _uiState.update { it.copy(diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()) }
            if (content.isBlank()) {
                _events.emit("No hay logs registrados para copiar")
            } else {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("wdtask_diagnostic_logs", content))
                _events.emit("Logs copiados al portapapeles")
            }
        }
    }

    fun clearDiagnosticLogs() {
        viewModelScope.launch {
            DiagnosticLogger.clearLogs()
            _uiState.update { it.copy(diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()) }
            _events.emit("Logs de diagnóstico borrados")
        }
    }

    fun testConnectionAndSync(config: WebDavConfig, mainListName: String = _uiState.value.mainListName) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTesting = true,
                    testSuccess = null,
                    connectionDiagnosticHint = null,
                    suggestedServerUrl = null,
                    suggestedDoneUrl = null,
                    suggestedUseProxy = null
                )
            }
            DiagnosticLogger.logInfo(
                tag = "SettingsSync",
                description = "Probando conexión WebDAV url=${config.serverUrl.trim()} useProxy=${config.useProxy} proxyUrl=${if (config.useProxy) config.proxyUrl.trim() else "-"} hasUser=${config.username.isNotBlank()}"
            )
            settingsRepository.setMainListName(mainListName)
            settingsRepository.updateConfig(config)
            val initialRes = if (_uiState.value.activeListId != TaskListProfile.DEFAULT_LIST_ID) {
                taskRepository.switchTaskList(TaskListProfile.DEFAULT_LIST_ID)
            } else {
                taskRepository.syncWithWebDav()
            }
            if (initialRes.isSuccess) {
                _uiState.update {
                    it.copy(
                        isTesting = false,
                        testSuccess = true,
                        connectionDiagnosticHint = null,
                        suggestedServerUrl = null,
                        suggestedDoneUrl = null,
                        suggestedUseProxy = null,
                        diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()
                    )
                }
                _events.emit("Conexión exitosa y tareas sincronizadas")
                return@launch
            }

            var effectiveErr = initialRes.exceptionOrNull()
            var hintMessage: String? = null
            var suggestedTodo: String? = null
            var suggestedDone: String? = null
            var suggestedProxy: Boolean? = null

            if (effectiveErr is com.example.data.remote.HttpStatusException && effectiveErr.code == 404) {
                val diag = taskRepository.diagnoseWebDav404(config)
                val workingProxy = diag.workingProxyConfig
                if (workingProxy != null) {
                    settingsRepository.updateConfig(workingProxy)
                    val proxyRetry = taskRepository.syncWithWebDav()
                    if (proxyRetry.isSuccess) {
                        _uiState.update {
                            it.copy(
                                isTesting = false,
                                testSuccess = true,
                                connectionDiagnosticHint = "Conectado activando automáticamente el Proxy (${workingProxy.proxyUrl}).",
                                suggestedServerUrl = null,
                                suggestedDoneUrl = null,
                                suggestedUseProxy = null,
                                diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()
                            )
                        }
                        _events.emit("Conexión exitosa vía Proxy (${workingProxy.proxyUrl}) y tareas sincronizadas")
                        return@launch
                    } else {
                        effectiveErr = proxyRetry.exceptionOrNull() ?: effectiveErr
                    }
                }
                hintMessage = diag.summaryMessage
                suggestedTodo = diag.suggestedTodoUrl
                suggestedDone = diag.suggestedDoneUrl
                suggestedProxy = diag.suggestedUseProxy
            }

            val detail = when (effectiveErr) {
                is com.example.data.remote.HttpStatusException -> when (effectiveErr.code) {
                    401 -> "Usuario o contraseña incorrectos (HTTP 401)"
                    403 -> "Acceso denegado (HTTP 403). Revisa permisos y credenciales"
                    404 -> "Ruta no encontrada en el servidor (HTTP 404). Revisa la URL/puerto WebDAV"
                    else -> effectiveErr.message ?: "Error HTTP ${effectiveErr.code}"
                }
                else -> effectiveErr?.message ?: "No se pudo conectar"
            }
            DiagnosticLogger.logWarning(
                tag = "SettingsSync",
                description = "Fallo al probar conexión WebDAV: $detail",
                throwable = effectiveErr
            )
            _uiState.update {
                it.copy(
                    isTesting = false,
                    testSuccess = false,
                    connectionDiagnosticHint = hintMessage ?: detail,
                    suggestedServerUrl = suggestedTodo,
                    suggestedDoneUrl = suggestedDone,
                    suggestedUseProxy = suggestedProxy,
                    diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()
                )
            }
            _events.emit("Error de conexión: $detail")
        }
    }

    fun applySuggestedServerAndConnect(currentConfig: WebDavConfig, mainListName: String) {
        val state = _uiState.value
        val newServerUrl = state.suggestedServerUrl ?: currentConfig.serverUrl
        val newDoneUrl = state.suggestedDoneUrl ?: currentConfig.doneUrl
        val newUseProxy = state.suggestedUseProxy ?: currentConfig.useProxy
        val updated = currentConfig.copy(
            serverUrl = newServerUrl,
            doneUrl = newDoneUrl,
            useProxy = newUseProxy
        )
        testConnectionAndSync(updated, mainListName)
    }

    fun reuploadMissingAudios() {
        viewModelScope.launch {
            _uiState.update { it.copy(isReuploadingAudios = true) }
            val result = taskRepository.reuploadMissingAudios()
            _uiState.update { it.copy(isReuploadingAudios = false) }
            if (result.isSuccess) {
                val report = result.getOrThrow()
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
                    tag = "SettingsAudio",
                    description = "Error al resubir audios faltantes al servidor",
                    throwable = result.exceptionOrNull()
                )
                _uiState.update { it.copy(diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()) }
                _events.emit("Error al resubir audios: ${result.exceptionOrNull()?.message ?: "Error de conexión"}")
            }
        }
    }

    fun addOrUpdateExtraList(profile: TaskListProfile) {
        viewModelScope.launch {
            val current = _uiState.value.extraLists.toMutableList()
            val idx = current.indexOfFirst { it.id == profile.id }
            val wasEditingActive = _uiState.value.activeListId == profile.id
            if (idx >= 0) {
                current[idx] = profile
            } else {
                current.add(profile)
            }
            settingsRepository.saveExtraLists(current)
            if (wasEditingActive) {
                taskRepository.syncWithWebDav()
            }
            _events.emit("Lista \"${profile.name}\" guardada")
        }
    }

    fun deleteExtraList(listId: String) {
        viewModelScope.launch {
            val wasActive = _uiState.value.activeListId == listId
            if (wasActive) {
                taskRepository.switchTaskList(TaskListProfile.DEFAULT_LIST_ID)
            }
            val updated = _uiState.value.extraLists.filterNot { it.id == listId }
            settingsRepository.saveExtraLists(updated)
            _events.emit("Lista eliminada")
        }
    }

    fun selectActiveList(listId: String) {
        viewModelScope.launch {
            val targetName = _uiState.value.allLists.find { it.id == listId }?.name ?: "Lista"
            _uiState.update { it.copy(isTesting = true) }
            val res = taskRepository.switchTaskList(listId)
            _uiState.update { it.copy(isTesting = false) }
            if (res.isSuccess) {
                _events.emit("Cambiado a lista: $targetName")
            } else {
                DiagnosticLogger.logWarning(
                    tag = "SettingsLists",
                    description = "Cambio a lista '$targetName' sin conexión WebDAV",
                    throwable = res.exceptionOrNull()
                )
                _uiState.update { it.copy(diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()) }
                _events.emit("Lista \"$targetName\" activada (sin sincronizar: ${res.exceptionOrNull()?.message})")
            }
        }
    }

    fun selectSttModel(modelId: String) {
        viewModelScope.launch {
            val current = _uiState.value.transcriptionPreferences
            settingsRepository.updateTranscriptionPreferences(current.copy(selectedModelId = modelId))
            _events.emit("Modelo STT seleccionado")
        }
    }

    fun exportParametersJson(onResult: (String) -> Unit) {
        viewModelScope.launch {
            val json = settingsRepository.exportParametersJson()
            onResult(json)
            _events.emit("Parámetros exportados a JSON y copiados al portapapeles")
        }
    }

    fun importParametersJson(rawJson: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = settingsRepository.importParametersJson(rawJson)
            onResult(res)
            if (res.isSuccess) {
                _uiState.update { it.copy(diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()) }
                _events.emit("Parámetros importados y aplicados correctamente")
            } else {
                DiagnosticLogger.logWarning(
                    tag = "SettingsJson",
                    description = "Validación de importación JSON fallida: ${res.exceptionOrNull()?.message ?: "estructura inválida"}"
                )
                _uiState.update { it.copy(diagnosticLogSizeBytes = DiagnosticLogger.getLogSizeBytes()) }
            }
        }
    }

    companion object {
        fun provideFactory(
            settingsRepository: SettingsRepository,
            taskRepository: TaskRepository,
            sttModelManager: SttModelManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(settingsRepository, taskRepository, sttModelManager) as T
            }
        }
    }
}
