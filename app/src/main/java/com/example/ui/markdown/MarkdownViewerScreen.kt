package com.example.ui.markdown

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TaskItem
import com.example.data.repository.TaskRepository
import com.example.ui.theme.LinkBlueDark
import com.example.ui.theme.LinkBlueLight
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkdownViewerScreen(
    filename: String,
    taskRepository: TaskRepository,
    onNavigateBack: () -> Unit,
    onFileDeleted: (String) -> Unit = {},
    onOpenLinkedTask: ((TaskItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workspaceController = LocalMarkdownWorkspaceHost.current?.controller
    val allTasks = workspaceController?.tasksProvider?.invoke() ?: emptyList()

    var contentField by remember { mutableStateOf(TextFieldValue("")) }
    var isEditing by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var showTaskLinkerDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var previewWikiTarget by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(filename) {
        isLoading = true
        isEditing = false
        val result = taskRepository.fetchMarkdownContent(filename)
        val loaded = result.getOrDefault("# $filename\n")
        contentField = TextFieldValue(
            text = loaded,
            selection = TextRange(loaded.length)
        )
        isLoading = false
    }

    val wikiQuery = remember(contentField, isEditing) {
        if (isEditing) MarkdownWikiLinkHelper.detectWikiLinkQuery(contentField) else null
    }
    val allLinkEntries = remember(allTasks) {
        MarkdownWikiLinkHelper.buildTaskLinkEntries(allTasks)
    }
    val wikiSuggestions = remember(wikiQuery, allLinkEntries) {
        if (wikiQuery == null) emptyList()
        else MarkdownWikiLinkHelper.filterTaskLinkEntries(allLinkEntries, wikiQuery.query).take(10)
    }

    fun saveContent(switchToViewAfter: Boolean) {
        scope.launch {
            isSaving = true
            val res = taskRepository.saveMarkdownContent(filename, contentField.text)
            isSaving = false
            if (res.isSuccess) {
                if (switchToViewAfter) isEditing = false
                workspaceController?.onRefreshMarkdownFiles?.invoke()
                Toast.makeText(context, "Archivo guardado en WebDAV", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    context,
                    "Error al guardar: ${res.exceptionOrNull()?.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = filename,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isEditing) "Modo Markdown" else "Modo vista",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    // Link task or subtask (Obsidian [[ ]] style)
                    IconButton(
                        enabled = !isLoading && !isDeleting,
                        onClick = { showTaskLinkerDialog = true },
                        modifier = Modifier.testTag("markdown_link_task_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = "Enlazar tarea o subtarea [[ ]]",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (isEditing) {
                        IconButton(
                            onClick = { isEditing = false },
                            modifier = Modifier.testTag("markdown_view_mode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = "Cambiar a modo vista"
                            )
                        }
                        IconButton(
                            enabled = !isSaving && !isDeleting,
                            onClick = { saveContent(switchToViewAfter = true) },
                            modifier = Modifier.testTag("markdown_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Save,
                                    contentDescription = "Guardar Markdown",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    } else {
                        IconButton(
                            enabled = !isLoading && !isDeleting,
                            onClick = { isEditing = true },
                            modifier = Modifier.testTag("markdown_edit_mode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Cambiar a modo Markdown",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    IconButton(
                        enabled = !isLoading && !isDeleting,
                        onClick = { showDeleteConfirmDialog = true },
                        modifier = Modifier.testTag("markdown_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Eliminar archivo Markdown",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else if (isEditing) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                ) {
                    OutlinedTextField(
                        value = contentField,
                        onValueChange = { contentField = it },
                        label = { Text("Contenido Markdown (escribe [[ para enlazar tarea)") },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("markdown_editor_input"),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 22.sp
                        )
                    )

                    if (wikiQuery != null) {
                        Surface(
                            tonalElevation = 4.dp,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (wikiQuery.query.isBlank()) {
                                            "Enlazar tarea o subtarea [[…]]"
                                        } else {
                                            "Coincidencias para [[${wikiQuery.query}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Ver todas",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { showTaskLinkerDialog = true }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }

                                if (wikiSuggestions.isEmpty()) {
                                    Text(
                                        text = "Sin tareas coincidentes",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                                    )
                                } else {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(wikiSuggestions, key = { it.task.id }) { entry ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .border(
                                                        1.dp,
                                                        MaterialTheme.colorScheme.outlineVariant,
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable {
                                                        contentField = MarkdownWikiLinkHelper.applyWikiLinkSuggestion(
                                                            value = contentField,
                                                            wikiQuery = wikiQuery,
                                                            taskLabel = entry.label
                                                        )
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (entry.isSubtask) {
                                                            Icons.Default.SubdirectoryArrowRight
                                                        } else {
                                                            Icons.Default.Link
                                                        },
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Column {
                                                        Text(
                                                            text = entry.label,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (entry.isSubtask && !entry.parentLabel.isNullOrBlank()) {
                                                            Text(
                                                                text = entry.parentLabel,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            }
                        }
                    } else {
                        Surface(
                            tonalElevation = 2.dp,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { showTaskLinkerDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Link,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("[[ Enlazar tarea / subtarea", fontSize = 12.sp)
                                }
                                Text(
                                    text = "Modo Markdown",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                MarkdownPreviewContent(
                    markdown = contentField.text,
                    onOpenUrl = { url -> openMarkdownUrl(context, url) },
                    onOpenWikiLink = { target -> previewWikiTarget = target },
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                )
            }
        }
    }

    if (showTaskLinkerDialog) {
        TaskWikiLinkPickerDialog(
            allTasks = allTasks,
            onSelectEntry = { entry ->
                val updated = MarkdownWikiLinkHelper.insertWikiLinkAtCursor(
                    value = contentField,
                    taskLabel = entry.label
                )
                contentField = updated
                if (!isEditing) {
                    scope.launch {
                        isSaving = true
                        val res = taskRepository.saveMarkdownContent(filename, updated.text)
                        isSaving = false
                        if (res.isSuccess) {
                            Toast.makeText(
                                context,
                                "Enlace [[${entry.label}]] añadido",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                "Error al guardar enlace: ${res.exceptionOrNull()?.message}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            },
            onDismiss = { showTaskLinkerDialog = false }
        )
    }

    previewWikiTarget?.let { target ->
        val matchedTask = remember(target, allTasks) {
            MarkdownWikiLinkHelper.findTaskForWikiLink(target, allTasks)
        }
        LinkedTaskPreviewDialog(
            targetText = target,
            matchedTask = matchedTask,
            allTasks = allTasks,
            onToggleComplete = { task ->
                workspaceController?.onToggleTaskCompleted?.invoke(task)
            },
            onGoToTask = { task ->
                if (onOpenLinkedTask != null) {
                    onOpenLinkedTask(task)
                } else {
                    workspaceController?.onOpenTaskInList?.invoke(task)
                    onNavigateBack()
                }
            },
            onDismiss = { previewWikiTarget = null }
        )
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isDeleting) showDeleteConfirmDialog = false },
            title = { Text("Eliminar archivo Markdown") },
            text = {
                Text("¿Seguro que quieres eliminar \"$filename\" del servidor WebDAV? Se quitarán los enlaces a este archivo en las tareas.")
            },
            confirmButton = {
                Button(
                    enabled = !isDeleting,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        scope.launch {
                            isDeleting = true
                            val res = workspaceController?.onDeleteMarkdownFile?.invoke(filename)
                                ?: taskRepository.deleteMarkdownFile(filename)
                            isDeleting = false
                            showDeleteConfirmDialog = false
                            if (res.isSuccess) {
                                onFileDeleted(filename)
                                onNavigateBack()
                            } else {
                                Toast.makeText(
                                    context,
                                    "No se pudo eliminar: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                ) {
                    Text(if (isDeleting) "Eliminando…" else "Eliminar")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = { showDeleteConfirmDialog = false }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class CodeBlock(val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class TaskItemBlock(val checked: Boolean, val text: String) : MdBlock
    data class BulletItem(val marker: String, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data object Divider : MdBlock
}

@Composable
private fun MarkdownPreviewContent(
    markdown: String,
    onOpenUrl: (String) -> Unit,
    onOpenWikiLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val linkColor = if (isDark) LinkBlueDark else LinkBlueLight
    val wikiColor = MaterialTheme.colorScheme.primary
    val wikiBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    val codeBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)

    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (blocks.isEmpty()) {
            Text(
                text = "Documento vacío. Pulsa el icono de editar para escribir contenido Markdown.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                            2 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            3 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        }
                        Column(modifier = Modifier.fillMaxWidth().padding(top = if (block.level <= 2) 6.dp else 2.dp)) {
                            Text(
                                text = parseInlineMarkdown(block.text, linkColor, wikiColor, wikiBg, codeBg, onOpenUrl, onOpenWikiLink),
                                style = style,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (block.level <= 2) {
                                Spacer(modifier = Modifier.height(4.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }

                    is MdBlock.Divider -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    is MdBlock.CodeBlock -> {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = codeBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        ) {
                            Text(
                                text = block.code,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 19.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }
                    }

                    is MdBlock.Quote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = parseInlineMarkdown(block.text, linkColor, wikiColor, wikiBg, codeBg, onOpenUrl, onOpenWikiLink),
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    is MdBlock.TaskItemBlock -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (block.checked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = if (block.checked) "Completada" else "Pendiente",
                                tint = if (block.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp).size(18.dp)
                            )
                            Text(
                                text = parseInlineMarkdown(block.text, linkColor, wikiColor, wikiBg, codeBg, onOpenUrl, onOpenWikiLink),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (block.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.BulletItem -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = block.marker,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = parseInlineMarkdown(block.text, linkColor, wikiColor, wikiBg, codeBg, onOpenUrl, onOpenWikiLink),
                                style = MaterialTheme.typography.bodyLarge,
                                lineHeight = 24.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.Paragraph -> {
                        Text(
                            text = parseInlineMarkdown(block.text, linkColor, wikiColor, wikiBg, codeBg, onOpenUrl, onOpenWikiLink),
                            style = MaterialTheme.typography.bodyLarge,
                            lineHeight = 24.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

private fun parseMarkdownBlocks(markdown: String): List<MdBlock> {
    val lines = markdown.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MdBlock>()
    val paragraphBuffer = mutableListOf<String>()
    var inCodeBlock = false
    val codeBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(paragraphBuffer.joinToString("\n")))
            paragraphBuffer.clear()
        }
    }

    for (rawLine in lines) {
        val trimmed = rawLine.trim()
        if (trimmed.startsWith("```")) {
            flushParagraph()
            if (inCodeBlock) {
                blocks.add(MdBlock.CodeBlock(codeBuffer.joinToString("\n")))
                codeBuffer.clear()
                inCodeBlock = false
            } else {
                inCodeBlock = true
            }
            continue
        }

        if (inCodeBlock) {
            codeBuffer.add(rawLine)
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            continue
        }

        val headingMatch = Regex("""^(#{1,6})\s+(.+)$""").find(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks.add(
                MdBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2].trim()
                )
            )
            continue
        }

        if (trimmed.matches(Regex("""^([-*_])\1{2,}$"""))) {
            flushParagraph()
            blocks.add(MdBlock.Divider)
            continue
        }

        if (trimmed.startsWith(">")) {
            flushParagraph()
            blocks.add(MdBlock.Quote(trimmed.removePrefix(">").trimStart()))
            continue
        }

        val checkboxMatch = Regex("""^[-*]\s+\[([ xX])\]\s+(.*)$""").find(trimmed)
        if (checkboxMatch != null) {
            flushParagraph()
            blocks.add(
                MdBlock.TaskItemBlock(
                    checked = checkboxMatch.groupValues[1].equals("x", ignoreCase = true),
                    text = checkboxMatch.groupValues[2]
                )
            )
            continue
        }

        val bulletMatch = Regex("""^[-*+]\s+(.+)$""").find(trimmed)
        if (bulletMatch != null) {
            flushParagraph()
            blocks.add(MdBlock.BulletItem("•", bulletMatch.groupValues[1]))
            continue
        }

        val numberedMatch = Regex("""^(\d+\.)\s+(.+)$""").find(trimmed)
        if (numberedMatch != null) {
            flushParagraph()
            blocks.add(MdBlock.BulletItem(numberedMatch.groupValues[1], numberedMatch.groupValues[2]))
            continue
        }

        paragraphBuffer.add(rawLine.trimEnd())
    }

    if (inCodeBlock && codeBuffer.isNotEmpty()) {
        blocks.add(MdBlock.CodeBlock(codeBuffer.joinToString("\n")))
    }
    flushParagraph()
    return blocks
}

private fun parseInlineMarkdown(
    text: String,
    linkColor: Color,
    wikiColor: Color,
    wikiBg: Color,
    codeBg: Color,
    onOpenUrl: (String) -> Unit,
    onOpenWikiLink: (String) -> Unit
): AnnotatedString = buildAnnotatedString {
    val tokenRegex = Regex(
        """`([^`]+)`|\[\[([^\[\]]+)\]\]|\*\*([^*]+)\*\*|__([^_]+)__|~~([^~]+)~~|(?<!!)\[([^\]]+)\]\((https?://[^)\s]+)\)|\*([^*]+)\*|(?<!\w)_([^_]+)_(?!\w)|(https?://[^\s)\]]+)"""
    )
    val linkStyle = TextLinkStyles(
        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
    )
    val wikiStyle = TextLinkStyles(
        style = SpanStyle(
            color = wikiColor,
            fontWeight = FontWeight.SemiBold,
            background = wikiBg,
            textDecoration = TextDecoration.Underline
        )
    )

    var lastIdx = 0
    tokenRegex.findAll(text).forEach { match ->
        val start = match.range.first
        if (start > lastIdx) {
            append(text.substring(lastIdx, start))
        }
        val inlineCode = match.groupValues[1]
        val wikiInside = match.groupValues[2]
        val boldStars = match.groupValues[3]
        val boldUnders = match.groupValues[4]
        val strike = match.groupValues[5]
        val linkLabel = match.groupValues[6]
        val linkUrl = match.groupValues[7]
        val italicStars = match.groupValues[8]
        val italicUnders = match.groupValues[9]
        val bareUrl = match.groupValues[10]

        when {
            inlineCode.isNotEmpty() -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg,
                        fontSize = 13.sp
                    )
                ) {
                    append(" $inlineCode ")
                }
            }
            wikiInside.isNotEmpty() -> {
                val (target, display) = MarkdownWikiLinkHelper.parseWikiLinkTargetAndDisplay(wikiInside)
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "wikilink:$target",
                        styles = wikiStyle,
                        linkInteractionListener = LinkInteractionListener { onOpenWikiLink(target) }
                    )
                ) {
                    append(" [[$display]] ")
                }
            }
            boldStars.isNotEmpty() || boldUnders.isNotEmpty() -> {
                val content = boldStars.ifEmpty { boldUnders }
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(content)
                }
            }
            strike.isNotEmpty() -> {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(strike)
                }
            }
            linkUrl.isNotEmpty() -> {
                withLink(
                    LinkAnnotation.Url(
                        url = linkUrl,
                        styles = linkStyle,
                        linkInteractionListener = LinkInteractionListener { onOpenUrl(linkUrl) }
                    )
                ) {
                    append(linkLabel)
                }
            }
            italicStars.isNotEmpty() || italicUnders.isNotEmpty() -> {
                val content = italicStars.ifEmpty { italicUnders }
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(content)
                }
            }
            bareUrl.isNotEmpty() -> {
                withLink(
                    LinkAnnotation.Url(
                        url = bareUrl,
                        styles = linkStyle,
                        linkInteractionListener = LinkInteractionListener { onOpenUrl(bareUrl) }
                    )
                ) {
                    append(bareUrl)
                }
            }
        }
        lastIdx = match.range.last + 1
    }

    if (lastIdx < text.length) {
        append(text.substring(lastIdx))
    }
}

private fun openMarkdownUrl(context: Context, rawUrl: String) {
    val url = rawUrl.trim()
    if (url.isBlank()) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
