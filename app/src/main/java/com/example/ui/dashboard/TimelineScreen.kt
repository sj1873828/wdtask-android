package com.example.ui.dashboard

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.TaskItem
import com.example.data.model.TaskOrdering
import com.example.data.model.TodoTxtParser
import com.example.ui.tasks.TaskViewModel
import com.example.ui.tasks.components.EditTaskDialog
import com.example.ui.tasks.components.QuickNewTaskDialog
import com.example.ui.theme.getTagColor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val TimelineBlue = Color(0xFF428BF9)
private val TimelineBlueDeep = Color(0xFF2F76EC)
private val TimelineTrackBlue = Color(0xFF7CB2FA)
private val TimelineInactiveCardLight = Color(0xFFF5F7FB)

internal data class TimelineWeekDay(
    val isoDate: String,
    val weekdayShort: String,
    val dayNumber: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    taskViewModel: TaskViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by taskViewModel.uiState.collectAsStateWithLifecycle()
    val todayStr = remember { TodoTxtParser.getTodayString() }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var selectedDate by remember { mutableStateOf(todayStr) }
    var weekOffset by remember { mutableIntStateOf(0) }
    var selectedTaskId by remember { mutableStateOf<Long?>(null) }
    var showNewTaskDialog by remember { mutableStateOf(false) }
    var taskToEdit by remember { mutableStateOf<TaskItem?>(null) }

    LaunchedEffect(Unit) {
        taskViewModel.events.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val weekDays = remember(todayStr, weekOffset) {
        buildTimelineWeekDays(todayStr, weekOffset)
    }

    val mainTasks = remember(uiState.tasks) {
        uiState.tasks.filter { !it.isSubtask }
    }

    val datesWithTasks = remember(mainTasks) {
        mainTasks
            .filter { !it.isCompleted }
            .flatMap { listOfNotNull(it.dueDate, it.creationDate) }
            .toSet()
    }

    val dayTasks = remember(mainTasks, selectedDate) {
        val matching = mainTasks.filter { it.dueDate == selectedDate || it.creationDate == selectedDate }
        sortTimelineTasks(matching)
    }

    val currentTimeStr = remember {
        SimpleDateFormat("HH:mm", Locale.US).format(Date())
    }

    val activeTaskId = remember(dayTasks, selectedTaskId, currentTimeStr) {
        if (selectedTaskId != null && dayTasks.any { it.id == selectedTaskId }) {
            selectedTaskId
        } else {
            pickDefaultHighlightedTaskId(dayTasks, currentTimeStr)
        }
    }

    val formattedFullDate = remember(selectedDate) { formatTimelineFullDate(selectedDate) }
    val headlineLabel = remember(selectedDate, todayStr) { formatTimelineHeadline(selectedDate, todayStr) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("timeline_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                title = {},
                actions = {
                    if (selectedDate != todayStr || weekOffset != 0) {
                        TextButton(
                            onClick = {
                                selectedDate = todayStr
                                weekOffset = 0
                                selectedTaskId = null
                            }
                        ) {
                            Text("Hoy", color = TimelineBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    IconButton(onClick = {
                        weekOffset -= 1
                        val newWeek = buildTimelineWeekDays(todayStr, weekOffset)
                        selectedDate = newWeek.first().isoDate
                        selectedTaskId = null
                    }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Semana anterior")
                    }
                    IconButton(onClick = {
                        weekOffset += 1
                        val newWeek = buildTimelineWeekDays(todayStr, weekOffset)
                        selectedDate = newWeek.first().isoDate
                        selectedTaskId = null
                    }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Semana siguiente")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewTaskDialog = true },
                containerColor = TimelineBlue,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .size(56.dp)
                    .testTag("timeline_add_task_fab")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Añadir tarea en la línea de tiempo",
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        floatingActionButtonPosition = FabPosition.Center
    ) { paddingValues ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)
        ) {
            // Top Date Header matching reference image
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = formattedFullDate,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = headlineLabel,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // 7-day horizontal strip (Lun..Dom)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    weekDays.forEach { day ->
                        val isSelected = day.isoDate == selectedDate
                        val hasPendingTasks = datesWithTasks.contains(day.isoDate)

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedDate = day.isoDate
                                    selectedTaskId = null
                                }
                                .padding(vertical = 6.dp)
                                .testTag("timeline_day_${day.isoDate}")
                        ) {
                            Text(
                                text = day.weekdayShort,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) TimelineBlue else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = day.dayNumber,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) TimelineBlue else MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isSelected -> TimelineBlue
                                            hasPendingTasks -> TimelineTrackBlue.copy(alpha = 0.5f)
                                            else -> Color.Transparent
                                        }
                                    )
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            if (dayTasks.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isDark) MaterialTheme.colorScheme.surfaceVariant else TimelineInactiveCardLight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EventNote,
                                contentDescription = null,
                                tint = TimelineBlue,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Sin tareas en esta línea de tiempo",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Pulsa el botón + para programar una tarea con hora en este día.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(dayTasks, key = { _, t -> "tl_${t.id}" }) { index, task ->
                    val subtasks = remember(task.id, uiState.tasks) {
                        taskViewModel.getSubtasksForTask(task, uiState.tasks)
                    }
                    val isFirst = index == 0
                    val isLast = index == dayTasks.lastIndex
                    val isActive = task.id == activeTaskId

                    TimelineNodeRow(
                        task = task,
                        subtasks = subtasks,
                        isFirst = isFirst,
                        isLast = isLast,
                        isActive = isActive,
                        isDark = isDark,
                        onSelectOrEdit = {
                            if (isActive) {
                                taskToEdit = task
                            } else {
                                selectedTaskId = task.id
                            }
                        },
                        onEdit = { taskToEdit = task },
                        onToggleComplete = { taskViewModel.toggleTaskCompleted(task) }
                    )
                }
            }
        }
    }

    if (showNewTaskDialog) {
        QuickNewTaskDialog(
            initialDueDate = selectedDate,
            availableProjects = uiState.projectCounts.keys.toList(),
            availableContexts = uiState.contextCounts.keys.toList(),
            availableMarkdownFiles = uiState.availableMarkdownFiles,
            onCreateMarkdownFile = { name, onCreated -> taskViewModel.createMarkdownFile(name, onCreated) },
            onDismiss = { showNewTaskDialog = false },
            onCreate = { text, priority, dueDate, startTime, endTime ->
                taskViewModel.addCustomTask(
                    rawText = text,
                    priority = priority,
                    creationDate = selectedDate,
                    dueDate = dueDate,
                    startTime = startTime,
                    endTime = endTime
                )
            }
        )
    }

    taskToEdit?.let { editing ->
        EditTaskDialog(
            task = editing,
            availableProjects = uiState.projectCounts.keys.toList(),
            availableContexts = uiState.contextCounts.keys.toList(),
            availableMarkdownFiles = uiState.availableMarkdownFiles,
            onDismiss = { taskToEdit = null },
            onSave = { taskViewModel.updateTask(it) },
            onDelete = { taskViewModel.deleteTask(editing.id) },
            onCreateMarkdownFile = { name, onCreated -> taskViewModel.createMarkdownFile(name, onCreated) }
        )
    }
}

