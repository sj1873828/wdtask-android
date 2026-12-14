package com.example.ui.tasks.components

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ForkRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.VoiceAudioStorage
import com.example.data.model.TaskItem
import com.example.data.repository.TaskRepositoryImpl
import com.example.stt.TranscriptionEngine
import com.example.stt.TranscriptionProgress
import com.example.ui.theme.PriorityA
import com.example.ui.theme.PriorityB
import com.example.ui.theme.PriorityC
import com.example.ui.theme.PriorityNone
import com.example.ui.theme.TaskCardDark
import com.example.ui.theme.TaskCardLight
import com.example.ui.theme.getTagColor
import kotlinx.coroutines.launch

data class AudioTaskEntry(
    val task: TaskItem,
    val audioRef: String,
    val parentTask: TaskItem?,
    val parentTitle: String?,
    val cleanTaskTitle: String
)

fun findParentTaskForSubtask(subtask: TaskItem, allTasks: List<TaskItem>): TaskItem? {
    if (!subtask.isSubtask || subtask.parentKey == null) return null
    val pKey = subtask.parentKey
    return allTasks.firstOrNull { candidate ->
        !candidate.isSubtask && when {
            pKey.startsWith("+") -> candidate.projects.contains(pKey.substring(1))
            pKey.startsWith("@") -> candidate.contexts.contains(pKey.substring(1))
            else -> false
        }
    }
}

fun cleanAudioTaskTitle(rawText: String, isSubtask: Boolean = false): String {
    var clean = rawText
        .replace(Regex("""title:\[(.*?)\]\s*url:\[(.*?)\](?:\s*favicon:\[(.*?)\])?(?:\s*image:\[(.*?)\])?""")) { match ->
            match.groupValues[1].ifBlank { match.groupValues[2] }
        }
        .replace(Regex("""favicon:\[.*?\]"""), "")
        .replace(Regex("""image:\[.*?\]"""), "")
        .replace(Regex("""audio:\[.*?\]"""), "")
        .replace(Regex("""due:\S+"""), "")
        .replace(Regex("""rec:\S+"""), "")
        .replace(Regex("""start:\d{1,2}:\d{2}"""), "")
        .replace(Regex("""end:\d{1,2}:\d{2}"""), "")
        .replace(Regex("""spent:\S+"""), "")
        .replace(Regex("""(^|\s)\+id_[^\s/]+"""), "$1")
        .replace(Regex("""(^|\s)\+(?!/)[^\s/()\[\]]+"""), "$1")
        .replace(Regex("""(^|\s)@(?!/)[^\s/()\[\]]+"""), "$1")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
    if (clean.isBlank()) {
        clean = if (isSubtask) "Subtarea de voz" else "Nota de voz"
    }
    return clean
}

