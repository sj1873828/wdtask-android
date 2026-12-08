package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ViewTimeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.ContentCopy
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FilterType
import com.example.data.model.TaskItem
import com.example.data.model.TaskOrdering.sortedByPriorityAndManualOrder
import com.example.data.model.TaskTextFormatter
import com.example.data.model.TodoTxtParser
import com.example.ui.tasks.SyncStatus
import com.example.ui.tasks.TaskViewModel
import com.example.ui.tasks.components.EditTaskDialog
import com.example.ui.tasks.components.QuickNewTaskDialog
import com.example.ui.tasks.components.TaskImageIconButton
import com.example.ui.tasks.components.VoiceMicIconButton
import com.example.ui.theme.DashBlueAccent
import com.example.ui.theme.DashBlueBgDark
import com.example.ui.theme.DashBlueBgLight
import com.example.ui.theme.DashGreenAccent
import com.example.ui.theme.DashGreenBgDark
import com.example.ui.theme.DashGreenBgLight
import com.example.ui.theme.DashOrangeAccent
import com.example.ui.theme.DashOrangeBgDark
import com.example.ui.theme.DashOrangeBgLight
import com.example.ui.theme.DashPurpleAccent
import com.example.ui.theme.DashPurpleBgDark
import com.example.ui.theme.DashPurpleBgLight
import com.example.ui.theme.LinkBlue
import com.example.ui.theme.PriorityA
import com.example.ui.theme.PriorityB
import com.example.ui.theme.PriorityC
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningOrange
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private enum class OverviewPeriod(val label: String) {
    THIS_WEEK("Esta semana"),
    THIS_MONTH("Este mes"),
    ALL("Todo")
}

