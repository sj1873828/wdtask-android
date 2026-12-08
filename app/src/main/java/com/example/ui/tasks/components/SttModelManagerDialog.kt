package com.example.ui.tasks.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.WebDavConfig
import com.example.stt.SttFormatting
import com.example.stt.SttModelInfo
import com.example.stt.SttModelManager
import com.example.stt.SttModelType
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SttModelManagerDialog(
    sttModelManager: SttModelManager,
    webDavConfig: WebDavConfig,
    selectedModelId: String = "",
    onSelectModel: ((SttModelInfo) -> Unit)? = null,
    onModelsChanged: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var models by remember { mutableStateOf<List<SttModelInfo>>(sttModelManager.listLocalModels()) }
    var isLoadingRemote by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var downloadingModelId by remember { mutableStateOf<String?>(null) }
    var downloadPercent by remember { mutableIntStateOf(0) }
    var downloadStatusText by remember { mutableStateOf("") }
    var cancelFlag by remember { mutableStateOf<AtomicBoolean?>(null) }

    fun refreshModels() {
        scope.launch {
            isLoadingRemote = true
            errorMessage = null
            val localOnly = sttModelManager.listLocalModels()
            models = localOnly
            val remoteConfigured = webDavConfig.sttWhisperWebDavUrl.isNotBlank() ||
                webDavConfig.sttOnnxWebDavUrl.isNotBlank()
            if (remoteConfigured) {
                val res = sttModelManager.fetchRemoteModelsWithStatus(webDavConfig)
                if (res.isSuccess) {
                    models = res.getOrThrow()
                } else {
                    errorMessage = res.exceptionOrNull()?.message
                        ?: "No se pudieron consultar los modelos remotos por WebDAV"
                }
            }
            isLoadingRemote = false
        }
    }

    LaunchedEffect(webDavConfig.sttWhisperWebDavUrl, webDavConfig.sttOnnxWebDavUrl) {
        refreshModels()
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                errorMessage = null
                statusMessage = "Importando archivo de modelo…"
                val res = sttModelManager.importLocalModelFromFile(uri)
                if (res.isSuccess) {
                    val imported = res.getOrThrow()
                    statusMessage = "Modelo importado: ${imported.name}"
                    onModelsChanged()
                    refreshModels()
                } else {
                    statusMessage = null
                    errorMessage = res.exceptionOrNull()?.message ?: "No se pudo importar el archivo"
                }
            }
        }
    }

    val openTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            scope.launch {
                errorMessage = null
                statusMessage = "Importando carpeta ONNX…"
                val res = sttModelManager.importLocalOnnxDirectory(treeUri)
                if (res.isSuccess) {
                    val imported = res.getOrThrow()
                    statusMessage = "Modelo ONNX importado: ${imported.name}"
                    onModelsChanged()
                    refreshModels()
                } else {
                    statusMessage = null
                    errorMessage = res.exceptionOrNull()?.message ?: "No se pudo importar la carpeta ONNX"
                }
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (downloadingModelId == null) onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("stt_model_manager_dialog"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Modelos de Voz a Texto",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row {
                        IconButton(
                            onClick = { refreshModels() },
                            enabled = !isLoadingRemote && downloadingModelId == null
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Actualizar lista")
                        }
                        IconButton(
                            onClick = {
                                cancelFlag?.set(true)
                                onDismiss()
                            }
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar")
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { openDocumentLauncher.launch(arrayOf("*/*")) },
                        enabled = downloadingModelId == null,
                        modifier = Modifier.testTag("import_stt_file_button")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Importar .bin / .zip")
                    }
                    OutlinedButton(
                        onClick = { openTreeLauncher.launch(null) },
                        enabled = downloadingModelId == null,
                        modifier = Modifier.testTag("import_stt_folder_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Importar carpeta ONNX")
                    }
                }

                if (webDavConfig.sttWhisperWebDavUrl.isBlank() && webDavConfig.sttOnnxWebDavUrl.isBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Puedes configurar las URLs WebDAV de modelos Whisper (.bin) y ONNX en Ajustes, o importar un modelo directamente desde el almacenamiento del dispositivo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (isLoadingRemote) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Consultando modelos en WebDAV…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                errorMessage?.let { err ->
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

                HorizontalDivider()

                if (models.isEmpty() && !isLoadingRemote) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No hay modelos disponibles todavía.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(models, key = { it.id }) { model ->
                            val isThisDownloading = downloadingModelId == model.id
                            val isSelected = model.id == selectedModelId && model.isDownloaded

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (onSelectModel != null && model.isDownloaded && downloadingModelId == null) {
                                            Modifier.clickable {
                                                onSelectModel(model)
                                                onDismiss()
                                            }
                                        } else Modifier
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = model.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val metaParts = buildList {
                                                add(model.type.label)
                                                if (model.sizeBytes > 0L) {
                                                    add(SttFormatting.formatFileSize(model.sizeBytes))
                                                }
                                                add(if (model.isDownloaded) "Descargado" else "Remoto (WebDAV)")
                                            }.joinToString(" · ")
                                            Text(
                                                text = metaParts,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (model.isDownloaded) {
                                                if (onSelectModel != null) {
                                                    TextButton(
                                                        onClick = {
                                                            onSelectModel(model)
                                                            onDismiss()
                                                        },
                                                        enabled = downloadingModelId == null
                                                    ) {
                                                        if (isSelected) {
                                                            Icon(
                                                                Icons.Default.CheckCircle,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text("Activo")
                                                        } else {
                                                            Text("Usar")
                                                        }
                                                    }
                                                }
                                                IconButton(
                                                    enabled = downloadingModelId == null,
                                                    onClick = {
                                                        val deleted = sttModelManager.deleteLocalModel(model)
                                                        if (deleted) {
                                                            statusMessage = "Modelo ${model.name} eliminado"
                                                            onModelsChanged()
                                                            refreshModels()
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = "Eliminar modelo",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            } else if (model.hasRemote && !isThisDownloading) {
                                                Button(
                                                    enabled = downloadingModelId == null,
                                                    onClick = {
                                                        val cancelToken = AtomicBoolean(false)
                                                        cancelFlag = cancelToken
                                                        downloadingModelId = model.id
                                                        downloadPercent = 0
                                                        downloadStatusText = "Iniciando descarga…"
                                                        errorMessage = null
                                                        scope.launch {
                                                            val dlRes = sttModelManager.downloadModel(
                                                                model = model,
                                                                config = webDavConfig,
                                                                onProgress = { pct, txt ->
                                                                    downloadPercent = pct
                                                                    downloadStatusText = txt
                                                                },
                                                                isCancelled = { cancelToken.get() }
                                                            )
                                                            downloadingModelId = null
                                                            cancelFlag = null
                                                            if (dlRes.isSuccess) {
                                                                val downloaded = dlRes.getOrThrow()
                                                                statusMessage = "Modelo ${downloaded.name} listo para usar"
                                                                onModelsChanged()
                                                                refreshModels()
                                                            } else {
                                                                val msg = dlRes.exceptionOrNull()?.message
                                                                if (cancelToken.get()) {
                                                                    statusMessage = "Descarga cancelada"
                                                                } else {
                                                                    errorMessage = msg ?: "Error al descargar ${model.name}"
                                                                }
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Default.CloudDownload,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Descargar")
                                                }
                                            }
                                        }
                                    }

                                    if (isThisDownloading) {
                                        LinearProgressIndicator(
                                            progress = { (downloadPercent.coerceIn(0, 100)) / 100f },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "$downloadStatusText ($downloadPercent%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            TextButton(
                                                onClick = { cancelFlag?.set(true) }
                                            ) {
                                                Text("Cancelar", color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        enabled = downloadingModelId == null,
                        onClick = onDismiss
                    ) {
                        Text("Cerrar")
                    }
                }
            }
        }
    }
}
