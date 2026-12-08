package com.example.ui.tasks.components

import android.content.ClipData
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.image.TaskImageStorage
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberImageContentReceiveListener(
    onImageStored: (storedPath: String) -> Unit
): ReceiveContentListener {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestCallback by rememberUpdatedState(onImageStored)

    return remember(context) {
        ReceiveContentListener { transferableContent ->
            if (!transferableContent.hasMediaType(MediaType.Image)) {
                // Also inspect if plain text contains a data:image/ payload
                val clip = transferableContent.clipEntry.clipData
                var handledDataUri = false
                for (i in 0 until clip.itemCount) {
                    val text = clip.getItemAt(i).text?.toString()?.trim().orEmpty()
                    if (text.startsWith("data:image/", ignoreCase = true)) {
                        handledDataUri = true
                        scope.launch {
                            val file = TaskImageStorage.saveImageFromDataUri(context, text)
                            if (file != null) {
                                latestCallback(TaskImageStorage.toStoredPath(file))
                            }
                        }
                    }
                }
                return@ReceiveContentListener if (handledDataUri) null else transferableContent
            }

            transferableContent.consume { item: ClipData.Item ->
                val uri: Uri? = item.uri ?: item.intent?.data
                if (uri != null) {
                    // Read bytes immediately before ephemeral commitContent/clipboard permission expires
                    val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                    val extHint = uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() }
                    val rawBytes = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull()

                    scope.launch {
                        val savedFile = if (rawBytes != null && rawBytes.isNotEmpty()) {
                            TaskImageStorage.saveImageBytes(context, rawBytes, mimeType, extHint)
                        } else {
                            TaskImageStorage.saveImageFromUri(context, uri)
                        }
                        if (savedFile != null) {
                            latestCallback(TaskImageStorage.toStoredPath(savedFile))
                        } else {
                            Toast.makeText(context, "No se pudo leer la imagen pegada", Toast.LENGTH_SHORT).show()
                        }
                    }
                    true
                } else {
                    val text = item.text?.toString()?.trim().orEmpty()
                    if (text.startsWith("data:image/", ignoreCase = true)) {
                        scope.launch {
                            val savedFile = TaskImageStorage.saveImageFromDataUri(context, text)
                            if (savedFile != null) {
                                latestCallback(TaskImageStorage.toStoredPath(savedFile))
                            }
                        }
                        true
                    } else {
                        false
                    }
                }
            }
        }
    }
}

@Composable
fun TaskImageIconButton(
    isSubtaskMode: Boolean = false,
    initialNote: String = "",
    onImageTaskSaved: (title: String, imagePath: String) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    var showDialog by remember { mutableStateOf(false) }

    IconButton(
        onClick = { showDialog = true },
        modifier = modifier.testTag(if (isSubtaskMode) "subtask_image_button" else "task_image_button")
    ) {
        Icon(
            imageVector = Icons.Default.Image,
            contentDescription = if (isSubtaskMode) "Adjuntar imagen a subtarea" else "Adjuntar imagen a tarea",
            tint = tint
        )
    }

    if (showDialog) {
        TaskImageAttachmentDialog(
            isSubtaskMode = isSubtaskMode,
            initialNote = initialNote,
            onDismiss = { showDialog = false },
            onSaveImageTask = { title, imagePath ->
                showDialog = false
                onImageTaskSaved(title, imagePath)
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskImageAttachmentDialog(
    isSubtaskMode: Boolean = false,
    initialNote: String = "",
    preloadedImagePath: String? = null,
    onDismiss: () -> Unit,
    onSaveImageTask: (title: String, imagePath: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedImagePath by remember { mutableStateOf(preloadedImagePath) }
    var customTitle by remember { mutableStateOf(initialNote) }
    var isProcessing by remember { mutableStateOf(false) }

    fun replaceSelectedImage(newPath: String) {
        val old = selectedImagePath
        if (old != null && old != newPath && old != preloadedImagePath) {
            TaskImageStorage.deleteLocalImageFile(context, old)
        }
        selectedImagePath = newPath
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessing = true
            scope.launch {
                val saved = TaskImageStorage.saveImageFromUri(context, uri)
                isProcessing = false
                if (saved != null) {
                    replaceSelectedImage(TaskImageStorage.toStoredPath(saved))
                } else {
                    Toast.makeText(context, "No se pudo cargar la imagen seleccionada", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val receiveContentListener = rememberImageContentReceiveListener { storedPath ->
        replaceSelectedImage(storedPath)
    }

    fun cleanupAndDismiss() {
        val current = selectedImagePath
        if (current != null && current != preloadedImagePath) {
            TaskImageStorage.deleteLocalImageFile(context, current)
        }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = { cleanupAndDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isSubtaskMode) "Subtarea con imagen" else "Tarea con imagen",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isProcessing) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (selectedImagePath != null) {
                    val file = remember(selectedImagePath) {
                        TaskImageStorage.resolveImageFile(context, selectedImagePath!!)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    ) {
                        AsyncImage(
                            model = file,
                            contentDescription = "Vista previa de la imagen adjunta",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 220.dp)
                        )
                        IconButton(
                            onClick = {
                                val current = selectedImagePath
                                if (current != null && current != preloadedImagePath) {
                                    TaskImageStorage.deleteLocalImageFile(context, current)
                                }
                                selectedImagePath = null
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Quitar imagen",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp, horizontal = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Elige una imagen o pégala desde el portapapeles o teclado",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Galería")
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isProcessing = true
                                val saved = TaskImageStorage.importFromClipboard(context)
                                isProcessing = false
                                if (saved != null) {
                                    replaceSelectedImage(TaskImageStorage.toStoredPath(saved))
                                } else {
                                    Toast.makeText(
                                        context,
                                        "No hay ninguna imagen en el portapapeles",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("paste_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pegar")
                    }
                }

                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Título, etiquetas o pegar aquí (opcional)") },
                    placeholder = { Text("Ej. Captura +Proyecto @Oficina") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .contentReceiver(receiveContentListener)
                        .testTag("image_dialog_title_input")
                )

                Text(
                    text = "Se guardará y subirá a la carpeta /imagen/ en WebDAV.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                enabled = selectedImagePath != null && !isProcessing,
                onClick = {
                    val stored = selectedImagePath ?: return@Button
                    val timeStampLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                    val finalTitle = customTitle.trim().ifBlank { "Imagen ($timeStampLabel)" }
                    onSaveImageTask(finalTitle, stored)
                },
                modifier = Modifier.testTag("save_image_task_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = { cleanupAndDismiss() }) {
                Text("Cancelar")
            }
        }
    )
}
