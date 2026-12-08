package com.example.notification

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.example.WdTaskApplication
import com.example.data.model.TodoTxtParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TaskReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, 0L)
        val reminderType = intent.getStringExtra(EXTRA_REMINDER_TYPE) ?: TYPE_DUE
        val explicitNotifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val notificationId = if (explicitNotifId > 0) {
            explicitNotifId
        } else {
            (taskId.toInt() * 10) + when (reminderType) {
                TYPE_START -> 1
                TYPE_ADVANCE -> 2
                else -> 3
            }
        }

        when (intent.action) {
            ACTION_DISMISS -> {
                NotificationManagerCompat.from(context).cancel(notificationId)
                return
            }

            ACTION_COMPLETE -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val container = (context.applicationContext as? WdTaskApplication)?.container
                        if (taskId > 0L && container != null) {
                            val task = container.taskRepository.getTaskById(taskId)
                            if (task != null && !task.isCompleted) {
                                val updated = task.copy(
                                    isCompleted = true,
                                    completionDate = TodoTxtParser.getTodayString()
                                )
                                container.taskRepository.updateTask(updated)
                                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                                if (alarmManager != null) {
                                    NotificationScheduler.cancelAlarmsForTask(context, alarmManager, taskId)
                                }
                                container.taskRepository.saveToWebDav()
                            }
                        }
                        NotificationManagerCompat.from(context).cancel(notificationId)
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Tarea completada", Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
                return
            }

            ACTION_CYCLE_PRIORITY -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val container = (context.applicationContext as? WdTaskApplication)?.container
                        if (taskId > 0L && container != null) {
                            val task = container.taskRepository.getTaskById(taskId)
                            if (task != null) {
                                val nextPriority = nextPriorityCycle(task.priority)
                                val updated = task.copy(priority = nextPriority)
                                container.taskRepository.updateTask(updated)
                                container.taskRepository.saveToWebDav()
                                val display = ReminderDisplayFormatter.formatTask(updated)
                                NotificationHelper.showTaskNotification(
                                    context = context,
                                    notificationId = notificationId,
                                    title = display.listTitle,
                                    content = display.taskTitle,
                                    taskId = task.id,
                                    displayData = display
                                )
                            }
                        } else {
                            val currentPriority = intent.getStringExtra(NotificationHelper.EXTRA_FALLBACK_PRIORITY)
                            val nextPriority = nextPriorityCycle(currentPriority)
                            val fallbackDisplay = ReminderDisplayData(
                                listTitle = intent.getStringExtra(NotificationHelper.EXTRA_FALLBACK_LIST) ?: "Recordatorios",
                                taskTitle = intent.getStringExtra(NotificationHelper.EXTRA_FALLBACK_TITLE) ?: "Tarea de prueba",
                                subtitle = intent.getStringExtra(NotificationHelper.EXTRA_FALLBACK_SUBTITLE) ?: "",
                                dateTimeLabel = intent.getStringExtra(NotificationHelper.EXTRA_FALLBACK_DATETIME) ?: "Hoy",
                                priority = nextPriority
                            )
                            NotificationHelper.showTaskNotification(
                                context = context,
                                notificationId = notificationId,
                                title = fallbackDisplay.listTitle,
                                content = fallbackDisplay.taskTitle,
                                taskId = 0L,
                                displayData = fallbackDisplay
                            )
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
                return
            }
        }

        // Standard reminder alarm trigger
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = (context.applicationContext as? WdTaskApplication)?.container
                val liveTask = if (taskId > 0L && container != null) {
                    container.taskRepository.getTaskById(taskId)
                } else null

                if (liveTask != null && liveTask.isCompleted) {
                    return@launch
                }

                val timeInfo = intent.getStringExtra(EXTRA_TIME_INFO) ?: ""
                val defaultTime = intent.getStringExtra(EXTRA_DEFAULT_TIME) ?: "09:00"

                val displayData = if (liveTask != null) {
                    ReminderDisplayFormatter.formatTask(
                        task = liveTask,
                        reminderType = reminderType,
                        timeInfo = timeInfo,
                        defaultTime = defaultTime
                    )
                } else {
                    val taskText = intent.getStringExtra(EXTRA_TASK_TEXT) ?: "Tarea pendiente"
                    val projects = intent.getStringArrayListExtra(EXTRA_TASK_PROJECTS) ?: arrayListOf()
                    val contexts = intent.getStringArrayListExtra(EXTRA_TASK_CONTEXTS) ?: arrayListOf()
                    val priority = intent.getStringExtra(EXTRA_TASK_PRIORITY)
                    val dueDate = intent.getStringExtra(EXTRA_TASK_DUE_DATE)
                    val startTime = intent.getStringExtra(EXTRA_TASK_START_TIME)
                    val endTime = intent.getStringExtra(EXTRA_TASK_END_TIME)
                    ReminderDisplayFormatter.formatRaw(
                        rawText = taskText,
                        projects = projects,
                        contexts = contexts,
                        priority = priority,
                        dueDate = dueDate,
                        startTime = startTime,
                        endTime = endTime,
                        reminderType = reminderType,
                        timeInfo = timeInfo,
                        defaultTime = defaultTime
                    )
                }

                NotificationHelper.showTaskNotification(
                    context = context,
                    notificationId = notificationId,
                    title = displayData.listTitle,
                    content = displayData.taskTitle,
                    taskId = taskId,
                    displayData = displayData
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun nextPriorityCycle(current: String?): String? = when (current) {
        null -> "A"
        "A" -> "B"
        "B" -> "C"
        else -> null
    }

    companion object {
        const val EXTRA_TASK_ID = "EXTRA_TASK_ID"
        const val EXTRA_NOTIFICATION_ID = "EXTRA_NOTIFICATION_ID"
        const val EXTRA_TASK_TEXT = "EXTRA_TASK_TEXT"
        const val EXTRA_REMINDER_TYPE = "EXTRA_REMINDER_TYPE"
        const val EXTRA_TIME_INFO = "EXTRA_TIME_INFO"
        const val EXTRA_TASK_PROJECTS = "EXTRA_TASK_PROJECTS"
        const val EXTRA_TASK_CONTEXTS = "EXTRA_TASK_CONTEXTS"
        const val EXTRA_TASK_PRIORITY = "EXTRA_TASK_PRIORITY"
        const val EXTRA_TASK_DUE_DATE = "EXTRA_TASK_DUE_DATE"
        const val EXTRA_TASK_START_TIME = "EXTRA_TASK_START_TIME"
        const val EXTRA_TASK_END_TIME = "EXTRA_TASK_END_TIME"
        const val EXTRA_DEFAULT_TIME = "EXTRA_DEFAULT_TIME"

        const val TYPE_START = "start"
        const val TYPE_DUE = "due"
        const val TYPE_ADVANCE = "advance"

        const val ACTION_COMPLETE = "com.example.wdtask.ACTION_REMINDER_COMPLETE"
        const val ACTION_DISMISS = "com.example.wdtask.ACTION_REMINDER_DISMISS"
        const val ACTION_CYCLE_PRIORITY = "com.example.wdtask.ACTION_REMINDER_CYCLE_PRIORITY"
    }
}