private enum class ProjectsPeriod(val label: String) {
    ALL_TIME("Todo el tiempo"),
    THIS_WEEK("Esta semana"),
    TODAY("Hoy")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    taskViewModel: TaskViewModel,
    onNavigateBack: () -> Unit,
    onOpenTimeline: () -> Unit = {},
    onOpenCalendar: () -> Unit,
    onSelectFilterAndBack: (FilterType) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by taskViewModel.uiState.collectAsStateWithLifecycle()
    val tasks = uiState.tasks
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    LaunchedEffect(Unit) {
        taskViewModel.events.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    var overviewPeriod by remember { mutableStateOf(OverviewPeriod.THIS_WEEK) }
    var overviewMenuOpen by remember { mutableStateOf(false) }

    var projectsPeriod by remember { mutableStateOf(ProjectsPeriod.ALL_TIME) }
    var projectsMenuOpen by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Prioritarias, 1 = Compartidos
    var taskToEdit by remember { mutableStateOf<TaskItem?>(null) }
    var showNewTaskDialog by remember { mutableStateOf(false) }

    val todayStr = remember { TodoTxtParser.getTodayString() }
    val weekStartStr = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    val next7Str = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 7)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    val monthAgoStr = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -30)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    val activeMainTasks = remember(tasks) { tasks.filter { !it.isCompleted && !it.isSubtask } }

    val periodTasks = remember(activeMainTasks, overviewPeriod, todayStr, weekStartStr, next7Str, monthAgoStr) {
        when (overviewPeriod) {
            OverviewPeriod.THIS_WEEK -> activeMainTasks.filter { t ->
                val d = t.dueDate ?: t.creationDate
                d == null || (d >= weekStartStr && d <= next7Str)
            }
            OverviewPeriod.THIS_MONTH -> activeMainTasks.filter { t ->
                val d = t.dueDate ?: t.creationDate
                d == null || d >= monthAgoStr
            }
            OverviewPeriod.ALL -> activeMainTasks
        }
    }

    val todayCount = remember(activeMainTasks, todayStr) {
        activeMainTasks.count { it.creationDate == todayStr || it.dueDate == todayStr }
    }
    val scheduledCount = remember(periodTasks) {
        periodTasks.count { !it.dueDate.isNullOrBlank() }
    }
    val priorityOverviewCount = remember(periodTasks) {
        periodTasks.count { it.priority in listOf("A", "B", "C") }
    }
    val allTasksCount = periodTasks.size

    val periodFilteredTasks = remember(activeMainTasks, projectsPeriod, todayStr, weekStartStr) {
        when (projectsPeriod) {
            ProjectsPeriod.ALL_TIME -> activeMainTasks
            ProjectsPeriod.THIS_WEEK -> activeMainTasks.filter { t ->
                val d = t.dueDate ?: t.creationDate ?: return@filter false
                d >= weekStartStr
            }
            ProjectsPeriod.TODAY -> activeMainTasks.filter {
                it.creationDate == todayStr || it.dueDate == todayStr
            }
        }
    }

    val priorityCards = remember(periodFilteredTasks) {
        periodFilteredTasks
            .filter { it.priority in listOf("A", "B", "C") }
            .sortedByPriorityAndManualOrder()
    }

    val sharedCards = remember(periodFilteredTasks, tasks) {
        periodFilteredTasks.filter { t ->
            t.projects.any { it.equals("compartido", ignoreCase = true) }
        }.sortedByPriorityAndManualOrder()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Panel de Control",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    TaskImageIconButton(
                        isSubtaskMode = false,
                        onImageTaskSaved = { title, imagePath ->
                            taskViewModel.addCustomTask(
                                rawText = "$title image:[$imagePath]",
                                creationDate = todayStr,
                                dueDate = todayStr
                            )
                        },
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    VoiceMicIconButton(
                        isSubtaskMode = false,
                        onAudioTaskRecorded = { title, audioPath ->
                            taskViewModel.addCustomTask(
                                rawText = "$title audio:[$audioPath]",
                                creationDate = todayStr,
                                dueDate = todayStr
                            )
                        },
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = { showNewTaskDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Nueva tarea"
                        )
                    }
                    IconButton(onClick = {
                        val activeSorted = activeMainTasks.sortedByPriorityAndManualOrder()
                        val plainText = TaskTextFormatter.formatTasksListWithSubtasksPlainText(
                            visibleTasks = activeSorted,
                            allTasks = tasks
                        )
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("wdtask", plainText))
                        Toast.makeText(
                            context,
                            if (plainText.isBlank()) "No hay tareas para copiar" else "Tareas copiadas en texto plano",
                            Toast.LENGTH_SHORT
                        ).show()
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copiar tareas en texto"
                        )
                    }

                    val isSyncing = uiState.syncStatus == SyncStatus.SYNCING
                    val infiniteTransition = rememberInfiniteTransition(label = "dash_sync")
                    val angle by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
                        label = "dash_spin"
                    )
                    IconButton(onClick = { taskViewModel.syncWithWebDav() }) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Sincronizar con servidor",
                            modifier = if (isSyncing) Modifier.rotate(angle) else Modifier
                        )
                    }

                    val statusDotColor = when (uiState.syncStatus) {
                        SyncStatus.SAVED -> SuccessGreen
                        SyncStatus.UNSAVED -> WarningOrange
                        SyncStatus.SYNCING -> LinkBlue
                        SyncStatus.ERROR -> MaterialTheme.colorScheme.error
                    }
                    val statusDescription = when (uiState.syncStatus) {
                        SyncStatus.SAVED -> "Conexión con el servidor activa"
                        SyncStatus.UNSAVED -> "Cambios pendientes de sincronizar"
                        SyncStatus.SYNCING -> "Sincronizando con el servidor"
                        SyncStatus.ERROR -> "Sin conexión con el servidor"
                    }
                    Box(
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                            .semantics { contentDescription = statusDescription }
                            .clickable {
                                Toast.makeText(context, statusDescription, Toast.LENGTH_SHORT).show()
                            }
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section 1: Resumen
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Resumen",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = onOpenTimeline,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("dashboard_timeline_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ViewTimeline,
                                    contentDescription = "Línea de tiempo",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            onClick = onOpenCalendar,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("dashboard_calendar_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = "Calendario de tareas",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Box {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { overviewMenuOpen = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = overviewPeriod.label,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Cambiar periodo",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = overviewMenuOpen,
                                onDismissRequest = { overviewMenuOpen = false }
                            ) {
                                OverviewPeriod.entries.forEach { period ->
                                    DropdownMenuItem(
                                        text = { Text(period.label) },
                                        onClick = {
                                            overviewPeriod = period
                                            overviewMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2x2 Stat Cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardStatCard(
                            count = todayCount,
                            label = "Hoy",
                            backgroundColor = if (isDark) DashPurpleBgDark else DashPurpleBgLight,
                            accentColor = DashPurpleAccent,
                            wavePoints = listOf(0.25f, 0.72f, 0.30f, 0.88f, 0.45f, 0.75f),
                            onClick = { onSelectFilterAndBack(FilterType.Today) },
                            modifier = Modifier.weight(1f)
                        )
                        DashboardStatCard(
                            count = scheduledCount,
                            label = "Programadas",
                            backgroundColor = if (isDark) DashOrangeBgDark else DashOrangeBgLight,
                            accentColor = DashOrangeAccent,
                            wavePoints = listOf(0.55f, 0.25f, 0.78f, 0.40f, 0.85f, 0.50f),
                            onClick = { onSelectFilterAndBack(FilterType.Week) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardStatCard(
                            count = priorityOverviewCount,
                            label = "Prioritarias",
                            backgroundColor = if (isDark) DashBlueBgDark else DashBlueBgLight,
                            accentColor = DashBlueAccent,
                            wavePoints = listOf(0.35f, 0.50f, 0.22f, 0.70f, 0.35f, 0.82f),
                            onClick = { onSelectFilterAndBack(FilterType.High) },
                            modifier = Modifier.weight(1f)
                        )
                        DashboardStatCard(
                            count = allTasksCount,
                            label = "Todas",
                            backgroundColor = if (isDark) DashGreenBgDark else DashGreenBgLight,
                            accentColor = DashGreenAccent,
                            wavePoints = listOf(0.45f, 0.80f, 0.32f, 0.65f, 0.90f, 0.48f),
                            onClick = { onSelectFilterAndBack(FilterType.All) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Section 2: Prioritarias
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Prioritarias",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { projectsMenuOpen = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = projectsPeriod.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Filtrar prioritarias por fecha",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = projectsMenuOpen,
                            onDismissRequest = { projectsMenuOpen = false }
                        ) {
                            ProjectsPeriod.entries.forEach { period ->
                                DropdownMenuItem(
                                    text = { Text(period.label) },
                                    onClick = {
                                        projectsPeriod = period
                                        projectsMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Tabs: Prioritarias / Compartidos
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DashboardFilterTab(
                        text = "Prioritarias (${priorityCards.size})",
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 }
                    )
                    DashboardFilterTab(
                        text = "Compartidos (${sharedCards.size})",
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 }
                    )
                }
            }

            if (selectedTab == 0) {
                if (priorityCards.isEmpty()) {
                    item {
                        Text(
                            text = "No hay tareas prioritarias (A, B o C) todavía",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                } else {
                    items(priorityCards, key = { "prio_${it.id}" }) { prioTask ->
                        val subCount = taskViewModel.getSubtasksForTask(prioTask, tasks).count { !it.isCompleted }
                        DashboardEntityCard(
                            dateText = formatSpanishShortDate(prioTask.dueDate ?: prioTask.creationDate),
                            priority = prioTask.priority,
                            title = cleanSharedTitle(prioTask.text),
                            taskCount = 1,
                            subtaskCount = subCount,
                            onClick = { onSelectFilterAndBack(FilterType.High) },
                            onEdit = { taskToEdit = prioTask },
                            onCopy = {
                                val plain = TaskTextFormatter.formatTaskWithSubtasksPlainText(prioTask, tasks)
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("wdtask", plain))
                                Toast.makeText(context, "Tarea copiada en texto plano", Toast.LENGTH_SHORT).show()
                            },
                            onDelete = { taskViewModel.deleteTask(prioTask.id) }
                        )
                    }
                }
            } else {
                if (sharedCards.isEmpty()) {
                    item {
                        Text(
                            text = "No hay elementos compartidos",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                } else {
                    items(sharedCards, key = { "shared_${it.id}" }) { sharedTask ->
                        val subCount = taskViewModel.getSubtasksForTask(sharedTask, tasks).count { !it.isCompleted }
                        DashboardEntityCard(
                            dateText = formatSpanishShortDate(sharedTask.dueDate ?: sharedTask.creationDate),
                            priority = sharedTask.priority,
                            title = cleanSharedTitle(sharedTask.text),
                            taskCount = 1,
                            subtaskCount = subCount,
                            onClick = { onSelectFilterAndBack(FilterType.Shared) },
                            onEdit = { taskToEdit = sharedTask },
                            onCopy = {
                                val plain = TaskTextFormatter.formatTaskWithSubtasksPlainText(sharedTask, tasks)
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("wdtask", plain))
                                Toast.makeText(context, "Tarea copiada en texto plano", Toast.LENGTH_SHORT).show()
                            },
                            onDelete = { taskViewModel.deleteTask(sharedTask.id) }
                        )
                    }
                }
            }
        }
    }

    if (showNewTaskDialog) {
        QuickNewTaskDialog(
            initialDueDate = todayStr,
            availableProjects = uiState.projectCounts.keys.toList(),
            availableContexts = uiState.contextCounts.keys.toList(),
            availableMarkdownFiles = uiState.availableMarkdownFiles,
            onCreateMarkdownFile = { name, onCreated -> taskViewModel.createMarkdownFile(name, onCreated) },
            onDismiss = { showNewTaskDialog = false },
            onCreate = { text, priority, dueDate, startTime, endTime ->
                taskViewModel.addCustomTask(
                    rawText = text,
                    priority = priority,
                    creationDate = todayStr,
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
private fun DashboardStatCard(
    count: Int,
    label: String,
    backgroundColor: Color,
    accentColor: Color,
    wavePoints: List<Float>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = backgroundColor,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Canvas(
                    modifier = Modifier
                        .width(56.dp)
                        .height(32.dp)
                ) {
                    if (wavePoints.size >= 2) {
                        val path = Path()
                        val stepX = size.width / (wavePoints.size - 1)
                        val coords = wavePoints.mapIndexed { idx, v ->
                            val x = idx * stepX
                            val y = size.height * (1f - v.coerceIn(0.08f, 0.92f))
                            x to y
                        }
                        path.moveTo(coords.first().first, coords.first().second)
                        for (i in 0 until coords.size - 1) {
                            val (x1, y1) = coords[i]
                            val (x2, y2) = coords[i + 1]
                            val cx = (x1 + x2) / 2f
                            path.cubicTo(cx, y1, cx, y2, x2, y2)
                        }
                        drawPath(
                            path = path,
                            color = accentColor,
                            style = Stroke(
                                width = 2.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DashboardFilterTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun DashboardEntityCard(
    dateText: String,
    priority: String? = null,
    title: String,
    taskCount: Int,
    subtaskCount: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit = {},
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!priority.isNullOrBlank()) {
                        val prioColor = when (priority) {
                            "A" -> PriorityA
                            "B" -> PriorityB
                            "C" -> PriorityC
                            else -> DashPurpleAccent
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = prioColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "($priority)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = prioColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = DashPurpleAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Más opciones",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Copiar en texto") },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = DashPurpleAccent
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onCopy()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Editar") },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = DashPurpleAccent
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Eliminar") },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(DashPurpleAccent)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Tareas: $taskCount",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(DashGreenAccent)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Subtareas: $subtaskCount",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun formatSpanishShortDate(isoDate: String?): String {
    if (isoDate.isNullOrBlank()) return "Sin fecha"
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = parser.parse(isoDate) ?: return isoDate
        val formatter = SimpleDateFormat("d MMM yyyy", Locale("es", "ES"))
        formatter.format(parsed)
    }.getOrDefault(isoDate)
}

private fun cleanSharedTitle(rawText: String): String {
    val titleMatch = Regex("""title:\[(.*?)\]""").find(rawText)?.groupValues?.getOrNull(1)
    if (!titleMatch.isNullOrBlank()) return titleMatch
    return rawText
        .replace(Regex("""(?:url|favicon|image|audio):\[.*?\]"""), "")
        .replace(Regex("""(^|\s)[+@]\S+"""), " ")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
        .ifBlank { rawText }
}