@Composable
private fun TimelineNodeRow(
    task: TaskItem,
    subtasks: List<TaskItem>,
    isFirst: Boolean,
    isLast: Boolean,
    isActive: Boolean,
    isDark: Boolean,
    onSelectOrEdit: () -> Unit,
    onEdit: () -> Unit,
    onToggleComplete: () -> Unit
) {
    val cleanTitle = remember(task.text) { cleanTimelineTitle(task.text) }
    val timeLabel = remember(task) { formatTimelineTimeLabel(task) }
    val subtitle = remember(task, subtasks) { buildTimelineSubtitle(task, subtasks) }
    val badgeLabels = remember(task, subtasks) { buildTimelineBadgeLabels(task, subtasks) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // Left Timeline Track & Node
        Column(
            modifier = Modifier
                .width(34.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(22.dp)
                    .background(if (isFirst) Color.Transparent else TimelineTrackBlue.copy(alpha = 0.65f))
            )

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleComplete)
                    .semantics {
                        contentDescription = if (task.isCompleted) "Marcar tarea como pendiente" else "Completar tarea"
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    task.isCompleted -> {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(TimelineBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    isActive -> {
                        // Bullseye double-ring matching the active node in the reference image
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.background)
                                .border(BorderStroke(2.dp, TimelineBlue), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(TimelineBlue)
                            )
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.background)
                                .border(BorderStroke(2.dp, TimelineBlue), CircleShape)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(if (isLast) Color.Transparent else TimelineTrackBlue.copy(alpha = 0.65f))
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Right Task Card
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 14.dp)
                .animateContentSize()
        ) {
            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(TimelineBlue, TimelineBlueDeep)
                            )
                        )
                        .clickable(onClick = onSelectOrEdit)
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = cleanTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            )
                            Text(
                                text = timeLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }

                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (badgeLabels.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    badgeLabels.forEachIndexed { idx, tagName ->
                                        val initials = tagName
                                            .trim()
                                            .take(2)
                                            .uppercase(Locale.getDefault())
                                        Box(
                                            modifier = Modifier
                                                .offset(x = (-8 * idx).dp)
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(getTagColor(tagName))
                                                .border(1.5.dp, Color.White, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = initials,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = if (task.priority != null) "Prioridad (${task.priority})" else "Pulsa para editar",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onEdit)
                                    .testTag("timeline_active_edit_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Editar tarea",
                                        tint = TimelineBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isDark) MaterialTheme.colorScheme.surfaceVariant else TimelineInactiveCardLight,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onSelectOrEdit)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = cleanTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (task.isCompleted) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            )
                            Text(
                                text = timeLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun sortTimelineTasks(tasks: List<TaskItem>): List<TaskItem> {
    return tasks.sortedWith(
        compareBy<TaskItem>(
            { it.isCompleted },
            { it.startTime.isNullOrBlank() },
            { it.startTime ?: "99:99" }
        ).then(TaskOrdering.PriorityAndManualOrderComparator)
    )
}

internal fun pickDefaultHighlightedTaskId(tasks: List<TaskItem>, currentTimeHHmm: String): Long? {
    val pending = tasks.filter { !it.isCompleted }
    if (pending.isEmpty()) return tasks.firstOrNull()?.id
    val upcomingTimed = pending.firstOrNull { !it.startTime.isNullOrBlank() && it.startTime >= currentTimeHHmm }
    if (upcomingTimed != null) return upcomingTimed.id
    val lastTimed = pending.lastOrNull { !it.startTime.isNullOrBlank() }
    if (lastTimed != null) return lastTimed.id
    return pending.first().id
}

internal fun buildTimelineWeekDays(todayIso: String, weekOffset: Int): List<TimelineWeekDay> {
    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val shortFmt = SimpleDateFormat("EEE", Locale("es", "ES"))
    val cal = Calendar.getInstance()
    val parsed = runCatching { isoFmt.parse(todayIso) }.getOrNull()
    if (parsed != null) cal.time = parsed

    val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
    val diffToMonday = (dayOfWeek + 5) % 7
    cal.add(Calendar.DAY_OF_YEAR, -diffToMonday + (weekOffset * 7))

    val result = mutableListOf<TimelineWeekDay>()
    repeat(7) {
        val iso = isoFmt.format(cal.time)
        val rawShort = shortFmt.format(cal.time).replace(".", "")
        val shortName = rawShort.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale("es", "ES")) else ch.toString()
        }
        val dayNum = cal.get(Calendar.DAY_OF_MONTH).toString()
        result.add(TimelineWeekDay(isoDate = iso, weekdayShort = shortName, dayNumber = dayNum))
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return result
}

private fun formatTimelineFullDate(isoDate: String): String {
    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val parsed = runCatching { isoFmt.parse(isoDate) }.getOrNull() ?: return isoDate
    val fmt = SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale("es", "ES"))
    return fmt.format(parsed)
}

