package com.example.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.NotificationSettings
import com.example.data.model.TaskListProfile
import com.example.data.model.WebDavConfig
import com.example.data.remote.WebDavClient
import com.example.ui.tasks.components.SttModelManagerDialog
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var mainListName by remember(uiState.mainListName) { mutableStateOf(uiState.mainListName) }
    var serverUrl by remember(uiState.config.serverUrl) { mutableStateOf(uiState.config.serverUrl) }
    var doneUrl by remember(uiState.config.doneUrl) { mutableStateOf(uiState.config.doneUrl) }
    var doneManuallyEdited by remember(uiState.config.serverUrl, uiState.config.doneUrl) {
        val defaultDerived = WebDavClient.resolveSiblingFileUrl(uiState.config.serverUrl, "done.txt")
        mutableStateOf(
            uiState.config.doneUrl.isNotBlank() &&
                defaultDerived.isNotBlank() &&
                uiState.config.doneUrl.trimEnd('/') != defaultDerived.trimEnd('/')
        )
    }
    var proxyUrl by remember(uiState.config.proxyUrl) { mutableStateOf(uiState.config.proxyUrl) }
    var useProxy by remember(uiState.config.useProxy) { mutableStateOf(uiState.config.useProxy) }
    var username by remember(uiState.config.username) { mutableStateOf(uiState.config.username) }
    var password by remember(uiState.config.password) { mutableStateOf(uiState.config.password) }
    var passwordVisible by remember { mutableStateOf(false) }
    var showImages by remember(uiState.config.showImages) { mutableStateOf(uiState.config.showImages) }
    var showFavicons by remember(uiState.config.showFavicons) { mutableStateOf(uiState.config.showFavicons) }
    var audioTranscriptionUrl by remember(uiState.config.audioTranscriptionUrl) {
        mutableStateOf(uiState.config.audioTranscriptionUrl)
    }
    var sttWhisperWebDavUrl by remember(uiState.config.sttWhisperWebDavUrl) {
        mutableStateOf(uiState.config.sttWhisperWebDavUrl)
    }
    var sttOnnxWebDavUrl by remember(uiState.config.sttOnnxWebDavUrl) {
        mutableStateOf(uiState.config.sttOnnxWebDavUrl)
    }

    var showAddListDialog by remember { mutableStateOf(false) }
    var listToEdit by remember { mutableStateOf<TaskListProfile?>(null) }
    var showSttModelManagerDialog by remember { mutableStateOf(false) }
    var exportedJsonPreview by remember { mutableStateOf<String?>(null) }
    var showImportJsonDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }
    var importJsonError by remember { mutableStateOf<String?>(null) }
    var showClearLogsConfirmDialog by remember { mutableStateOf(false) }

    fun buildCurrentConfig(): WebDavConfig = WebDavConfig(
        serverUrl = serverUrl.trim(),
        doneUrl = doneUrl.trim(),
        proxyUrl = proxyUrl.trim(),
        useProxy = useProxy,
        username = username.trim(),
        password = password,
        showImages = showImages,
        showFavicons = showFavicons,
        audioTranscriptionUrl = audioTranscriptionUrl.trim()
            .ifBlank { "http://192.168.1.116:8439/" },
        sttWhisperWebDavUrl = sttWhisperWebDavUrl.trim()
            .ifBlank { WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL },
        sttOnnxWebDavUrl = sttOnnxWebDavUrl.trim()
    )

    val saveJsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val content = exportedJsonPreview ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("No se pudo abrir el archivo de destino")
            }.onSuccess {
                Toast.makeText(context, "Archivo .json guardado correctamente", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "No se pudo guardar el archivo .json: ${err.message ?: "error"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Notification states
    var notifEnabled by remember(uiState.notificationSettings.enabled) {
        mutableStateOf(uiState.notificationSettings.enabled)
    }
    var notifOnStart by remember(uiState.notificationSettings.notifyOnStart) {
        mutableStateOf(uiState.notificationSettings.notifyOnStart)
    }
    var notifOnDue by remember(uiState.notificationSettings.notifyOnDue) {
        mutableStateOf(uiState.notificationSettings.notifyOnDue)
    }
    var reminderDaysBefore by remember(uiState.notificationSettings.reminderDaysBefore) {
        mutableIntStateOf(uiState.notificationSettings.reminderDaysBefore)
    }
    var defaultReminderTime by remember(uiState.notificationSettings.defaultReminderTime) {
        mutableStateOf(uiState.notificationSettings.defaultReminderTime)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshDiagnosticLogSize()
        viewModel.events.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Ajustes y Servidor", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Startup Screen Section
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Dashboard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Pantalla de inicio",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                "Abrir desde el Panel de Control",
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Al iniciar la aplicación se mostrará primero el Panel de Control. Pulsa atrás o elige una opción para ir a tus tareas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.openOnDashboard,
                            onCheckedChange = { viewModel.setOpenOnDashboard(it) }
                        )
                    }
                }
            }

            // Notifications & Reminders Section
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Notificaciones del Sistema",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Switch(
                            checked = notifEnabled,
                            onCheckedChange = { notifEnabled = it }
                        )
                    }

                    if (notifEnabled) {
                        Spacer(modifier = Modifier.height(12.dp))

                        // Notificar inicio de tarea
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Aviso de inicio de tarea", fontWeight = FontWeight.Medium)
                                Text(
                                    "Notifica a la hora indicada con start:HH:MM",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = notifOnStart,
                                onCheckedChange = { notifOnStart = it }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Notificar fecha de vencimiento y hora
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Aviso de fecha y hora de vencimiento", fontWeight = FontWeight.Medium)
                                Text(
                                    "Notifica el día due:YYYY-MM-DD a su hora (end:HH:MM)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = notifOnDue,
                                onCheckedChange = { notifOnDue = it }
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                        // Antelación del recordatorio en días
                        Text(
                            "Recordatorio anticipado (días antes)",
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Recibe un aviso previo antes de la fecha límite:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0 to "Mismo día", 1 to "1 día", 2 to "2 días", 3 to "3 días").forEach { (days, label) ->
                                FilterChip(
                                    selected = reminderDaysBefore == days,
                                    onClick = { reminderDaysBefore = days },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Hora por defecto
                        OutlinedTextField(
                            value = defaultReminderTime,
                            onValueChange = { defaultReminderTime = it },
                            label = { Text("Hora del recordatorio (HH:MM)") },
                            placeholder = { Text("09:00") },
                            leadingIcon = { Icon(Icons.Default.AccessTime, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.testNotification(context)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Probar aviso")
                            }

                            Button(
                                onClick = {
                                    val updatedNotifs = NotificationSettings(
                                        enabled = notifEnabled,
                                        notifyOnStart = notifOnStart,
                                        notifyOnDue = notifOnDue,
                                        reminderDaysBefore = reminderDaysBefore,
                                        defaultReminderTime = defaultReminderTime.trim().ifEmpty { "09:00" }
                                    )
                                    viewModel.updateNotificationSettings(context, updatedNotifs)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Guardar aviso")
                            }
                        }
                    }
                }
            }

            // WebDAV Server Section
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Servidor WebDAV Principal", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = mainListName,
                        onValueChange = { mainListName = it },
                        label = { Text("Nombre de la lista principal") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { newUrl ->
                            serverUrl = newUrl
                            if (!doneManuallyEdited) {
                                val resolvedDone = WebDavClient.resolveSiblingFileUrl(newUrl, "done.txt")
                                if (resolvedDone.isNotBlank()) {
                                    doneUrl = resolvedDone
                                }
                            }
                        },
                        label = { Text("URL de todo.txt") },
                        supportingText = {
                            Text("Si es la primera conexión y no existe todo.txt, se creará automáticamente.")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = doneUrl,
                        onValueChange = {
                            doneUrl = it
                            doneManuallyEdited = true
                        },
                        label = { Text("URL de done.txt") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Usuario WebDAV") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña WebDAV") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (passwordVisible) "Ocultar contraseña" else "Mostrar contraseña"
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            viewModel.testConnectionAndSync(buildCurrentConfig(), mainListName)
                        },
                        enabled = !uiState.isTesting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("server_connect_button"),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        if (uiState.isTesting) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Conectando...")
                        } else {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Guardar y Conectar")
                        }
                    }

                    uiState.connectionDiagnosticHint?.let { hint ->
                        Spacer(modifier = Modifier.height(10.dp))
                        val isSuccessHint = uiState.testSuccess == true
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSuccessHint) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("webdav_diagnostic_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (isSuccessHint) Icons.Default.CheckCircle else Icons.Default.BugReport,
                                        contentDescription = null,
                                        tint = if (isSuccessHint) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isSuccessHint) "Conexión verificada" else "Diagnóstico de conexión",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSuccessHint) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        }
                                    )
                                }
                                Text(
                                    text = hint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSuccessHint) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    }
                                )
                                uiState.suggestedServerUrl?.let { suggestedUrl ->
                                    Button(
                                        onClick = {
                                            viewModel.applySuggestedServerAndConnect(buildCurrentConfig(), mainListName)
                                        },
                                        enabled = !uiState.isTesting,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("apply_suggested_url_button")
                                    ) {
                                        Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Usar $suggestedUrl",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Proxy Server Section (:94)
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Router, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Proxy de Red (:94)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                        Switch(
                            checked = useProxy,
                            onCheckedChange = { useProxy = it }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = proxyUrl,
                        onValueChange = { proxyUrl = it },
                        label = { Text("URL del Proxy") },
                        placeholder = { Text("http://192.168.1.116:94") },
                        enabled = useProxy,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Reupload missing audios section (above Audio Transcription)
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Resubir audios",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Comprueba todos los audios guardados en la aplicación y sube al servidor WebDAV los que falten.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.reuploadMissingAudios() },
                        enabled = !uiState.isReuploadingAudios,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (uiState.isReuploadingAudios) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Subiendo audios…")
                        } else {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Resubir audios")
                        }
                    }
                }
            }

            // Audio Transcription URL Section
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Transcripción audios",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = audioTranscriptionUrl,
                        onValueChange = { audioTranscriptionUrl = it },
                        label = { Text("URL de Transcripción audios") },
                        placeholder = { Text("http://192.168.1.116:8439/") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val rawUrl = audioTranscriptionUrl.trim().ifBlank { "http://192.168.1.116:8439/" }
                                val targetUrl = if (rawUrl.startsWith("http://", ignoreCase = true) ||
                                    rawUrl.startsWith("https://", ignoreCase = true)
                                ) {
                                    rawUrl
                                } else {
                                    "http://$rawUrl"
                                }
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }.onFailure {
                                    Toast.makeText(
                                        context,
                                        "No se pudo abrir en el navegador: $targetUrl",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Abrir")
                        }

                        Button(
                            onClick = {
                                val updatedCfg = uiState.config.copy(
                                    serverUrl = serverUrl.trim(),
                                    doneUrl = doneUrl.trim(),
                                    proxyUrl = proxyUrl.trim(),
                                    useProxy = useProxy,
                                    username = username.trim(),
                                    password = password,
                                    showImages = showImages,
                                    showFavicons = showFavicons,
                                    audioTranscriptionUrl = audioTranscriptionUrl.trim()
                                        .ifBlank { "http://192.168.1.116:8439/" },
                                    sttWhisperWebDavUrl = sttWhisperWebDavUrl.trim()
                                        .ifBlank { WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL },
                                    sttOnnxWebDavUrl = sttOnnxWebDavUrl.trim()
                                )
                                viewModel.updateConfig(updatedCfg)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Guardar")
                        }
                    }
                }
            }

            // STT Models WebDAV & Local Management Section
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Modelos de Voz a Texto (STT WebDAV)",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Text(
                        "Configura los repositorios WebDAV para descargar modelos Whisper (.bin) u ONNX Transducer, o impórtalos desde tu dispositivo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = sttWhisperWebDavUrl,
                        onValueChange = { sttWhisperWebDavUrl = it },
                        label = { Text("URL WebDAV modelos Whisper (.bin)") },
                        placeholder = { Text(WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = sttOnnxWebDavUrl,
                        onValueChange = { sttOnnxWebDavUrl = it },
                        label = { Text("URL raíz WebDAV modelos ONNX") },
                        placeholder = { Text("http://servidor/dav/stt/onnx/") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val updatedCfg = uiState.config.copy(
                                    serverUrl = serverUrl.trim(),
                                    doneUrl = doneUrl.trim(),
                                    proxyUrl = proxyUrl.trim(),
                                    useProxy = useProxy,
                                    username = username.trim(),
                                    password = password,
                                    showImages = showImages,
                                    showFavicons = showFavicons,
                                    audioTranscriptionUrl = audioTranscriptionUrl.trim()
                                        .ifBlank { "http://192.168.1.116:8439/" },
                                    sttWhisperWebDavUrl = sttWhisperWebDavUrl.trim()
                                        .ifBlank { WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL },
                                    sttOnnxWebDavUrl = sttOnnxWebDavUrl.trim()
                                )
                                viewModel.updateConfig(updatedCfg)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Guardar URLs")
                        }

                        Button(
                            onClick = { showSttModelManagerDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manage_stt_models_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Modelos STT")
                        }
                    }
                }
            }

            // Additional todo.txt / done.txt Lists Section
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Otras Listas (todo.txt / done.txt)",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }

                    Text(
                        "Agrega archivos todo.txt y done.txt del mismo servidor o de otros servidores y pulsa para cambiar de lista:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    uiState.allLists.forEach { profile ->
                        val isActive = profile.id == uiState.activeListId
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.selectActiveList(profile.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isActive) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (isActive) "Lista activa" else "Activar lista",
                                    tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.name,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = profile.serverUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (profile.id != TaskListProfile.DEFAULT_LIST_ID) {
                                    IconButton(
                                        onClick = { listToEdit = profile },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = "Editar lista",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteExtraList(profile.id) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Eliminar lista",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            listToEdit = null
                            showAddListDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Añadir lista todo.txt / done.txt")
                    }
                }
            }

            // Theme & Display Settings
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Apariencia y Visualización", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.currentTheme == "light",
                            onClick = { viewModel.setTheme("light") },
                            label = { Text("Claro") },
                            leadingIcon = { Icon(Icons.Default.LightMode, contentDescription = null) }
                        )
                        FilterChip(
                            selected = uiState.currentTheme == "dark",
                            onClick = { viewModel.setTheme("dark") },
                            label = { Text("Oscuro") },
                            leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null) }
                        )
                        FilterChip(
                            selected = uiState.currentTheme == "system",
                            onClick = { viewModel.setTheme("system") },
                            label = { Text("Sistema") }
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mostrar imágenes de previsualización")
                        Switch(checked = showImages, onCheckedChange = { showImages = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mostrar favicons en enlaces")
                        Switch(checked = showFavicons, onCheckedChange = { showFavicons = it })
                    }
                }
            }

            // Export / Import Parameters (JSON)
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Parámetros de Configuración (JSON)",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Text(
                        "Exporta todos tus ajustes y parámetros manteniendo sus tipos exactos o importa una configuración JSON válida.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.exportParametersJson { json ->
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("wdtask_settings_json", json))
                                    exportedJsonPreview = json
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_json_button")
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exportar JSON")
                        }

                        Button(
                            onClick = {
                                importJsonError = null
                                showImportJsonDialog = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("import_json_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Importar JSON")
                        }
                    }
                }
            }

            // Diagnostic Logging Section
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        ) {
                            Icon(
                                Icons.Default.BugReport,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    "Registro de diagnóstico",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "Habilitar logs",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Switch(
                            checked = uiState.diagnosticLogsEnabled,
                            onCheckedChange = { viewModel.setDiagnosticLogsEnabled(it) },
                            modifier = Modifier.testTag("diagnostic_logs_switch")
                        )
                    }

                    Text(
                        text = "Guarda en un archivo privado de esta app los errores capturados, excepciones no controladas, trazas de pila (stack traces) y fecha/hora (máx. 128 KB conservando los más recientes). Nunca registra contraseñas, tokens ni datos personales. Cuando está desactivado no escribe ningún registro; al volver a activarlo continúa añadiendo eventos al historial existente hasta que los borres.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Estado: ${if (uiState.diagnosticLogsEnabled) "Activo" else "Desactivado"} · Archivo: ${formatDiagnosticLogSize(uiState.diagnosticLogSizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.copyDiagnosticLogs(context) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("copy_logs_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copiar logs")
                        }

                        OutlinedButton(
                            onClick = { showClearLogsConfirmDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("clear_logs_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Borrar logs")
                        }
                    }
                }
            }

            // Sync Status
            Text(
                text = "Última sincronización: ${uiState.lastSyncFormatted}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Save and Test Button
            Button(
                onClick = {
                    viewModel.testConnectionAndSync(buildCurrentConfig(), mainListName)
                },
                enabled = !uiState.isTesting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                if (uiState.isTesting) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Probando conexión...")
                } else {
                    Icon(Icons.Default.CloudSync, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Guardar y Sincronizar")
                }
            }
        }
    }

    if (showAddListDialog || listToEdit != null) {
        AddEditTaskListDialog(
            initialProfile = listToEdit,
            defaultBaseDir = serverUrl.substringBeforeLast('/', "http://192.168.1.116/dav/todo"),
            defaultProxyUrl = proxyUrl,
            onDismiss = {
                showAddListDialog = false
                listToEdit = null
            },
            onSave = { profile ->
                viewModel.addOrUpdateExtraList(profile)
                showAddListDialog = false
                listToEdit = null
            }
        )
    }

    if (showSttModelManagerDialog) {
        val currentCfg = uiState.config.copy(
            serverUrl = serverUrl.trim(),
            doneUrl = doneUrl.trim(),
            proxyUrl = proxyUrl.trim(),
            useProxy = useProxy,
            username = username.trim(),
            password = password,
            sttWhisperWebDavUrl = sttWhisperWebDavUrl.trim()
                .ifBlank { WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL },
            sttOnnxWebDavUrl = sttOnnxWebDavUrl.trim()
        )
        SttModelManagerDialog(
            sttModelManager = viewModel.sttModelManager,
            webDavConfig = currentCfg,
            selectedModelId = uiState.transcriptionPreferences.selectedModelId,
            onSelectModel = { model ->
                viewModel.selectSttModel(model.id)
            },
            onDismiss = { showSttModelManagerDialog = false }
        )
    }

    exportedJsonPreview?.let { jsonText ->
        AlertDialog(
            onDismissRequest = { exportedJsonPreview = null },
            title = { Text("Parámetros exportados (JSON)", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "El JSON se ha copiado automáticamente al portapapeles conservando sus nombres, valores y tipos de datos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 280.dp)
                    ) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            SelectionContainer {
                                Text(
                                    text = jsonText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { saveJsonFileLauncher.launch("wdtask_parametros.json") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("save_exported_json_file_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Guardar archivo .json")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("wdtask_settings_json", jsonText))
                        Toast.makeText(context, "JSON copiado al portapapeles", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copiar")
                }
            },
            dismissButton = {
                TextButton(onClick = { exportedJsonPreview = null }) {
                    Text("Cerrar")
                }
            }
        )
    }

    if (showImportJsonDialog) {
        AlertDialog(
            onDismissRequest = { showImportJsonDialog = false },
            title = { Text("Importar parámetros (JSON)", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Pega aquí el texto JSON exportado. Si la sintaxis o los tipos no son válidos, no se modificará ningún ajuste.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = importJsonInput,
                        onValueChange = {
                            importJsonInput = it
                            if (importJsonError != null) importJsonError = null
                        },
                        label = { Text("Contenido JSON") },
                        placeholder = { Text("{\n  ...\n}") },
                        singleLine = false,
                        minLines = 6,
                        maxLines = 12,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp)
                            .testTag("import_json_input")
                    )
                    importJsonError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importParametersJson(importJsonInput) { res ->
                            if (res.isSuccess) {
                                importJsonError = null
                                importJsonInput = ""
                                showImportJsonDialog = false
                            } else {
                                importJsonError = res.exceptionOrNull()?.message
                                    ?: "JSON inválido o estructura incompatible"
                            }
                        }
                    },
                    modifier = Modifier.testTag("import_json_confirm_button")
                ) {
                    Text("Importar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        importJsonError = null
                        showImportJsonDialog = false
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showClearLogsConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogsConfirmDialog = false },
            title = { Text("¿Borrar logs de diagnóstico?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se eliminará el archivo de registro privado actual para empezar desde cero. Esta acción no se puede deshacer."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearDiagnosticLogs()
                        showClearLogsConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_clear_logs_button")
                ) {
                    Text("Borrar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearLogsConfirmDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

private fun formatDiagnosticLogSize(bytes: Long): String {
    if (bytes <= 0L) return "Sin registros"
    return if (bytes < 1024L) {
        "$bytes B"
    } else {
        String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    }
}

@Composable
private fun AddEditTaskListDialog(
    initialProfile: TaskListProfile?,
    defaultBaseDir: String,
    defaultProxyUrl: String,
    onDismiss: () -> Unit,
    onSave: (TaskListProfile) -> Unit
) {
    val cleanBase = defaultBaseDir.trimEnd('/')
    var name by remember { mutableStateOf(initialProfile?.name ?: "") }
    var todoUrl by remember { mutableStateOf(initialProfile?.serverUrl ?: "$cleanBase/trabajo.txt") }
    var doneUrl by remember { mutableStateOf(initialProfile?.doneUrl ?: "$cleanBase/trabajo_done.txt") }
    var doneManuallyEdited by remember { mutableStateOf(initialProfile != null) }
    var useSameServerAuth by remember { mutableStateOf(initialProfile?.useSameServerAuth ?: true) }
    var username by remember { mutableStateOf(initialProfile?.username ?: "") }
    var password by remember { mutableStateOf(initialProfile?.password ?: "") }
    var useProxy by remember { mutableStateOf(initialProfile?.useProxy ?: false) }
    var proxyUrl by remember { mutableStateOf(initialProfile?.proxyUrl ?: defaultProxyUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialProfile == null) "Añadir Lista WebDAV" else "Editar Lista WebDAV",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre (ej. Trabajo, Personal)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = todoUrl,
                    onValueChange = { newTodo ->
                        todoUrl = newTodo
                        if (!doneManuallyEdited) {
                            val dir = newTodo.substringBeforeLast('/', "")
                            val fileName = newTodo.substringAfterLast('/', "todo.txt")
                            val doneName = if (fileName.endsWith(".txt", ignoreCase = true)) {
                                fileName.dropLast(4) + "_done.txt"
                            } else {
                                "done.txt"
                            }
                            if (dir.isNotBlank()) {
                                doneUrl = "$dir/$doneName"
                            }
                        }
                    },
                    label = { Text("URL de todo.txt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = doneUrl,
                    onValueChange = {
                        doneUrl = it
                        doneManuallyEdited = true
                    },
                    label = { Text("URL de done.txt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mismo servidor / credenciales", fontWeight = FontWeight.Medium)
                        Text(
                            "Desactiva para usar otro servidor WebDAV",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = useSameServerAuth,
                        onCheckedChange = { useSameServerAuth = it }
                    )
                }

                if (!useSameServerAuth) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Usuario WebDAV") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña WebDAV") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Usar Proxy para este servidor")
                        Switch(checked = useProxy, onCheckedChange = { useProxy = it })
                    }
                    if (useProxy) {
                        OutlinedTextField(
                            value = proxyUrl,
                            onValueChange = { proxyUrl = it },
                            label = { Text("URL del Proxy") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && todoUrl.isNotBlank(),
                onClick = {
                    val profile = TaskListProfile(
                        id = initialProfile?.id ?: "list_${UUID.randomUUID().toString().take(8)}",
                        name = name.trim(),
                        serverUrl = todoUrl.trim(),
                        doneUrl = doneUrl.trim().ifBlank {
                            todoUrl.trim().substringBeforeLast('/', "") + "/done.txt"
                        },
                        useSameServerAuth = useSameServerAuth,
                        username = username.trim(),
                        password = password,
                        useProxy = useProxy,
                        proxyUrl = proxyUrl.trim()
                    )
                    onSave(profile)
                }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
