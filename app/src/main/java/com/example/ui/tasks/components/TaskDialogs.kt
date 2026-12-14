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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ForkRight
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
import com.example.data.model.SortDirection
import com.example.data.model.TagMetrics
import com.example.data.model.TagSortCriterion
import com.example.data.model.TaskItem
import com.example.data.model.TaskSearchAndSort
import com.example.data.model.TaskTextFormatter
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchDialog(
    query: String,
    results: List<TaskItem>,
    projectMetrics: List<TagMetrics>,
    contextMetrics: List<TagMetrics>,
    selectedProjects: Set<String>,
    selectedContexts: Set<String>,
    onQueryChange: (String) -> Unit,
    onToggleProjectFilter: (String) -> Unit,
    onToggleContextFilter: (String) -> Unit,
    onClearFilters: () -> Unit,
    onSelectTask: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onDismiss: () -> Unit
) {
    var contextMenuOpen by remember { mutableStateOf(false) }
    var projectMenuOpen by remember { mutableStateOf(false) }
    var tagFilterMode by remember { mutableStateOf(0) } // 0 = Todos, 1 = Contextos, 2 = Proyectos

    val normalizedTagQuery = remember(query) {
        query.trim().removePrefix("#").removePrefix("+").removePrefix("@").lowercase(Locale.ROOT)
    }
    val visibleContexts = remember(contextMetrics, normalizedTagQuery, selectedContexts) {
        val matched = if (normalizedTagQuery.isEmpty()) contextMetrics
        else contextMetrics.filter { it.name.lowercase(Locale.ROOT).contains(normalizedTagQuery) || it.name in selectedContexts }
        matched.sortedWith(compareByDescending<TagMetrics> { it.name in selectedContexts }.thenByDescending { it.pendingTaskCount })
    }
    val visibleProjects = remember(projectMetrics, normalizedTagQuery, selectedProjects) {
        val matched = if (normalizedTagQuery.isEmpty()) projectMetrics
        else projectMetrics.filter { it.name.lowercase(Locale.ROOT).contains(normalizedTagQuery) || it.name in selectedProjects }
        matched.sortedWith(compareByDescending<TagMetrics> { it.name in selectedProjects }.thenByDescending { it.pendingTaskCount })
    }
    val hasActiveFilters = selectedProjects.isNotEmpty() || selectedContexts.isNotEmpty()
    val hasQueryOrFilters = query.isNotBlank() || hasActiveFilters

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 640.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Búsqueda general",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar búsqueda")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Buscar textos, proyectos, contextos o tareas...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("general_search_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // BLOCK 1: Contexts & Projects (with controls to select or filter by context and project)
                    item(key = "block_tags_header") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Textos, contextos y proyectos",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (hasActiveFilters) {
                                        TextButton(
                                            onClick = onClearFilters,
                                            modifier = Modifier.testTag("clear_search_filters_button")
                                        ) {
                                            Text("Limpiar (${selectedProjects.size + selectedContexts.size})")
                                        }
                                    }
                                }

                                // Controls to filter/select by Context and Project
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // Context dropdown control
                                    Box {
                                        OutlinedButton(
                                            onClick = { contextMenuOpen = true },
                                            modifier = Modifier.testTag("search_context_dropdown_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Label,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (selectedContexts.isEmpty()) "Contexto: Todos"
                                                else "Contexto (${selectedContexts.size})"
                                            )
                                            Icon(
                                                imageVector = Icons.Default.ArrowDropDown,
                                                contentDescription = "Seleccionar contexto"
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = contextMenuOpen,
                                            onDismissRequest = { contextMenuOpen = false }
                                        ) {
                                            if (contextMetrics.isEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("No hay contextos") },
                                                    onClick = { contextMenuOpen = false }
                                                )
                                            } else {
                                                contextMetrics.forEach { ctx ->
                                                    val isSel = ctx.name in selectedContexts
                                                    DropdownMenuItem(
                                                        text = { Text("@${ctx.name} (${ctx.pendingTaskCount})") },
                                                        leadingIcon = {
                                                            if (isSel) {
                                                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                            }
                                                        },
                                                        onClick = {
                                                            onToggleContextFilter(ctx.name)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Project dropdown control
                                    Box {
                                        OutlinedButton(
                                            onClick = { projectMenuOpen = true },
                                            modifier = Modifier.testTag("search_project_dropdown_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Folder,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (selectedProjects.isEmpty()) "Proyecto: Todos"
                                                else "Proyecto (${selectedProjects.size})"
                                            )
                                            Icon(
                                                imageVector = Icons.Default.ArrowDropDown,
                                                contentDescription = "Seleccionar proyecto"
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = projectMenuOpen,
                                            onDismissRequest = { projectMenuOpen = false }
                                        ) {
                                            if (projectMetrics.isEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("No hay proyectos") },
                                                    onClick = { projectMenuOpen = false }
                                                )
                                            } else {
                                                projectMetrics.forEach { proj ->
                                                    val isSel = proj.name in selectedProjects
                                                    DropdownMenuItem(
                                                        text = { Text("#${proj.name} (${proj.pendingTaskCount})") },
                                                        leadingIcon = {
                                                            if (isSel) {
                                                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                            }
                                                        },
                                                        onClick = {
                                                            onToggleProjectFilter(proj.name)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Quick mode chips to focus Contexts or Projects inside block 1
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = tagFilterMode == 0,
                                        onClick = { tagFilterMode = 0 },
                                        label = { Text("Todos") }
                                    )
                                    FilterChip(
                                        selected = tagFilterMode == 1,
                                        onClick = { tagFilterMode = 1 },
                                        label = { Text("Contextos (${visibleContexts.size})") }
                                    )
                                    FilterChip(
                                        selected = tagFilterMode == 2,
                                        onClick = { tagFilterMode = 2 },
                                        label = { Text("Proyectos (${visibleProjects.size})") }
                                    )
                                }

                                // Selectable Context & Project chips
                                val showContexts = tagFilterMode == 0 || tagFilterMode == 1
                                val showProjects = tagFilterMode == 0 || tagFilterMode == 2
                                val anyChips = (showContexts && visibleContexts.isNotEmpty()) ||
                                    (showProjects && visibleProjects.isNotEmpty())

                                if (anyChips) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (showContexts) {
                                            visibleContexts.forEach { ctx ->
                                                val isSelected = ctx.name in selectedContexts
                                                FilterChip(
                                                    selected = isSelected,
                                                    onClick = { onToggleContextFilter(ctx.name) },
                                                    leadingIcon = if (isSelected) {
                                                        {
                                                            Icon(
                                                                Icons.Default.Check,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    } else null,
                                                    label = {
                                                        Text(
                                                            text = "@${ctx.name} (${ctx.pendingTaskCount})",
                                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else getTagColor(ctx.name)
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                        if (showProjects) {
                                            visibleProjects.forEach { proj ->
                                                val isSelected = proj.name in selectedProjects
                                                FilterChip(
                                                    selected = isSelected,
                                                    onClick = { onToggleProjectFilter(proj.name) },
                                                    leadingIcon = if (isSelected) {
                                                        {
                                                            Icon(
                                                                Icons.Default.Check,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    } else null,
                                                    label = {
                                                        Text(
                                                            text = "#${proj.name} (${proj.pendingTaskCount})",
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else getTagColor(proj.name)
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "No hay contextos ni proyectos que coincidan.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // BLOCK 2: Tasks
                    item(key = "block_tasks_header") {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (hasQueryOrFilters) "Tareas (${results.size})" else "Tareas",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (!hasQueryOrFilters) {
                        item(key = "tasks_prompt") {
                            Text(
                                text = "Escribe un texto o selecciona un contexto o proyecto arriba para buscar tareas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    } else if (results.isEmpty()) {
                        item(key = "tasks_empty") {
                            Text(
                                text = "No se encontraron tareas con esos criterios.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    } else {
                        items(results, key = { "search_task_${it.id}" }) { task ->
                            val cleanTitle = remember(task) {
                                TaskTextFormatter.toPlainText(task).ifBlank { task.text }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelectTask(task)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (task.isSubtask) Icons.Outlined.ForkRight else Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cleanTitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            if (task.isSubtask) {
                                                Text(
                                                    text = "Subtarea",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            if (task.dueDate != null) {
                                                Text(
                                                    text = "Vence: ${task.dueDate}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            task.projects.filter { !it.startsWith("id_") }.forEach { p ->
                                                Text(
                                                    text = "#$p",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = getTagColor(p)
                                                )
                                            }
                                            task.contexts.forEach { c ->
                                                Text(
                                                    text = "@$c",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = getTagColor(c)
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            onEditTask(task)
                                            onDismiss()
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Editar tarea",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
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
    projectMetrics: List<TagMetrics>,
    contextMetrics: List<TagMetrics>,
    pinnedTags: List<String> = emptyList(),
    showPinActions: Boolean = false,
    onTogglePinTag: (String) -> Unit = {},
    onSelectTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var filterQuery by remember { mutableStateOf("") }
    var sortCriterion by remember { mutableStateOf(TagSortCriterion.PENDING_TASKS) }
    var sortDirection by remember { mutableStateOf(SortDirection.DESCENDING) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    val sortedProjects = remember(projectMetrics, filterQuery, sortCriterion, sortDirection) {
        TaskSearchAndSort.filterAndSortTagMetrics(projectMetrics, filterQuery, sortCriterion, sortDirection)
    }
    val sortedContexts = remember(contextMetrics, filterQuery, sortCriterion, sortDirection) {
        TaskSearchAndSort.filterAndSortTagMetrics(contextMetrics, filterQuery, sortCriterion, sortDirection)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 620.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Proyectos y Contextos",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                // Filter field + Sort control right next to it
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Filtrar...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { filterQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Limpiar filtro")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tag_cloud_filter_input")
                    )

                    Box {
                        IconButton(
                            onClick = { sortMenuOpen = true },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .testTag("tag_cloud_sort_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "Criterio de ordenación",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false }
                        ) {
                            TagSortCriterion.entries.forEach { criterion ->
                                val isSelected = sortCriterion == criterion
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = criterion.label,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    leadingIcon = {
                                        if (isSelected) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    },
                                    onClick = {
                                        sortCriterion = criterion
                                        sortMenuOpen = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Mayor a menor") },
                                leadingIcon = {
                                    if (sortDirection == SortDirection.DESCENDING) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                },
                                onClick = {
                                    sortDirection = SortDirection.DESCENDING
                                    sortMenuOpen = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Menor a mayor") },
                                leadingIcon = {
                                    if (sortDirection == SortDirection.ASCENDING) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                },
                                onClick = {
                                    sortDirection = SortDirection.ASCENDING
                                    sortMenuOpen = false
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            sortDirection = if (sortDirection == SortDirection.DESCENDING) {
                                SortDirection.ASCENDING
                            } else {
                                SortDirection.DESCENDING
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .testTag("tag_cloud_sort_direction_button")
                    ) {
                        Icon(
                            imageVector = if (sortDirection == SortDirection.DESCENDING) {
                                Icons.Default.ArrowDownward
                            } else {
                                Icons.Default.ArrowUpward
                            },
                            contentDescription = sortDirection.label,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Orden: ${sortCriterion.label} · ${sortDirection.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "tag_cloud_projects_header") {
                        Text(
                            text = "Proyectos (${sortedProjects.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (sortedProjects.isEmpty()) {
                        item(key = "tag_cloud_projects_empty") {
                            Text(
                                text = "No hay proyectos que coincidan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(sortedProjects, key = { "cloud_proj_${it.name}" }) { item ->
                            val tagKey = "+${item.name}"
                            val isPinned = pinnedTags.any { it.equals(tagKey, ignoreCase = true) }
                            TagMetricsRowCard(
                                label = "#${item.name}",
                                accentColor = getTagColor(item.name),
                                pendingTasks = item.pendingTaskCount,
                                pendingSubtasks = item.pendingSubtaskCount,
                                isPinned = isPinned,
                                showPinAction = showPinActions,
                                onTogglePin = { onTogglePinTag(tagKey) },
                                onClick = {
                                    onSelectTag(tagKey)
                                    onDismiss()
                                }
                            )
                        }
                    }

                    item(key = "tag_cloud_contexts_header") {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Contextos (${sortedContexts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (sortedContexts.isEmpty()) {
                        item(key = "tag_cloud_contexts_empty") {
                            Text(
                                text = "No hay contextos que coincidan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(sortedContexts, key = { "cloud_ctx_${it.name}" }) { item ->
                            val tagKey = "@${item.name}"
                            val isPinned = pinnedTags.any { it.equals(tagKey, ignoreCase = true) }
                            TagMetricsRowCard(
                                label = "@${item.name}",
                                accentColor = getTagColor(item.name),
                                pendingTasks = item.pendingTaskCount,
                                pendingSubtasks = item.pendingSubtaskCount,
                                isPinned = isPinned,
                                showPinAction = showPinActions,
                                onTogglePin = { onTogglePinTag(tagKey) },
                                onClick = {
                                    onSelectTag(tagKey)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TagMetricsRowCard(
    label: String,
    accentColor: Color,
    pendingTasks: Int,
    pendingSubtasks: Int,
    isPinned: Boolean,
    showPinAction: Boolean,
    onTogglePin: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = accentColor,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$pendingTasks tareas pendientes · $pendingSubtasks subtareas pendientes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showPinAction) {
                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Desanclar $label" else "Anclar $label",
                        tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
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

@Composable
fun AddSubtaskDialog(
    parentTask: TaskItem,
    availableProjects: List<String> = emptyList(),
    availableContexts: List<String> = emptyList(),
    availableMarkdownFiles: List<String> = emptyList(),
    onCreateMarkdownFile: (rawName: String, onCreated: (String) -> Unit) -> Unit = { _, _ -> },
    initialPanel: ComposerPanel = ComposerPanel.NONE,
    initialDetailsExpanded: Boolean = false,
    initialTriggerVoice: Boolean = false,
    initialTriggerImage: Boolean = false,
    onDismiss: () -> Unit,
    onAddSubtask: (String) -> Unit = {},
    onAddCustomSubtask: ((text: String, priority: String?, dueDate: String?, startTime: String?, endTime: String?) -> Unit)? = null
) {
    val cleanParentLabel = remember(parentTask.text) {
        parentTask.text
            .replace(Regex("""title:\[(.*?)\]\s*url:\[.*?\]""")) { it.groupValues[1] }
            .replace(Regex("""(?:favicon|image|audio):\[.*?\]"""), "")
            .replace(Regex("""\+id_[^\s]+"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .ifBlank { parentTask.text }
    }

    TaskBottomComposerSheet(
        headerLabel = null,
        subtaskParentLabel = cleanParentLabel,
        isSubtaskMode = true,
        initialPanel = initialPanel,
        initialDetailsExpanded = initialDetailsExpanded,
        initialTriggerVoice = initialTriggerVoice,
        initialTriggerImage = initialTriggerImage,
        availableProjects = availableProjects,
        availableContexts = availableContexts,
        availableMarkdownFiles = availableMarkdownFiles,
        onCreateMarkdownFile = onCreateMarkdownFile,
        onDismiss = onDismiss,
        onCreateTask = { rawText, priority, dueDate, startTime, endTime ->
            if (onAddCustomSubtask != null) {
                onAddCustomSubtask(rawText, priority, dueDate, startTime, endTime)
            } else {
                val fallbackLine = buildString {
                    if (!priority.isNullOrBlank()) append("($priority) ")
                    append(rawText.trim())
                    if (!dueDate.isNullOrBlank()) append(" due:$dueDate")
                    if (!startTime.isNullOrBlank()) append(" start:$startTime")
                    if (!endTime.isNullOrBlank()) append(" end:$endTime")
                }.trim()
                if (fallbackLine.isNotEmpty()) {
                    onAddSubtask(fallbackLine)
                }
            }
        }
    )
}

