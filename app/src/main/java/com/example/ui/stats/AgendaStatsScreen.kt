package com.example.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.TaskItem
import com.example.data.model.TodoTxtParser
import com.example.ui.tasks.TaskViewModel
import com.example.ui.theme.PrimaryRed
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaStatsScreen(
    taskViewModel: TaskViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by taskViewModel.uiState.collectAsStateWithLifecycle()
    val tasks = uiState.tasks

    val todayStr = remember { TodoTxtParser.getTodayString() }
    val tomorrowStr = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 1)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    val in7DaysStr = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 7)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    val thirtyDaysAgoStr = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -30)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    var selectedTimelineDate by remember { mutableStateOf(todayStr) }

    // Metrics calculations
    val todayDueCount = remember(tasks) { tasks.count { !it.isCompleted && it.dueDate == todayStr } }
    val tomorrowDueCount = remember(tasks) { tasks.count { !it.isCompleted && it.dueDate == tomorrowStr } }
    val inSevenDaysDueCount = remember(tasks) { tasks.count { !it.isCompleted && it.dueDate != null && it.dueDate > todayStr && it.dueDate <= in7DaysStr } }

    val createdLast30 = remember(tasks) { tasks.count { it.creationDate != null && it.creationDate >= thirtyDaysAgoStr } }
    val completedLast30 = remember(tasks) { tasks.count { it.isCompleted && (it.completionDate ?: it.creationDate ?: todayStr) >= thirtyDaysAgoStr } }
    val completionRate = remember(createdLast30, completedLast30) {
        if (createdLast30 > 0) ((completedLast30.toFloat() / createdLast30.toFloat()) * 100).toInt() else 0
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Estadísticas", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = "Your Agenda",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Grid of Stats Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Large Card Today
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .height(180.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = todayDueCount.toString(),
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                            color = PrimaryRed
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tasks Due Today",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Two smaller cards stacked
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(180.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCardSmall(
                        value = tomorrowDueCount.toString(),
                        label = "Due Tomorrow",
                        modifier = Modifier.weight(1f)
                    )
                    StatCardSmall(
                        value = inSevenDaysDueCount.toString(),
                        label = "Due in 7 Days",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Productivity Score
            Text(
                text = "Productivity Score",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ScoreRow(label = "Task created in the last 30 days:", value = createdLast30.toString())
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ScoreRow(label = "Task completed in the last 30 days:", value = completedLast30.toString())
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ScoreRow(label = "Task completion rate:", value = "$completionRate %")
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Timeline Header
            val monthFormatter = remember { SimpleDateFormat("MMMM yyyy", Locale("es", "ES")) }
            Text(
                text = monthFormatter.format(Date()).replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = if (selectedTimelineDate == todayStr) "Hoy" else selectedTimelineDate,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Timeline Days Selector
            val weekDays = remember { getWeekDates() }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                weekDays.forEach { (dateStr, dayShort, dayNum) ->
                    val isSelected = dateStr == selectedTimelineDate
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedTimelineDate = dateStr }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        Text(
                            text = dayShort,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) PrimaryRed else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = dayNum,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) PrimaryRed else MaterialTheme.colorScheme.onSurface
                            )
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(PrimaryRed)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Scheduled tasks for the selected timeline day
            val dayTasks = remember(tasks, selectedTimelineDate) {
                tasks.filter { (it.dueDate == selectedTimelineDate || it.creationDate == selectedTimelineDate) && !it.isSubtask }
            }

            if (dayTasks.isEmpty()) {
                Text(
                    text = "No hay tareas programadas para este día.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    dayTasks.forEachIndexed { index, task ->
                        TimelineCard(task = task, isActive = index == 0 && !task.isCompleted)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCardSmall(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = PrimaryRed
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ScoreRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp)
        ) {
            Text(
                text = value,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun TimelineCard(task: TaskItem, isActive: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        // Dot indicator
        Box(
            modifier = Modifier
                .padding(top = 16.dp, end = 12.dp)
                .size(14.dp)
                .clip(CircleShape)
                .background(if (isActive) PrimaryRed else MaterialTheme.colorScheme.surfaceVariant)
                .border(2.dp, if (isActive) PrimaryRed else MaterialTheme.colorScheme.outline, CircleShape)
        )

        Card(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isActive) PrimaryRed else MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = task.text,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) Color.White else MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    if (!task.startTime.isNullOrEmpty()) {
                        Text(
                            text = "${task.startTime}${task.endTime?.let { " - $it" } ?: ""}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isActive) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
                if (task.projects.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = task.projects.joinToString(", ") { "#$it" },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = if (isActive) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    }
}

private fun getWeekDates(): List<Triple<String, String, String>> {
    val list = mutableListOf<Triple<String, String, String>>()
    val cal = Calendar.getInstance()
    // Move to start of current week (Monday)
    val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
    val diff = (dayOfWeek + 5) % 7
    cal.add(Calendar.DAY_OF_YEAR, -diff)

    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayShortFormat = SimpleDateFormat("EEE", Locale("es", "ES"))

    for (i in 0 until 7) {
        val dateStr = dateFormat.format(cal.time)
        val dayShort = dayShortFormat.format(cal.time).replaceFirstChar { it.uppercase() }
        val dayNum = cal.get(Calendar.DAY_OF_MONTH).toString()
        list.add(Triple(dateStr, dayShort, dayNum))
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return list
}
