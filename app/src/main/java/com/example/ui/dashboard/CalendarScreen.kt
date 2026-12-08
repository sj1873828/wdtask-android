package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.ui.theme.DashBlueAccent
import com.example.ui.theme.DashGreenAccent
import com.example.ui.theme.DashOrangeAccent
import com.example.ui.theme.DashPurpleAccent
import com.example.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private enum class CalendarDayFilter(val label: String) {
    PENDING("Pendientes"),
    ALL("Todas"),
    TIMED("Con hora"),
    COMPLETED("Completadas")
}

private enum class CalendarTaskKind(val label: String, val dotColor: Color) {
    TODO("Por hacer", DashBlueAccent),
    EVENT("Evento", DashGreenAccent),
    REMINDER("Recordatorio", DashOrangeAccent),
    MILESTONE("Hito", DashPurpleAccent)
}

private data class MonthDayCell(
    val dayNumber: Int,
    val isoDate: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    taskViewModel: TaskViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by taskViewModel.uiState.collectAsStateWithLifecycle()
    val todayStr = remember { TodoTxtParser.getTodayString() }

    var selectedDate by remember { mutableStateOf(todayStr) }
    val initialCal = remember {
        Calendar.getInstance().apply {
            val parsed = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(todayStr) }.getOrNull()
            if (parsed != null) time = parsed
        }
    }
    var displayYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }

    var dayFilter by remember { mutableStateOf(CalendarDayFilter.PENDING) }
    var filterMenuOpen by remember { mutableStateOf(false) }
    var showNewTaskDialog by remember { mutableStateOf(false) }
    var taskToEdit by remember { mutableStateOf<TaskItem?>(null) }

    val mainTasks = remember(uiState.tasks) {
        uiState.tasks.filter { !it.isSubtask }
    }

    val dotsByDate = remember(mainTasks) {
        val map = mutableMapOf<String, MutableList<Color>>()
        mainTasks.filter { !it.isCompleted }.forEach { task ->
            val kindColor = classifyCalendarTask(task).dotColor
            listOfNotNull(task.dueDate, task.creationDate).distinct().forEach { d ->
                val list = map.getOrPut(d) { mutableListOf() }
                if (!list.contains(kindColor) && list.size < 3) {
                    list.add(kindColor)
                }
            }
        }
        map
    }

    val selectedDayTasks = remember(mainTasks, selectedDate, dayFilter) {
        val matchingDay = mainTasks.filter {
            it.dueDate == selectedDate || it.creationDate == selectedDate
        }
        when (dayFilter) {
            CalendarDayFilter.PENDING -> matchingDay.filter { !it.isCompleted }
            CalendarDayFilter.ALL -> matchingDay
            CalendarDayFilter.TIMED -> matchingDay.filter { !it.isCompleted && !it.startTime.isNullOrBlank() }
            CalendarDayFilter.COMPLETED -> matchingDay.filter { it.isCompleted }
        }.sortedWith(
            TaskOrdering.PriorityAndManualOrderComparator
        )
    }

    val monthWeeks = remember(displayYear, displayMonth) {
        buildMonthGrid(displayYear, displayMonth)
    }

    val headerDateLabel = remember(selectedDate) { formatHeaderDate(selectedDate) }
    val headerWeekdayLabel = remember(selectedDate) { formatHeaderWeekday(selectedDate) }
    val monthTitleLabel = remember(displayYear, displayMonth) { formatMonthYear(displayYear, displayMonth) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = headerDateLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = headerWeekdayLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (selectedDate != todayStr ||
                        displayYear != initialCal.get(Calendar.YEAR) ||
                        displayMonth != initialCal.get(Calendar.MONTH)
                    ) {
                        TextButton(onClick = {
                            selectedDate = todayStr
                            displayYear = initialCal.get(Calendar.YEAR)
                            displayMonth = initialCal.get(Calendar.MONTH)
                        }) {
                            Text("Hoy")
                        }
                    }
                    IconButton(onClick = {
                        if (displayMonth == Calendar.JANUARY) {
                            displayMonth = Calendar.DECEMBER
                            displayYear -= 1
                        } else {
                            displayMonth -= 1
                        }
                    }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Mes anterior")
                    }
                    IconButton(onClick = {
                        if (displayMonth == Calendar.DECEMBER) {
                            displayMonth = Calendar.JANUARY
                            displayYear += 1
                        } else {
                            displayMonth += 1
                        }
                    }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Mes siguiente")
                    }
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
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Subtle month label when browsing other months
            item {
                Text(
                    text = monthTitleLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            // Weekday Headers (Lun .. Dom)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom").forEach { dayName ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Calendar Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    monthWeeks.forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            week.forEach { cell ->
                                if (cell == null) {
                                    Spacer(modifier = Modifier.weight(1f).height(48.dp))
                                } else {
                                    val isSelected = cell.isoDate == selectedDate
                                    val isToday = cell.isoDate == todayStr
                                    val dots = dotsByDate[cell.isoDate].orEmpty()

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { selectedDate = cell.isoDate },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> MaterialTheme.colorScheme.primary
                                                        isToday -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                        else -> Color.Transparent
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = cell.dayNumber.toString(),
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                                    isToday -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.height(6.dp)
                                        ) {
                                            dots.forEach { dotColor ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isSelected) MaterialTheme.colorScheme.primary
                                                            else dotColor
                                                        )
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

            // Section Header: Tareas del día + dropdown + "+" button
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { filterMenuOpen = true }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = resolveDaySectionTitle(selectedDate, todayStr),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Filtrar tareas del día",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        DropdownMenu(
                            expanded = filterMenuOpen,
                            onDismissRequest = { filterMenuOpen = false }
                        ) {
                            CalendarDayFilter.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            fontWeight = if (option == dayFilter) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        dayFilter = option
                                        filterMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showNewTaskDialog = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Nueva tarea en esta fecha",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            }

            if (selectedDayTasks.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No hay tareas marcadas para este día",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Pulsa el botón + para añadir una tarea en esta fecha",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(selectedDayTasks, key = { "cal_${it.id}" }) { task ->
                    CalendarTaskItemRow(
                        task = task,
                        onToggleComplete = { taskViewModel.toggleTaskCompleted(task) },
                        onClick = { taskToEdit = task }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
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
private fun CalendarTaskItemRow(
    task: TaskItem,
    onToggleComplete: () -> Unit,
    onClick: () -> Unit
) {
    val kind = remember(task) { classifyCalendarTask(task) }
    val cleanTitle = remember(task.text) { cleanCalendarTaskTitle(task.text) }
    val subtitle = remember(task) { buildCalendarSubtitle(task) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleComplete),
            contentAlignment = Alignment.Center
        ) {
            when {
                task.isCompleted -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Marcar como pendiente",
                        tint = SuccessGreen,
                        modifier = Modifier.size(24.dp)
                    )
                }
                kind == CalendarTaskKind.EVENT -> {
                    Icon(
                        imageVector = Icons.Outlined.Event,
                        contentDescription = "Completar evento",
                        tint = kind.dotColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                kind == CalendarTaskKind.REMINDER -> {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "Completar recordatorio",
                        tint = kind.dotColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                kind == CalendarTaskKind.MILESTONE -> {
                    Icon(
                        imageVector = Icons.Outlined.PieChart,
                        contentDescription = "Completar hito",
                        tint = kind.dotColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .border(
                                BorderStroke(2.dp, kind.dotColor),
                                CircleShape
                            )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = kind.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = cleanTitle,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                ),
                color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun classifyCalendarTask(task: TaskItem): CalendarTaskKind {
    return when {
        !task.startTime.isNullOrBlank() && !task.dueDate.isNullOrBlank() -> CalendarTaskKind.EVENT
        task.priority == "A" -> CalendarTaskKind.MILESTONE
        !task.dueDate.isNullOrBlank() || !task.hasRecurrence.isNullOrBlank() -> CalendarTaskKind.REMINDER
        else -> CalendarTaskKind.TODO
    }
}

private fun cleanCalendarTaskTitle(rawText: String): String {
    val titleMatch = Regex("""title:\[(.*?)\]""").find(rawText)?.groupValues?.getOrNull(1)
    if (!titleMatch.isNullOrBlank()) return titleMatch
    return rawText
        .replace(Regex("""(?:url|favicon|image|audio):\[.*?\]"""), "")
        .replace(Regex("""\b(?:due|start|end|rec|spent):\S+"""), "")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
        .ifBlank { rawText }
}

private fun buildCalendarSubtitle(task: TaskItem): String {
    val timeLabel = when {
        !task.startTime.isNullOrBlank() && !task.endTime.isNullOrBlank() -> "${task.startTime} - ${task.endTime}"
        !task.startTime.isNullOrBlank() -> "Desde ${task.startTime}"
        else -> "Todo el día"
    }
    val tags = (task.projects.filter { !it.startsWith("id_") }.map { "+$it" } + task.contexts.map { "@$it" })
        .take(2)
        .joinToString(" ")
    return if (tags.isNotBlank()) "$timeLabel · $tags" else timeLabel
}

private fun buildMonthGrid(year: Int, month: Int): List<List<MonthDayCell?>> {
    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val leadingBlanks = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 0
        Calendar.TUESDAY -> 1
        Calendar.WEDNESDAY -> 2
        Calendar.THURSDAY -> 3
        Calendar.FRIDAY -> 4
        Calendar.SATURDAY -> 5
        Calendar.SUNDAY -> 6
        else -> 0
    }

    val flatCells = mutableListOf<MonthDayCell?>()
    repeat(leadingBlanks) { flatCells.add(null) }
    for (day in 1..daysInMonth) {
        cal.set(Calendar.DAY_OF_MONTH, day)
        flatCells.add(MonthDayCell(dayNumber = day, isoDate = isoFmt.format(cal.time)))
    }
    while (flatCells.size % 7 != 0) {
        flatCells.add(null)
    }
    return flatCells.chunked(7)
}

private fun formatHeaderDate(isoDate: String): String {
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val parsed = runCatching { parser.parse(isoDate) }.getOrNull() ?: return isoDate
    val fmt = SimpleDateFormat("d MMM, yyyy", Locale("es", "ES"))
    return fmt.format(parsed).replace(".", "").replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale("es", "ES")) else it.toString()
    }
}

private fun formatHeaderWeekday(isoDate: String): String {
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val parsed = runCatching { parser.parse(isoDate) }.getOrNull() ?: return ""
    val fmt = SimpleDateFormat("EEEE", Locale("es", "ES"))
    return fmt.format(parsed).replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale("es", "ES")) else it.toString()
    }
}

private fun formatMonthYear(year: Int, month: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val fmt = SimpleDateFormat("MMMM yyyy", Locale("es", "ES"))
    return fmt.format(cal.time).replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale("es", "ES")) else it.toString()
    }
}

private fun resolveDaySectionTitle(selectedDate: String, todayStr: String): String {
    if (selectedDate == todayStr) return "Tareas de hoy"
    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    val todayParsed = runCatching { isoFmt.parse(todayStr) }.getOrNull()
    if (todayParsed != null) cal.time = todayParsed
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayStr = isoFmt.format(cal.time)
    cal.add(Calendar.DAY_OF_YEAR, 2)
    val tomorrowStr = isoFmt.format(cal.time)
    if (selectedDate == yesterdayStr) return "Tareas de ayer"
    if (selectedDate == tomorrowStr) return "Tareas de mañana"

    val parsed = runCatching { isoFmt.parse(selectedDate) }.getOrNull() ?: return "Tareas del día"
    val fmt = SimpleDateFormat("d MMM", Locale("es", "ES"))
    return "Tareas del ${fmt.format(parsed).replace(".", "")}"
}
