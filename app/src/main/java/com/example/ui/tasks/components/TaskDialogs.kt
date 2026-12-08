package com.example.ui.tasks.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.TaskItem
import com.example.data.model.TodoTxtParser
import com.example.data.repository.TaskRepositoryImpl
import com.example.image.TaskImageStorage
import com.example.ui.theme.PriorityA
import com.example.ui.theme.PriorityB
import com.example.ui.theme.PriorityC
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningOrange
import com.example.ui.theme.getTagColor
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun RescheduleDialog(
    currentDate: String?,
    onDismiss: () -> Unit,
    onApplyDate: (String?) -> Unit
) {
    var specificDate by remember { mutableStateOf(currentDate ?: "") }
    val today = remember { TodoTxtParser.getTodayString() }
    val tomorrow = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 1)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    val nextWeek = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 7)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reprogramar Tarea", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = specificDate,
                    onValueChange = { specificDate = it },
                    label = { Text("Fecha (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Quick buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onApplyDate(today); onDismiss() }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, tint = SuccessGreen)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Hoy", modifier = Modifier.weight(1f))
                    Text(today, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onApplyDate(tomorrow); onDismiss() }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WbSunny, contentDescription = null, tint = PriorityB)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Mañana", modifier = Modifier.weight(1f))
                    Text(tomorrow, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onApplyDate(nextWeek); onDismiss() }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Próxima semana", modifier = Modifier.weight(1f))
                    Text(nextWeek, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onApplyDate(null); onDismiss() }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Block, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Sin fecha")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApplyDate(specificDate.ifBlank { null }); onDismiss() }) {
                Text("Aplicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun EditTaskDialog(
    task: TaskItem,
    availableProjects: List<String>,
    availableContexts: List<String>,
    availableMarkdownFiles: List<String>,
    onDismiss: () -> Unit,
    onSave: (TaskItem) -> Unit,
    onDelete: () -> Unit,
    onCreateMarkdownFile: (rawName: String, onCreated: (String) -> Unit) -> Unit = { _, _ -> }
) {
    TaskBottomComposerSheet(
        taskToEdit = task,
        availableProjects = availableProjects,
        availableContexts = availableContexts,
        availableMarkdownFiles = availableMarkdownFiles,
        onCreateMarkdownFile = onCreateMarkdownFile,
        onDismiss = onDismiss,
        onSaveEditedTask = onSave,
        onDeleteEditedTask = onDelete
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AttachMarkdownSection(
    currentText: String,
    availableMarkdownFiles: List<String>,
    onUpdateText: (String) -> Unit,
    onCreateMarkdownFile: (rawName: String, onCreated: (String) -> Unit) -> Unit
) {
    var mdMenuExpanded by remember { mutableStateOf(false) }
    var newMdDialogOpen by remember { mutableStateOf(false) }
    var newMdName by remember { mutableStateOf("") }

    val attachedMdFiles = remember(currentText) {
        Regex("""\[([a-zA-Z0-9_\-.]+\.md)\]""")
            .findAll(currentText)
            .map { it.groupValues[1] }
            .distinct()
            .toList()
    }

    fun attachFile(filename: String) {
        val token = "[$filename]"
        if (!currentText.contains(token)) {
            val updated = if (currentText.isBlank()) token else "${currentText.trimEnd()} $token"
            onUpdateText(updated)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Contenido Markdown",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box {
            OutlinedButton(
                onClick = { mdMenuExpanded = true },
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Adjuntar MD")
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            DropdownMenu(
                expanded = mdMenuExpanded,
                onDismissRequest = { mdMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "➕ Nuevo archivo...",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {
                        mdMenuExpanded = false
                        newMdName = ""
                        newMdDialogOpen = true
                    }
                )
                if (availableMarkdownFiles.isNotEmpty()) {
                    HorizontalDivider()
                    availableMarkdownFiles.sorted().forEach { mdFile ->
                        val isAlreadyAttached = attachedMdFiles.contains(mdFile)
                        DropdownMenuItem(
                            text = { Text(mdFile) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isAlreadyAttached) Icons.Default.Check else Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = if (isAlreadyAttached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                mdMenuExpanded = false
                                attachFile(mdFile)
                            }
                        )
                    }
                } else {
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Sin archivos .md en el servidor",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        enabled = false,
                        onClick = {}
                    )
                }
            }
        }

        if (attachedMdFiles.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                attachedMdFiles.forEach { md ->
                    FilterChip(
                        selected = true,
                        onClick = {
                            val removed = currentText
                                .replace("[$md]", "")
                                .replace(Regex("""\s{2,}"""), " ")
                                .trim()
                            onUpdateText(removed)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Quitar $md",
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = { Text(md) }
                    )
                }
            }
        }
    }

    if (newMdDialogOpen) {
        AlertDialog(
            onDismissRequest = { newMdDialogOpen = false },
            title = { Text("Nuevo archivo Markdown") },
            text = {
                OutlinedTextField(
                    value = newMdName,
                    onValueChange = { newMdName = it },
                    label = { Text("Nombre del archivo (sin .md)") },
                    placeholder = { Text("Ej. notas_reunion") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newMdName.isNotBlank(),
                    onClick = {
                        val candidate = newMdName
                        newMdDialogOpen = false
                        onCreateMarkdownFile(candidate) { createdFile ->
                            attachFile(createdFile)
                        }
                    }
                ) {
                    Text("Crear y adjuntar")
                }
            },
            dismissButton = {
                TextButton(onClick = { newMdDialogOpen = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AttachImageSection(
    currentText: String,
    onUpdateText: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val attachedImageRefs = remember(currentText) {
        TaskRepositoryImpl.extractLocalImageRefs(currentText)
    }

    fun attachImage(storedPath: String) {
        val token = "image:[$storedPath]"
        if (!currentText.contains(token)) {
            val updated = if (currentText.isBlank()) token else "${currentText.trimEnd()} $token"
            onUpdateText(updated)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = TaskImageStorage.saveImageFromUri(context, uri)
                if (saved != null) {
                    attachImage(TaskImageStorage.toStoredPath(saved))
                } else {
                    Toast.makeText(context, "No se pudo cargar la imagen seleccionada", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Imagen adjunta",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Adjuntar imagen")
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val saved = TaskImageStorage.importFromClipboard(context)
                        if (saved != null) {
                            attachImage(TaskImageStorage.toStoredPath(saved))
                        } else {
                            Toast.makeText(context, "No hay ninguna imagen en el portapapeles", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pegar imagen")
            }
        }

        if (attachedImageRefs.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                attachedImageRefs.forEach { imgRef ->
                    val file = remember(imgRef) { TaskImageStorage.resolveImageFile(context, imgRef) }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(8.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = file,
                                contentDescription = "Imagen adjunta",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = imgRef.substringAfterLast('/'),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = {
                                    val removed = currentText
                                        .replace("image:[$imgRef]", "")
                                        .replace(Regex("""\s{2,}"""), " ")
                                        .trim()
                                    onUpdateText(removed)
                                },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Quitar imagen",
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchDialog(
    query: String,
    results: List<TaskItem>,
    onQueryChange: (String) -> Unit,
    onSelectTask: (TaskItem) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Buscar tareas...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 350.dp)) {
                if (results.isEmpty() && query.isNotBlank()) {
                    item {
                        Text(
                            text = "No se encontraron tareas.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(results) { task ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTask(task); onDismiss() }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = task.text, style = MaterialTheme.typography.bodyMedium)
                                if (task.dueDate != null) {
                                    Text(text = "Vence: ${task.dueDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
fun NotificationsDialog(
    notifications: List<TaskItem>,
    onSelectTask: (TaskItem) -> Unit,
    onDismiss: () -> Unit
) {
    val today = remember { TodoTxtParser.getTodayString() }
    val startToday = remember(notifications) { notifications.filter { it.creationDate == today } }
    val dueToday = remember(notifications) { notifications.filter { it.dueDate == today } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Notifications, contentDescription = null, tint = WarningOrange)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Notificaciones de Hoy")
            }
        },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 350.dp)) {
                if (notifications.isEmpty()) {
                    item {
                        Text("No hay notificaciones para hoy", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                    }
                } else {
                    if (startToday.isNotEmpty()) {
                        item {
                            Text("Empiezan hoy (${startToday.size})", fontWeight = FontWeight.Bold, color = SuccessGreen, modifier = Modifier.padding(vertical = 8.dp))
                        }
                        items(startToday) { t ->
                            Text(text = "• ${t.text}", modifier = Modifier.fillMaxWidth().clickable { onSelectTask(t); onDismiss() }.padding(vertical = 4.dp))
                        }
                    }
                    if (dueToday.isNotEmpty()) {
                        item {
                            Text("Vencen hoy (${dueToday.size})", fontWeight = FontWeight.Bold, color = PriorityA, modifier = Modifier.padding(vertical = 8.dp))
                        }
                        items(dueToday) { t ->
                            Text(text = "• ${t.text}", modifier = Modifier.fillMaxWidth().clickable { onSelectTask(t); onDismiss() }.padding(vertical = 4.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagCloudDialog(
    projects: Map<String, Int>,
    contexts: Map<String, Int>,
    pinnedTags: List<String> = emptyList(),
    showPinActions: Boolean = false,
    onTogglePinTag: (String) -> Unit = {},
    onSelectTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Proyectos y Contextos") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 350.dp).verticalScroll(rememberScrollState())) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for ((proj, count) in projects) {
                        val tagKey = "+$proj"
                        val isPinned = pinnedTags.any { it.equals(tagKey, ignoreCase = true) }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "#$proj ($count)",
                                    color = getTagColor(proj),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { onSelectTag(tagKey); onDismiss() }
                                        .padding(
                                            start = 10.dp,
                                            top = 6.dp,
                                            bottom = 6.dp,
                                            end = if (showPinActions) 4.dp else 10.dp
                                        )
                                )
                                if (showPinActions) {
                                    IconButton(
                                        onClick = { onTogglePinTag(tagKey) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                            contentDescription = if (isPinned) "Desanclar #$proj" else "Anclar #$proj",
                                            tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    for ((ctx, count) in contexts) {
                        val tagKey = "@$ctx"
                        val isPinned = pinnedTags.any { it.equals(tagKey, ignoreCase = true) }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "@$ctx ($count)",
                                    color = getTagColor(ctx),
                                    modifier = Modifier
                                        .clickable { onSelectTag(tagKey); onDismiss() }
                                        .padding(
                                            start = 10.dp,
                                            top = 6.dp,
                                            bottom = 6.dp,
                                            end = if (showPinActions) 4.dp else 10.dp
                                        )
                                )
                                if (showPinActions) {
                                    IconButton(
                                        onClick = { onTogglePinTag(tagKey) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                            contentDescription = if (isPinned) "Desanclar @$ctx" else "Anclar @$ctx",
                                            tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

@Composable
fun ImportUrlDialog(
    onDismiss: () -> Unit,
    onImport: (url: String, noteOrTags: String) -> Unit
) {
    var urlInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Importar URL", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Obtiene automáticamente el título, favicon e imagen del artículo o vídeo de YouTube.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("URL (artículo o YouTube)") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Nota o etiquetas (opcional)") },
                    placeholder = { Text("Ej. +Lectura @Casa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = urlInput.isNotBlank(),
                onClick = {
                    val trimmedUrl = urlInput.trim()
                    if (trimmedUrl.isNotEmpty()) {
                        onImport(trimmedUrl, noteInput.trim())
                        onDismiss()
                    }
                }
            ) {
                Text("Importar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AddSubtaskDialog(
    parentTask: TaskItem,
    onDismiss: () -> Unit,
    onAddSubtask: (String) -> Unit
) {
    val context = LocalContext.current
    var subtaskText by remember { mutableStateOf("") }
    var attachedImagePath by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(parentTask.id) {
        focusRequester.requestFocus()
    }

    val receiveImageListener = rememberImageContentReceiveListener { newPath ->
        val prev = attachedImagePath
        if (prev != null && prev != newPath) {
            TaskImageStorage.deleteLocalImageFile(context, prev)
        }
        attachedImagePath = newPath
    }

    val cleanParentLabel = remember(parentTask.text) {
        parentTask.text
            .replace(Regex("""title:\[(.*?)\]\s*url:\[.*?\]""")) { it.groupValues[1] }
            .replace(Regex("""(?:favicon|image|audio):\[.*?\]"""), "")
            .replace(Regex("""\+id_[^\s]+"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .ifBlank { parentTask.text }
    }

    val buildFinalSubtaskText = {
        val trimmed = subtaskText.trim()
        val img = attachedImagePath
        if (img != null) {
            val stamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val title = trimmed.ifBlank { "Imagen ($stamp)" }
            "$title image:[$img]"
        } else {
            trimmed
        }
    }

    val submitAndClose = {
        val finalText = buildFinalSubtaskText()
        if (finalText.isNotEmpty()) {
            attachedImagePath = null
            onAddSubtask(finalText)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = {
            attachedImagePath?.let { TaskImageStorage.deleteLocalImageFile(context, it) }
            onDismiss()
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Nueva Subtarea", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Para: $cleanParentLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (attachedImagePath != null) {
                    val file = remember(attachedImagePath) {
                        TaskImageStorage.resolveImageFile(context, attachedImagePath!!)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = file,
                                contentDescription = "Imagen pegada en subtarea",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Imagen pegada lista",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = {
                                    attachedImagePath?.let { TaskImageStorage.deleteLocalImageFile(context, it) }
                                    attachedImagePath = null
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Quitar imagen", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = subtaskText,
                    onValueChange = { subtaskText = it },
                    label = { Text("Descripción de la subtarea") },
                    placeholder = { Text("Escribe toda la subtarea o pega una imagen…") },
                    singleLine = false,
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 112.dp)
                        .focusRequester(focusRequester)
                        .contentReceiver(receiveImageListener)
                        .testTag("add_subtask_textarea")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TaskImageIconButton(
                                isSubtaskMode = true,
                                initialNote = subtaskText.trim(),
                                onImageTaskSaved = { title, imagePath ->
                                    attachedImagePath?.let { TaskImageStorage.deleteLocalImageFile(context, it) }
                                    attachedImagePath = null
                                    onAddSubtask("$title image:[$imagePath]")
                                    onDismiss()
                                }
                            )
                            Text(
                                text = "Imagen",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            VoiceMicIconButton(
                                isSubtaskMode = true,
                                initialNote = subtaskText.trim(),
                                onAudioTaskRecorded = { title, audioPath ->
                                    attachedImagePath?.let { TaskImageStorage.deleteLocalImageFile(context, it) }
                                    attachedImagePath = null
                                    onAddSubtask("$title audio:[$audioPath]")
                                    onDismiss()
                                }
                            )
                            Text(
                                text = "Audio",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    enabled = subtaskText.isNotBlank() || attachedImagePath != null,
                    onClick = {
                        val finalText = buildFinalSubtaskText()
                        if (finalText.isNotEmpty()) {
                            onAddSubtask(finalText)
                            subtaskText = ""
                            attachedImagePath = null
                            focusRequester.requestFocus()
                        }
                    }
                ) {
                    Text("+ Otra")
                }
                Button(
                    enabled = subtaskText.isNotBlank() || attachedImagePath != null,
                    onClick = submitAndClose
                ) {
                    Text("Añadir")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                attachedImagePath?.let { TaskImageStorage.deleteLocalImageFile(context, it) }
                onDismiss()
            }) {
                Text("Cancelar")
            }
        }
    )
}
