package com.example.ui.tasks.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ForkRight
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.audio.GlobalVoiceAudioPlayer
import com.example.audio.VoiceAudioStorage
import com.example.data.model.TaskItem
import com.example.data.model.TodoTxtParser
import com.example.data.remote.LinkMetadataExtractor
import com.example.image.TaskImageStorage
import com.example.stt.TranscriptionEngine
import com.example.stt.TranscriptionProgress
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.ui.theme.LinkBlueDark
import com.example.ui.theme.LinkBlueLight
import com.example.ui.theme.PriorityA
import com.example.ui.theme.PriorityB
import com.example.ui.theme.PriorityC
import com.example.ui.theme.PriorityNone
import com.example.ui.theme.TaskCardDark
import com.example.ui.theme.TaskCardLight
import com.example.ui.theme.getTagColor

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TaskItemRow(
    task: TaskItem,
    subtasks: List<TaskItem>,
    isSubtaskRow: Boolean = false,
    isMaximizedHeader: Boolean = false,
    isExpanded: Boolean = false,
    isDragging: Boolean = false,
    dragHandleModifier: Modifier = Modifier,
    isTracking: Boolean = false,
    trackingSeconds: Long = 0L,
    showImages: Boolean = true,
    showFavicons: Boolean = true,
    availableProjects: List<String> = emptyList(),
    availableContexts: List<String> = emptyList(),
    onToggleComplete: () -> Unit,
    onToggleExpand: () -> Unit,
    onOpenSubtaskFocus: () -> Unit,
    onQuickAddSubtask: () -> Unit = {},
    onCopyTask: () -> Unit = {},
    onEditTask: () -> Unit,
    onDeleteTask: () -> Unit,
    onReschedule: () -> Unit,
    onSetPriority: (String?) -> Unit,
    onSetProject: (String?) -> Unit,
    onSetContext: (String?) -> Unit,
    onToggleTimeTracker: () -> Unit,
    onOpenMarkdownFile: (String) -> Unit,
    onEnsureLocalImage: (suspend (String) -> File?)? = null,
    activeTranscriptions: Map<String, TranscriptionProgress> = emptyMap(),
    transcriptRevision: Int = 0,
    onTranscribeAudio: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var actionsOpen by remember { mutableStateOf(false) }
    var priorityMenuOpen by remember { mutableStateOf(false) }
    var projectMenuOpen by remember { mutableStateOf(false) }
    var contextMenuOpen by remember { mutableStateOf(false) }

    val todayStr = remember { TodoTxtParser.getTodayString() }
    val isOverdue = remember(task.dueDate) { task.isOverdue(todayStr) }
    val media = remember(task.text) { extractTaskMedia(task.text) }
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val linkColor = if (isDarkTheme) LinkBlueDark else LinkBlueLight

    val priorityColor = when (task.priority) {
        "A" -> PriorityA
        "B" -> PriorityB
        "C" -> PriorityC
        else -> PriorityNone
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isMergingSubtaskAudios by remember { mutableStateOf(false) }
    val subtaskAudioPaths = remember(subtasks) {
        subtasks.mapNotNull { sub -> extractTaskMedia(sub.text).audioPath }
    }

    val cardBackground = when {
        isDragging -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)
        isSubtaskRow -> Color.Transparent
        isDarkTheme -> TaskCardDark
        else -> TaskCardLight
    }

    Surface(
        shape = if (isSubtaskRow) RoundedCornerShape(8.dp) else RoundedCornerShape(14.dp),
        color = cardBackground,
        tonalElevation = if (isDragging) 6.dp else 0.dp,
        shadowElevation = if (isDragging) 8.dp else 0.dp,
        border = if (isDragging) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier
            .fillMaxWidth()
            .then(if (!isSubtaskRow) Modifier.padding(vertical = 4.dp) else Modifier)
            .clip(if (isSubtaskRow) RoundedCornerShape(8.dp) else RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = {
                    when {
                        !isSubtaskRow && !isMaximizedHeader -> onOpenSubtaskFocus()
                        isMaximizedHeader && !task.isCompleted -> actionsOpen = !actionsOpen
                        isSubtaskRow -> onEditTask()
                    }
                },
                onDoubleClick = onEditTask
            )
            .testTag(if (isSubtaskRow) "subtask_item_card_${task.id}" else "task_item_card_${task.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (isSubtaskRow) 4.dp else 12.dp,
                    vertical = if (isSubtaskRow) 6.dp else 12.dp
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                if (!isMaximizedHeader) {
                    Box(
                        modifier = dragHandleModifier
                            .padding(end = 4.dp)
                            .size(width = 24.dp, height = 26.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DragIndicator,
                            contentDescription = "Arrastrar para reordenar",
                            tint = if (isDragging) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Priority circular checkbox
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, end = 10.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (task.isCompleted) priorityColor else priorityColor.copy(alpha = 0.08f))
                        .border(1.5.dp, priorityColor, CircleShape)
                        .clickable(onClick = onToggleComplete),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.isCompleted) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Completada",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                // Task Content Area
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        // Parsed text and media representation
                        val annotatedText = remember(task.text, task.isCompleted, showImages, linkColor) {
                            buildTaskAnnotatedString(
                                text = task.text,
                                showImages = showImages,
                                linkColor = linkColor,
                                onOpenUrl = { url -> openUrlInBrowser(context, url) }
                            )
                        }

                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showFavicons && media.faviconUrl != null) {
                                AsyncImage(
                                    model = media.faviconUrl,
                                    contentDescription = "Favicon",
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .then(
                                            if (!media.linkUrl.isNullOrBlank()) {
                                                Modifier.clickable { openUrlInBrowser(context, media.linkUrl) }
                                            } else Modifier
                                        )
                                )
                            }

                            Text(
                                text = annotatedText,
                                style = if (isMaximizedHeader) {
                                    MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        lineHeight = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (task.isCompleted) {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                } else {
                                    MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = if (isSubtaskRow) 14.sp else 15.sp,
                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (task.isCompleted) {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Quick actions on row right: maximize (first icon right of text), "+", copy, and dropdown
                        if (!task.isCompleted && !isSubtaskRow) {
                            val rotation by animateFloatAsState(targetValue = if (actionsOpen) 180f else 0f, label = "chevron")
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (!isMaximizedHeader) {
                                    IconButton(
                                        onClick = onOpenSubtaskFocus,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .testTag("task_maximize_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.OpenInFull,
                                            contentDescription = "Maximizar tarea y subtareas",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = onQuickAddSubtask,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "Añadir subtarea rápida",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = onCopyTask,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = "Copiar tarea y subtareas",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { actionsOpen = !actionsOpen },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Más acciones",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.rotate(rotation)
                                    )
                                }
                            }
                        } else if (isSubtaskRow) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = onCopyTask,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Copiar subtarea",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onEditTask,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Editar subtarea",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onDeleteTask,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Eliminar subtarea",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        } else if (task.isCompleted && !isSubtaskRow) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (!isMaximizedHeader) {
                                    IconButton(
                                        onClick = onOpenSubtaskFocus,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .testTag("task_maximize_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.OpenInFull,
                                            contentDescription = "Maximizar tarea y subtareas",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onCopyTask,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Copiar tarea y subtareas",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Markdown Links & Badges
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Due date badge
                        if (!task.dueDate.isNullOrEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable(onClick = onReschedule)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarToday,
                                    contentDescription = null,
                                    tint = if (isOverdue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = task.dueDate,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (isOverdue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isOverdue) FontWeight.Bold else FontWeight.Normal
                                    )
                                )
                            }
                        }

                        // Subtasks badge + Maximize button right next to it
                        if (subtasks.isNotEmpty()) {
                            val completedCount = subtasks.count { it.isCompleted }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(onClick = onToggleExpand)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ForkRight,
                                    contentDescription = "Subtareas",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "$completedCount/${subtasks.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                            if (!isMaximizedHeader && !isSubtaskRow) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable(onClick = onOpenSubtaskFocus)
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.OpenInFull,
                                        contentDescription = "Maximizar tarea y ver subtareas a pantalla completa",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }

                        // Merge & Share all subtask audios into one audio file
                        if (!isSubtaskRow && subtaskAudioPaths.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f))
                                    .clickable(enabled = !isMergingSubtaskAudios) {
                                        scope.launch {
                                            isMergingSubtaskAudios = true
                                            VoiceAudioStorage.mergeAndShareAudioFiles(context, subtaskAudioPaths)
                                            isMergingSubtaskAudios = false
                                        }
                                    }
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                if (isMergingSubtaskAudios) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(12.dp),
                                        strokeWidth = 1.8.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = "Compartir audios de subtareas en uno",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (subtaskAudioPaths.size > 1) {
                                        "Unir audios (${subtaskAudioPaths.size})"
                                    } else {
                                        "Audio subtarea"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }

                        // Spent time badge
                        if (task.spentMinutes > 0 || isTracking) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isTracking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = if (isTracking) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isTracking) formatElapsed(trackingSeconds) else task.formattedSpentTime,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (isTracking) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }

                        // Projects tags
                        task.projects.filter { !it.startsWith("id_") }.forEach { proj ->
                            Text(
                                text = "#$proj",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = getTagColor(proj),
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }

                        // Context tags
                        task.contexts.forEach { ctx ->
                            Text(
                                text = "@$ctx",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = getTagColor(ctx)
                                )
                            )
                        }

                        // Markdown attachments
                        task.mdLinks.forEach { md ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { onOpenMarkdownFile(md) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = linkColor,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = md,
                                    style = MaterialTheme.typography.labelSmall.copy(color = linkColor)
                                )
                            }
                        }
                    }

                    // Audio attachment player, transcribe & share (applies to both tasks and subtasks)
                    if (media.audioPath != null) {
                        TaskAudioAttachmentRow(
                            audioPath = media.audioPath,
                            activeTranscriptionProgress = activeTranscriptions[media.audioPath],
                            transcriptRevision = transcriptRevision,
                            onTranscribeClick = onTranscribeAudio,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }

                    // Local WebDAV-synced /imagen/ attachment preview, share & zoom (applies to both tasks and subtasks)
                    if (media.localImagePath != null) {
                        TaskLocalImageAttachmentRow(
                            imagePath = media.localImagePath,
                            onEnsureLocalImage = onEnsureLocalImage,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }

                    // Task remote URL image preview (if showImages is enabled)
                    if (showImages && media.imageUrl != null) {
                        val targetBrowserUrl = media.linkUrl ?: media.imageUrl
                        val isYouTube = LinkMetadataExtractor.extractYouTubeVideoId(targetBrowserUrl) != null
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                .clickable { openUrlInBrowser(context, targetBrowserUrl) },
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = media.imageUrl,
                                contentDescription = if (isYouTube) "Miniatura de vídeo de YouTube" else "Previsualización del enlace",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp)
                            )
                            if (isYouTube) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Reproducir vídeo",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Expandable Action Toolbar
            AnimatedVisibility(visible = actionsOpen && !task.isCompleted && !isSubtaskRow) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 32.dp, top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Priority dropdown
                        Box {
                            Text(
                                text = task.priority?.let { "($it)" } ?: "(P)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = priorityColor,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { priorityMenuOpen = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                            DropdownMenu(
                                expanded = priorityMenuOpen,
                                onDismissRequest = { priorityMenuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("(A) Alta", color = PriorityA) },
                                    onClick = { onSetPriority("A"); priorityMenuOpen = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("(B) Media", color = PriorityB) },
                                    onClick = { onSetPriority("B"); priorityMenuOpen = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("(C) Baja", color = PriorityC) },
                                    onClick = { onSetPriority("C"); priorityMenuOpen = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Sin prioridad", color = PriorityNone) },
                                    onClick = { onSetPriority(null); priorityMenuOpen = false }
                                )
                            }
                        }

                        // Project picker
                        Box {
                            IconButton(onClick = { projectMenuOpen = true }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Folder, contentDescription = "Proyecto", tint = PriorityB, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(
                                expanded = projectMenuOpen,
                                onDismissRequest = { projectMenuOpen = false }
                            ) {
                                availableProjects.filter { !it.startsWith("id_") }.sorted().forEach { proj ->
                                    DropdownMenuItem(
                                        text = { Text("#$proj", color = getTagColor(proj)) },
                                        onClick = { onSetProject(proj); projectMenuOpen = false }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Quitar proyecto") },
                                    onClick = { onSetProject(null); projectMenuOpen = false }
                                )
                            }
                        }

                        // Context picker
                        Box {
                            IconButton(onClick = { contextMenuOpen = true }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Label, contentDescription = "Etiqueta", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(
                                expanded = contextMenuOpen,
                                onDismissRequest = { contextMenuOpen = false }
                            ) {
                                availableContexts.sorted().forEach { ctx ->
                                    DropdownMenuItem(
                                        text = { Text("@$ctx", color = getTagColor(ctx)) },
                                        onClick = { onSetContext(ctx); contextMenuOpen = false }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Quitar etiqueta") },
                                    onClick = { onSetContext(null); contextMenuOpen = false }
                                )
                            }
                        }

                        // Quick Add Subtask (+)
                        IconButton(onClick = onQuickAddSubtask, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Add, contentDescription = "Añadir subtarea rápida", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }

                        // Subtasks toggle button followed immediately on its right by Maximize button
                        if (subtasks.isNotEmpty()) {
                            IconButton(onClick = onToggleExpand, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    Icons.Outlined.ForkRight,
                                    contentDescription = if (isExpanded) "Ocultar subtareas" else "Ver subtareas",
                                    tint = if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (!isMaximizedHeader) {
                            IconButton(onClick = onOpenSubtaskFocus, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    Icons.Outlined.OpenInFull,
                                    contentDescription = "Maximizar tarea y subtareas a pantalla completa",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Copy task and subtasks as plain text
                        IconButton(onClick = onCopyTask, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Outlined.ContentCopy,
                                contentDescription = "Copiar tarea y subtareas",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }

                        // Merge & Share all subtask audios button in toolbar
                        if (subtaskAudioPaths.isNotEmpty()) {
                            IconButton(
                                enabled = !isMergingSubtaskAudios,
                                onClick = {
                                    scope.launch {
                                        isMergingSubtaskAudios = true
                                        VoiceAudioStorage.mergeAndShareAudioFiles(context, subtaskAudioPaths)
                                        isMergingSubtaskAudios = false
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Compartir todos los audios de subtareas en uno",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Edit
                        IconButton(onClick = onEditTask, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }

                        // Delete
                        IconButton(onClick = onDeleteTask, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Time Tracker
                        IconButton(
                            onClick = onToggleTimeTracker,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (isTracking) MaterialTheme.colorScheme.primary else Color.Transparent)
                        ) {
                            Icon(
                                imageVector = if (isTracking) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = if (isTracking) "Detener" else "Iniciar",
                                tint = if (isTracking) Color.White else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatElapsed(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "${h}h ${m}m ${s}s" else "${m}m ${s}s"
}

private fun openUrlInBrowser(context: Context, rawUrl: String) {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return
    val safeUrl = if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        trimmed
    } else {
        "https://$trimmed"
    }
    runCatching {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
        val chooserIntent = Intent.createChooser(viewIntent, "Abrir enlace con…").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooserIntent)
    }.onFailure {
        runCatching {
            val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }
}

private fun buildTaskAnnotatedString(
    text: String,
    showImages: Boolean,
    linkColor: Color,
    onOpenUrl: (String) -> Unit
) = buildAnnotatedString {
    var clean = text
        .replace(Regex("""title:\[(.*?)\]\s*url:\[(.*?)\](?:\s*favicon:\[(.*?)\])?(?:\s*image:\[(.*?)\])?""")) { match ->
            val title = match.groupValues[1].ifBlank { match.groupValues[2] }
            val url = match.groupValues[2]
            "[$title]($url)"
        }
        .replace(Regex("""favicon:\[.*?\]"""), "")
        .replace(Regex("""image:\[.*?\]"""), "")
        .replace(Regex("""audio:\[.*?\]"""), "")
        .replace(Regex("""due:\S+"""), "")
        .replace(Regex("""rec:\S+"""), "")
        .replace(Regex("""start:\d{2}:\d{2}"""), "")
        .replace(Regex("""end:\d{2}:\d{2}"""), "")
        .replace(Regex("""spent:\S+"""), "")
        .replace(Regex("""\[[a-zA-Z0-9_\-.]+\.md\]"""), "")

    // If preview image is rendered separately, strip markdown image syntax ![alt](url)
    if (showImages) {
        clean = clean.replace(Regex("""!\[[^\]]*\]\((https?://[^)\s]+)\)"""), "")
    } else {
        clean = clean.replace(Regex("""!\[([^\]]*)\]\((https?://[^)\s]+)\)""")) { match ->
            val alt = match.groupValues[1].ifBlank { match.groupValues[2] }
            "[$alt](${match.groupValues[2]})"
        }
    }

    // Strip standalone todo.txt +project and @context tags without touching URLs
    clean = clean
        .replace(Regex("""(^|\s)\+(?!/)[^\s/()\[\]]+"""), "$1")
        .replace(Regex("""(^|\s)@(?!/)[^\s/()\[\]]+"""), "$1")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()

    // Match either markdown links [Title](url) or bare http(s):// URLs
    val combinedLinkRegex = Regex("""\[([^\]]+)\]\((https?://[^)\s]+)\)|(https?://[^\s)\]]+)""", RegexOption.IGNORE_CASE)
    val linkStyle = TextLinkStyles(
        style = SpanStyle(
            color = linkColor,
            textDecoration = TextDecoration.None
        )
    )

    var lastIndex = 0
    combinedLinkRegex.findAll(clean).forEach { match ->
        val range = match.range
        if (range.first > lastIndex) {
            append(clean.substring(lastIndex, range.first))
        }
        val mdTitle = match.groupValues[1]
        val mdUrl = match.groupValues[2]
        val bareUrl = match.groupValues[3]

        val displayLabel = if (mdUrl.isNotEmpty()) mdTitle else bareUrl
        val targetUrl = if (mdUrl.isNotEmpty()) mdUrl else bareUrl

        withLink(
            LinkAnnotation.Url(
                url = targetUrl,
                styles = linkStyle,
                linkInteractionListener = LinkInteractionListener {
                    onOpenUrl(targetUrl)
                }
            )
        ) {
            append(displayLabel)
        }
        lastIndex = range.last + 1
    }
    if (lastIndex < clean.length) {
        append(clean.substring(lastIndex))
    }
}

data class TaskMedia(
    val linkUrl: String? = null,
    val faviconUrl: String? = null,
    val imageUrl: String? = null,
    val localImagePath: String? = null,
    val audioPath: String? = null
)

@Composable
internal fun TaskAudioAttachmentRow(
    audioPath: String,
    activeTranscriptionProgress: TranscriptionProgress? = null,
    transcriptRevision: Int = 0,
    onTranscribeClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playbackState by GlobalVoiceAudioPlayer.state.collectAsStateWithLifecycle()
    val isThisActive = playbackState.activeAudioRef == audioPath
    val isPlaying = isThisActive && playbackState.isPlaying

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            GlobalVoiceAudioPlayer.refreshProgress()
            delay(200L)
        }
    }

    val audioFile = remember(audioPath) { VoiceAudioStorage.resolveAudioFile(context, audioPath) }
    val fileExists = audioFile.exists() && audioFile.length() > 0L
    val fileLabel = remember(audioPath) { audioPath.substringAfterLast('/') }
    val existingTranscript = remember(audioPath, transcriptRevision) {
        TranscriptionEngine.readExistingTranscript(context, audioPath)
    }
    var showTranscriptDialog by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { GlobalVoiceAudioPlayer.togglePlayPause(context, audioPath) },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pausar audio" else "Reproducir audio",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                activeTranscriptionProgress?.isRunning == true ->
                                    activeTranscriptionProgress.statusMessage
                                !fileExists -> "$fileLabel (no local)"
                                isThisActive && playbackState.durationMs > 0 ->
                                    "${formatAudioMillis(playbackState.positionMs)} / ${formatAudioMillis(playbackState.durationMs)}"
                                else -> "Audio · $fileLabel"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (activeTranscriptionProgress?.isRunning == true) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val pct = activeTranscriptionProgress.percent
                        if (pct != null) {
                            LinearProgressIndicator(
                                progress = { (pct.coerceIn(0, 100)) / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    } else if (isThisActive && playbackState.durationMs > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = {
                                (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat())
                                    .coerceIn(0f, 1f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                }

                if (onTranscribeClick != null) {
                    val isBusy = activeTranscriptionProgress?.isRunning == true
                    if (isBusy) {
                        Box(
                            modifier = Modifier.size(34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onTranscribeClick(audioPath) }
                                .testTag("transcribe_audio_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TextSnippet,
                                    contentDescription = "Transcribir audio",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Transcribir",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = { VoiceAudioStorage.shareAudioFile(context, audioPath) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Compartir archivo de audio",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (existingTranscript != null) {
                val (txtFile, txtContent) = existingTranscript
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showTranscriptDialog = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = txtContent.replace('\n', ' '),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Ver .txt",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (showTranscriptDialog) {
                    TranscriptViewerDialog(
                        fileName = txtFile.name,
                        transcriptText = txtContent,
                        onRetranscribe = onTranscribeClick?.let { cb -> { cb(audioPath) } },
                        onDismiss = { showTranscriptDialog = false }
                    )
                }
            }
        }
    }
}

private fun formatAudioMillis(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return "$m:${s.toString().padStart(2, '0')}"
}

@Composable
internal fun TaskLocalImageAttachmentRow(
    imagePath: String,
    onEnsureLocalImage: (suspend (String) -> File?)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var resolvedFile by remember(imagePath) {
        mutableStateOf(
            TaskImageStorage.resolveImageFile(context, imagePath)
                .takeIf { it.exists() && it.length() > 0L }
        )
    }
    var isDownloading by remember(imagePath) { mutableStateOf(false) }
    var showFullPreview by remember { mutableStateOf(false) }

    LaunchedEffect(imagePath) {
        val current = TaskImageStorage.resolveImageFile(context, imagePath)
        if (current.exists() && current.length() > 0L) {
            resolvedFile = current
        } else if (onEnsureLocalImage != null) {
            isDownloading = true
            val downloaded = onEnsureLocalImage(imagePath)
            isDownloading = false
            if (downloaded != null && downloaded.exists() && downloaded.length() > 0L) {
                resolvedFile = downloaded
            }
        }
    }

    val fileLabel = remember(imagePath) { imagePath.substringAfterLast('/') }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = resolvedFile != null) { showFullPreview = true }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        resolvedFile != null -> {
                            AsyncImage(
                                model = resolvedFile,
                                contentDescription = "Miniatura de imagen adjunta",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        isDownloading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                resolvedFile != null -> "Imagen · $fileLabel"
                                isDownloading -> "Descargando $fileLabel…"
                                else -> "$fileLabel (no local)"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (resolvedFile != null) {
                        Text(
                            text = "Toca para ampliar",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = { TaskImageStorage.shareImageFile(context, imagePath) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Compartir imagen",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    if (showFullPreview && resolvedFile != null) {
        Dialog(
            onDismissRequest = { showFullPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = fileLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            IconButton(onClick = { TaskImageStorage.shareImageFile(context, imagePath) }) {
                                Icon(Icons.Default.Share, contentDescription = "Compartir imagen")
                            }
                            IconButton(onClick = { showFullPreview = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Cerrar")
                            }
                        }
                    }
                    AsyncImage(
                        model = resolvedFile,
                        contentDescription = "Imagen completa",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 520.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

fun extractTaskMedia(rawText: String): TaskMedia {
    var link: String? = null
    var fav: String? = null
    var img: String? = null
    var localImg: String? = null
    val audio = Regex("""audio:\[(.*?)\]""").find(rawText)?.groupValues?.getOrNull(1)
        ?.takeIf { it.isNotBlank() && it != "undefined" }

    // 1. Complex format: title:[...] url:[...] favicon:[...] image:[...]
    val complexRegex = Regex("""title:\[(.*?)\]\s*url:\[(.*?)\](?:\s*favicon:\[(.*?)\])?(?:\s*image:\[(.*?)\])?""")
    val complexMatch = complexRegex.find(rawText)
    if (complexMatch != null) {
        val u = complexMatch.groupValues.getOrNull(2)
        val f = complexMatch.groupValues.getOrNull(3)
        val i = complexMatch.groupValues.getOrNull(4)
        if (!u.isNullOrBlank() && u != "undefined") link = u
        if (!f.isNullOrBlank() && f != "undefined") fav = f
        if (!i.isNullOrBlank() && i != "undefined") {
            if (TaskImageStorage.isLocalImageRef(i)) localImg = i.trim() else img = i
        }
    }

    // 2. favicon:[url]
    if (fav == null) {
        val favRegex = Regex("""favicon:\[(.*?)\]""")
        fav = favRegex.find(rawText)?.groupValues?.get(1)?.takeIf { it.isNotBlank() && it != "undefined" }
    }

    // 3. image:[url or local imagen/...]
    if (img == null || localImg == null) {
        val imgRegex = Regex("""image:\[(.*?)\]""")
        imgRegex.findAll(rawText).forEach { match ->
            val candidate = match.groupValues.getOrNull(1)?.trim()
            if (!candidate.isNullOrBlank() && candidate != "undefined") {
                if (TaskImageStorage.isLocalImageRef(candidate)) {
                    if (localImg == null) localImg = candidate
                } else if (img == null) {
                    img = candidate
                }
            }
        }
    }

    // 4. Markdown image: ![alt](url)
    if (img == null) {
        val mdImgRegex = Regex("""!\[[^\]]*\]\((https?://[^)\s]+)\)""")
        img = mdImgRegex.find(rawText)?.groupValues?.get(1)
    }

    // 5. Markdown link: [title](url) (ignoring ![alt](url))
    if (link == null) {
        val mdLinkRegex = Regex("""(?<!!)\[[^\]]+\]\((https?://[^)\s]+)\)""")
        link = mdLinkRegex.find(rawText)?.groupValues?.get(1)
    }

    // 6. Direct image extension url
    if (img == null) {
        val directImgRegex = Regex("""(https?://\S+\.(?:png|jpg|jpeg|gif|webp))""", RegexOption.IGNORE_CASE)
        img = directImgRegex.find(rawText)?.groupValues?.get(1)
    }

    // 7. Bare URL fallback for linkUrl
    if (link == null) {
        val bareUrlRegex = Regex("""https?://[^\s)\]]+""", RegexOption.IGNORE_CASE)
        link = bareUrlRegex.findAll(rawText)
            .map { it.value }
            .firstOrNull { it != fav && it != img }
    }

    // 8. YouTube thumbnail fallback when link is a YouTube video without explicit image:[...]
    if (img == null && link != null) {
        val ytId = LinkMetadataExtractor.extractYouTubeVideoId(link)
        if (ytId != null) {
            img = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"
        }
    }

    // 9. Favicon fallback from link URL domain
    if (fav == null && link != null) {
        val hostRegex = Regex("""https?://([^/\s)]+)""", RegexOption.IGNORE_CASE)
        val domain = hostRegex.find(link)?.groupValues?.get(1)
        if (!domain.isNullOrBlank()) {
            fav = "https://www.google.com/s2/favicons?domain=$domain&sz=64"
        }
    }

    return TaskMedia(
        linkUrl = link,
        faviconUrl = fav,
        imageUrl = img,
        localImagePath = localImg,
        audioPath = audio
    )
}