private fun formatTimelineHeadline(selectedDate: String, todayStr: String): String {
    if (selectedDate == todayStr) return "Hoy"
    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    val todayParsed = runCatching { isoFmt.parse(todayStr) }.getOrNull()
    if (todayParsed != null) cal.time = todayParsed
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayStr = isoFmt.format(cal.time)
    cal.add(Calendar.DAY_OF_YEAR, 2)
    val tomorrowStr = isoFmt.format(cal.time)
    if (selectedDate == tomorrowStr) return "Mañana"
    if (selectedDate == yesterdayStr) return "Ayer"

    val parsed = runCatching { isoFmt.parse(selectedDate) }.getOrNull() ?: return selectedDate
    val fmt = SimpleDateFormat("EEEE d", Locale("es", "ES"))
    return fmt.format(parsed).replaceFirstChar { ch ->
        if (ch.isLowerCase()) ch.titlecase(Locale("es", "ES")) else ch.toString()
    }
}

private fun cleanTimelineTitle(rawText: String): String {
    val titleMatch = Regex("""title:\[(.*?)\]""").find(rawText)?.groupValues?.getOrNull(1)
    val base = if (!titleMatch.isNullOrBlank()) titleMatch else rawText
    return base
        .replace(Regex("""(?:url|favicon|image|audio):\[.*?\]"""), "")
        .replace(Regex("""\[[a-zA-Z0-9_\-.]+\.md\]"""), "")
        .replace(Regex("""\b(?:due|start|end|rec|spent):\S+"""), "")
        .replace(Regex("""\+id_[^\s]+"""), "")
        .replace(Regex("""(^|\s)[+@]\S+"""), " ")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
        .ifBlank { rawText }
}

