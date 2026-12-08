package com.example.ui.tasks.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.TaskItem
import com.example.data.model.TodoTxtParser
import com.example.notification.NotificationHelper
import com.example.notification.ReminderDisplayData
import com.example.notification.ReminderDisplayFormatter
import com.example.ui.theme.PriorityA
import com.example.ui.theme.PriorityB
import com.example.ui.theme.PriorityC
import com.example.ui.theme.PriorityNone
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ReminderLaunchPayload(
    val id: Long = System.nanoTime(),
    val taskId: Long,
    val notificationId: Int,
    val actionMode: String = NotificationHelper.ACTION_MODE_OPEN,
    val fallbackListTitle: String = "Recordatorios",
    val fallbackTaskTitle: String = "Tarea pendiente",
    val fallbackSubtitle: String = "",
    val fallbackDateTime: String = "",
    val fallbackPriority: String? = null
)

@Composable
fun ReminderOverlayDialog(
    payload: ReminderLaunchPayload,
    task: TaskItem?,
    availableProjects: List<String>,
    onDismiss: () -> Unit,
    onCompleteTask: (TaskItem) -> Unit,
    onRescheduleTask: (TaskItem, String?, String?) -> Unit,
    onSetPriority: (TaskItem, String?) -> Unit,
    onSetProject: (TaskItem, String?) -> Unit,
    onOpenFullEditor: (TaskItem) -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val appRed = MaterialTheme.colorScheme.primary
    val cardBg = if (isDark) Color(0xFF262628) else Color(0xFFF2F2F7)
    val pillBg = if (isDark) Color(0xFF3A3A3C) else Color.White
    val mutedText = if (isDark) Color(0xFFAEAEB2) else Color(0xFF6E6E73)
    val dottedColor = if (isDark) Color(0xFF8E8E93) else Color(0xFFB0B0B8)
    val closeBg = if (isDark) Color(0xFF545458) else Color(0xFFC7C7CC)

    val displayData: ReminderDisplayData = remember(task, payload) {
        if (task != null) {
            ReminderDisplayFormatter.formatTask(task)
        } else {
            ReminderDisplayData(
                listTitle = payload.fallbackListTitle,
                taskTitle = payload.fallbackTaskTitle,
                subtitle = payload.fallbackSubtitle,
                dateTimeLabel = payload.fallbackDateTime,
                priority = payload.fallbackPriority
            )
        }
    }

    var projectMenuOpen by remember { mutableStateOf(false) }
    var showReschedulePanel by remember(payload.id) {
        mutableStateOf(payload.actionMode == NotificationHelper.ACTION_MODE_RESCHEDULE)
    }
    var showPriorityPanel by remember { mutableStateOf(false) }

    val isoFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val todayStr = remember { TodoTxtParser.getTodayString() }
    val tomorrowStr = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }.let { isoFormat.format(it.time) }
    }
    val nextWeekStr = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 7) }.let { isoFormat.format(it.time) }
    }
    val oneHourLaterTime = remember {
        Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
            .let { SimpleDateFormat("HH:mm", Locale.US).format(it.time) }
    }

    var customDate by remember(task?.dueDate) { mutableStateOf(task?.dueDate ?: todayStr) }
    var customTime by remember(task?.startTime, task?.endTime) {
        mutableStateOf(task?.startTime ?: task?.endTime ?: "09:00")
    }

    val flagTint = when (displayData.priority) {
        "A" -> PriorityA
        "B" -> PriorityB
        "C" -> PriorityC
        else -> PriorityB
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cardBg,
            tonalElevation = 6.dp,
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                // Top Header Row: Red Project/List + Chevron on left, circular X on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = task != null) { projectMenuOpen = true }
                                .padding(vertical = 2.dp, horizontal = 2.dp)
                        ) {
                            Text(
                                text = displayData.listTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                ),
                                color = appRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Cambiar lista o proyecto",
                                tint = appRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (task != null) {
                            DropdownMenu(
                                expanded = projectMenuOpen,
                                onDismissRequest = { projectMenuOpen = false }
                            ) {
                                availableProjects.filter { !it.startsWith("id_") }.sorted().forEach { proj ->
                                    DropdownMenuItem(
                                        text = { Text("+$proj") },
                                        onClick = {
                                            onSetProject(task, proj)
                                            projectMenuOpen = false
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Sin proyecto (Recordatorios)") },
                                    onClick = {
                                        onSetProject(task, null)
                                        projectMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(closeBg)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar recordatorio",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Middle Task Content Row: Dotted circle checkbox + Title + Subtitle + Date/Time
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 3.dp, end = 12.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (task != null) {
                                    onCompleteTask(task)
                                }
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(22.dp)) {
                            drawCircle(
                                color = dottedColor,
                                style = Stroke(
                                    width = 4f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                )
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayData.taskTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 23.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (displayData.subtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = displayData.subtitle,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = mutedText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (displayData.dateTimeLabel.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = displayData.dateTimeLabel,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = mutedText
                            )
                        }
                    }
                }

                // Inline Quick Reschedule Panel
                AnimatedVisibility(visible = showReschedulePanel && task != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider()
                        Text(
                            text = "Reprogramar recordatorio",
                            style = MaterialTheme.typography.labelLarge,
                            color = appRed,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = customDate == todayStr && customTime == oneHourLaterTime,
                                onClick = {
                                    if (task != null) {
                                        onRescheduleTask(task, todayStr, oneHourLaterTime)
                                        onDismiss()
                                    }
                                },
                                label = { Text("+1 hora") }
                            )
                            FilterChip(
                                selected = customDate == todayStr,
                                onClick = { customDate = todayStr },
                                label = { Text("Hoy") }
                            )
                            FilterChip(
                                selected = customDate == tomorrowStr,
                                onClick = { customDate = tomorrowStr },
                                label = { Text("Mañana") }
                            )
                            FilterChip(
                                selected = customDate == nextWeekStr,
                                onClick = { customDate = nextWeekStr },
                                label = { Text("Próx. semana") }
                            )
                            FilterChip(
                                selected = customDate.isBlank(),
                                onClick = {
                                    if (task != null) {
                                        onRescheduleTask(task, null, null)
                                        onDismiss()
                                    }
                                },
                                label = { Text("Quitar fecha") }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customDate,
                                onValueChange = { customDate = it },
                                label = { Text("Fecha") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = customTime,
                                onValueChange = { customTime = it },
                                label = { Text("Hora") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                            Button(
                                onClick = {
                                    if (task != null) {
                                        onRescheduleTask(
                                            task,
                                            customDate.trim().ifBlank { null },
                                            customTime.trim().ifBlank { null }
                                        )
                                        onDismiss()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = appRed)
                            ) {
                                Text("Aplicar")
                            }
                        }
                    }
                }

                // Inline Priority Picker Panel
                AnimatedVisibility(visible = showPriorityPanel && task != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider()
                        Text(
                            text = "Prioridad",
                            style = MaterialTheme.typography.labelLarge,
                            color = appRed,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "A" to "Alta (A)",
                                "B" to "Media (B)",
                                "C" to "Baja (C)",
                                null to "Ninguna"
                            ).forEach { (code, label) ->
                                FilterChip(
                                    selected = task?.priority == code,
                                    onClick = {
                                        if (task != null) {
                                            onSetPriority(task, code)
                                            showPriorityPanel = false
                                        }
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Bottom Action Row: Left floating pill (Calendar+Clock, Send/Open, Flag) & Right red Circle Check
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = pillBg,
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (task != null) {
                                        showPriorityPanel = false
                                        showReschedulePanel = !showReschedulePanel
                                    }
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EditCalendar,
                                    contentDescription = "Reprogramar recordatorio",
                                    tint = if (showReschedulePanel) appRed else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (task != null) {
                                        onDismiss()
                                        onOpenFullEditor(task)
                                    } else {
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Send,
                                    contentDescription = "Abrir o editar tarea",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (task != null) {
                                        showReschedulePanel = false
                                        showPriorityPanel = !showPriorityPanel
                                    }
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Flag,
                                    contentDescription = "Cambiar prioridad",
                                    tint = if (displayData.priority != null || task != null) flagTint else PriorityNone
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(appRed)
                            .clickable {
                                if (task != null) {
                                    onCompleteTask(task)
                                }
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Completar tarea",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}