fun buildAudioTaskEntries(tasks: List<TaskItem>): List<AudioTaskEntry> {
    val result = mutableListOf<AudioTaskEntry>()
    tasks.forEach { task ->
        val audioRefs = TaskRepositoryImpl.extractAudioRefs(task.text)
        if (audioRefs.isNotEmpty()) {
            val parentTask = if (task.isSubtask) findParentTaskForSubtask(task, tasks) else null
            val parentTitle = when {
                parentTask != null -> cleanAudioTaskTitle(parentTask.text, isSubtask = false)
                task.isSubtask -> task.parentKey?.removePrefix("+")?.removePrefix("@") ?: "Tarea principal"
                else -> null
            }
            val cleanTitle = cleanAudioTaskTitle(task.text, isSubtask = task.isSubtask)
            audioRefs.forEach { ref ->
                result.add(
                    AudioTaskEntry(
                        task = task,
                        audioRef = ref,
                        parentTask = parentTask,
                        parentTitle = parentTitle,
                        cleanTaskTitle = cleanTitle
                    )
                )
            }
        }
    }
    return result
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioTaskListContent(
    entries: List<AudioTaskEntry>,
    onToggleComplete: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onDeleteTask: (TaskItem) -> Unit,
    onOpenParentTask: (TaskItem) -> Unit,
    activeTranscriptions: Map<String, TranscriptionProgress> = emptyMap(),
    transcriptRevision: Int = 0,
    onTranscribeAudio: ((String) -> Unit)? = null,
    onTranscribeUntranscribed: ((List<String>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isMergingAll by remember { mutableStateOf(false) }
    var onlyUntranscribed by remember { mutableStateOf(false) }

    val untranscribedEntries = remember(entries, transcriptRevision) {
        entries.filter { entry ->
            TranscriptionEngine.readExistingTranscript(context, entry.audioRef) == null
        }
    }
    val untranscribedAudioRefs = remember(untranscribedEntries) {
        untranscribedEntries.map { it.audioRef }.distinct()
    }
    val displayedEntries = remember(entries, untranscribedEntries, onlyUntranscribed) {
        if (onlyUntranscribed) untranscribedEntries else entries
    }

    if (entries.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "No hay audios grabados",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Aquí aparecerán uno tras otro todos los audios de tus tareas y subtareas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = !onlyUntranscribed,
                onClick = { onlyUntranscribed = false },
                label = { Text("Todos (${entries.size})") }
            )
            FilterChip(
                selected = onlyUntranscribed,
                onClick = { onlyUntranscribed = true },
                label = { Text("Sin transcripción (${untranscribedEntries.size})") },
                modifier = Modifier.testTag("filter_untranscribed_audios_chip")
            )
            if (onTranscribeUntranscribed != null && untranscribedAudioRefs.isNotEmpty()) {
                val anyBatchRunning = untranscribedAudioRefs.any { activeTranscriptions[it]?.isRunning == true }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = !anyBatchRunning) {
                            onTranscribeUntranscribed(untranscribedAudioRefs)
                        }
                        .testTag("transcribe_untranscribed_audios_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (anyBatchRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.TextSnippet,
                                contentDescription = "Transcribir audios sin transcripción",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "Transcribir pendientes (${untranscribedAudioRefs.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
            if (entries.size > 1) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = !isMergingAll) {
                            scope.launch {
                                isMergingAll = true
                                VoiceAudioStorage.mergeAndShareAudioFiles(
                                    context = context,
                                    audioRefs = entries.map { it.audioRef }
                                )
                                isMergingAll = false
                            }
                        }
                        .testTag("merge_share_all_audios_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isMergingAll) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Unir y compartir todos los audios",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "Unir y compartir todos (${entries.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        if (displayedEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Todos los audios ya tienen transcripción",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                items(
                    items = displayedEntries,
                    key = { "${it.task.id}_${it.audioRef}" }
                ) { entry ->
                    AudioTaskEntryCard(
                        entry = entry,
                        onToggleComplete = { onToggleComplete(entry.task) },
                        onEditTask = { onEditTask(entry.task) },
                        onDeleteTask = { onDeleteTask(entry.task) },
                        onOpenParentTask = {
                            val target = if (entry.task.isSubtask) entry.parentTask else entry.task
                            if (target != null) {
                                onOpenParentTask(target)
                            } else {
                                onEditTask(entry.task)
                            }
                        },
                        activeTranscriptionProgress = activeTranscriptions[entry.audioRef],
                        transcriptRevision = transcriptRevision,
                        onTranscribeAudio = onTranscribeAudio
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun AudioTaskEntryCard(
    entry: AudioTaskEntry,
    onToggleComplete: () -> Unit,
    onEditTask: () -> Unit,
    onDeleteTask: () -> Unit,
    onOpenParentTask: () -> Unit,
    activeTranscriptionProgress: TranscriptionProgress? = null,
    transcriptRevision: Int = 0,
    onTranscribeAudio: ((String) -> Unit)? = null
) {
    val task = entry.task
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardBackground = if (isDarkTheme) TaskCardDark else TaskCardLight
    val priorityColor = when (task.priority) {
        "A" -> PriorityA
        "B" -> PriorityB
        "C" -> PriorityC
        else -> PriorityNone
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBackground,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onOpenParentTask,
                onDoubleClick = onEditTask
            )
            .testTag("audio_entry_card_${task.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // Circular priority check
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, end = 12.dp)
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

                Column(modifier = Modifier.weight(1f)) {
                    // Parent task reference for subtasks
                    if (task.isSubtask && !entry.parentTitle.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (entry.parentTask != null) {
                                        Modifier.clickable(onClick = onOpenParentTask)
                                    } else Modifier
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ForkRight,
                                    contentDescription = "Subtarea de",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Tarea principal: ${entry.parentTitle}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = entry.cleanTaskTitle,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (task.isCompleted) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = onEditTask,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Editar tarea",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = onDeleteTask,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Eliminar tarea y audio",
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    val visibleProjects = task.projects.filter { !it.startsWith("id_") }
                    val displayDate = task.dueDate ?: task.creationDate
                    if (displayDate != null || visibleProjects.isNotEmpty() || task.contexts.isNotEmpty() || task.isCompleted) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (task.isCompleted) {
                                Text(
                                    text = "Completada",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!displayDate.isNullOrBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarToday,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = displayDate,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            visibleProjects.forEach { proj ->
                                Text(
                                    text = "#$proj",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = getTagColor(proj),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                            task.contexts.forEach { ctx ->
                                Text(
                                    text = "@$ctx",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = getTagColor(ctx)
                                    )
                                )
                            }
                        }
                    }

                    TaskAudioAttachmentRow(
                        audioPath = entry.audioRef,
                        activeTranscriptionProgress = activeTranscriptionProgress,
                        transcriptRevision = transcriptRevision,
                        onTranscribeClick = onTranscribeAudio,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}