private fun formatTimelineTimeLabel(task: TaskItem): String {
    return when {
        !task.startTime.isNullOrBlank() && !task.endTime.isNullOrBlank() -> "${task.startTime} - ${task.endTime}"
        !task.startTime.isNullOrBlank() -> task.startTime
        !task.priority.isNullOrBlank() -> "P(${task.priority})"
        else -> "Todo el día"
    }
}

private fun buildTimelineSubtitle(task: TaskItem, subtasks: List<TaskItem>): String {
    val parts = mutableListOf<String>()
    if (subtasks.isNotEmpty()) {
        val pendingSubs = subtasks.count { !it.isCompleted }
        val preview = subtasks.take(2).joinToString(", ") { cleanTimelineTitle(it.text) }
        val countLabel = if (pendingSubs > 0) "$pendingSubs pend." else "${subtasks.size} subt."
        parts.add("$countLabel · $preview")
    }
    val tags = (task.projects.filter { !it.startsWith("id_") }.map { "+$it" } + task.contexts.map { "@$it" })
        .take(3)
        .joinToString(" ")
    if (tags.isNotBlank()) {
        parts.add(tags)
    }
    if (parts.isEmpty() && task.mdLinks.isNotEmpty()) {
        parts.add(task.mdLinks.joinToString(", "))
    }
    if (parts.isEmpty() && task.formattedSpentTime.isNotBlank()) {
        parts.add("Tiempo: ${task.formattedSpentTime}")
    }
    return parts.joinToString(" · ")
}

private fun buildTimelineBadgeLabels(task: TaskItem, subtasks: List<TaskItem>): List<String> {
    val tags = (task.projects.filter { !it.startsWith("id_") } + task.contexts)
        .filter { it.isNotBlank() }
    if (tags.isNotEmpty()) return tags.take(4)
    return subtasks.take(4).map { cleanTimelineTitle(it.text) }.filter { it.isNotBlank() }
}
