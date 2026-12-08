package com.example.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.model.NotificationSettings
import com.example.data.model.TaskItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object NotificationScheduler {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.US)

    fun scheduleAlarmsForTasks(
        context: Context,
        tasks: List<TaskItem>,
        settings: NotificationSettings
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        for (task in tasks) {
            if (!settings.enabled || task.isCompleted) {
                cancelAlarmsForTask(context, alarmManager, task.id)
            } else {
                scheduleAlarmsForTask(context, alarmManager, task, settings)
            }
        }
    }

    fun cancelAlarmsForTask(context: Context, alarmManager: AlarmManager, taskId: Long) {
        val types = listOf(1, 2, 3)
        for (suffix in types) {
            val reqCode = (taskId.toInt() * 10) + suffix
            val intent = Intent(context, TaskReminderReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    private fun scheduleAlarmsForTask(
        context: Context,
        alarmManager: AlarmManager,
        task: TaskItem,
        settings: NotificationSettings
    ) {
        val now = System.currentTimeMillis()

        // 1. Notificación de inicio de tarea (start:HH:MM)
        if (settings.notifyOnStart && !task.startTime.isNullOrEmpty()) {
            val startMillis = parseDateTimeToMillis(
                dateStr = task.dueDate ?: task.creationDate ?: dateFormat.format(Date()),
                timeStr = task.startTime
            )
            if (startMillis != null && startMillis > now) {
                val reqCode = (task.id.toInt() * 10) + 1
                setAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    triggerAtMillis = startMillis,
                    requestCode = reqCode,
                    task = task,
                    reminderType = TaskReminderReceiver.TYPE_START,
                    timeInfo = task.startTime
                )
            }
        }

        // 2. Notificación de fecha de vencimiento y hora límite
        if (settings.notifyOnDue && !task.dueDate.isNullOrEmpty()) {
            val dueTime = task.endTime ?: settings.defaultReminderTime
            val dueMillis = parseDateTimeToMillis(
                dateStr = task.dueDate,
                timeStr = dueTime
            )
            if (dueMillis != null && dueMillis > now) {
                val reqCode = (task.id.toInt() * 10) + 3
                setAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    triggerAtMillis = dueMillis,
                    requestCode = reqCode,
                    task = task,
                    reminderType = TaskReminderReceiver.TYPE_DUE,
                    timeInfo = if (!task.endTime.isNullOrEmpty()) task.endTime else ""
                )
            }

            // 3. Recordatorio anticipado (N días antes)
            if (settings.reminderDaysBefore > 0) {
                val advanceDateStr = subtractDaysFromDate(task.dueDate, settings.reminderDaysBefore)
                val advanceMillis = parseDateTimeToMillis(
                    dateStr = advanceDateStr,
                    timeStr = settings.defaultReminderTime
                )
                if (advanceMillis != null && advanceMillis > now) {
                    val reqCode = (task.id.toInt() * 10) + 2
                    setAlarm(
                        context = context,
                        alarmManager = alarmManager,
                        triggerAtMillis = advanceMillis,
                        requestCode = reqCode,
                        task = task,
                        reminderType = TaskReminderReceiver.TYPE_ADVANCE,
                        timeInfo = "${settings.reminderDaysBefore}d antes",
                        defaultTime = settings.defaultReminderTime
                    )
                }
            }
        }
    }

    private fun setAlarm(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        requestCode: Int,
        task: TaskItem,
        reminderType: String,
        timeInfo: String,
        defaultTime: String = "09:00"
    ) {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            putExtra(TaskReminderReceiver.EXTRA_TASK_ID, task.id)
            putExtra(TaskReminderReceiver.EXTRA_TASK_TEXT, task.text)
            putExtra(TaskReminderReceiver.EXTRA_REMINDER_TYPE, reminderType)
            putExtra(TaskReminderReceiver.EXTRA_TIME_INFO, timeInfo)
            putStringArrayListExtra(TaskReminderReceiver.EXTRA_TASK_PROJECTS, ArrayList(task.projects))
            putStringArrayListExtra(TaskReminderReceiver.EXTRA_TASK_CONTEXTS, ArrayList(task.contexts))
            putExtra(TaskReminderReceiver.EXTRA_TASK_PRIORITY, task.priority)
            putExtra(TaskReminderReceiver.EXTRA_TASK_DUE_DATE, task.dueDate)
            putExtra(TaskReminderReceiver.EXTRA_TASK_START_TIME, task.startTime)
            putExtra(TaskReminderReceiver.EXTRA_TASK_END_TIME, task.endTime)
            putExtra(TaskReminderReceiver.EXTRA_DEFAULT_TIME, defaultTime)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } catch (_: SecurityException) {
            // Fallback estándar si los permisos de exact alarm cambian en runtime
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun parseDateTimeToMillis(dateStr: String, timeStr: String): Long? {
        return try {
            val date = dateFormat.parse(dateStr) ?: return null
            val timeParts = timeStr.split(":")
            val hour = timeParts.getOrNull(0)?.toIntOrNull() ?: 9
            val minute = timeParts.getOrNull(1)?.toIntOrNull() ?: 0

            val cal = Calendar.getInstance().apply {
                time = date
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis
        } catch (_: Exception) {
            null
        }
    }

    private fun subtractDaysFromDate(dateStr: String, days: Int): String {
        return try {
            val date = dateFormat.parse(dateStr) ?: return dateStr
            val cal = Calendar.getInstance().apply {
                time = date
                add(Calendar.DAY_OF_YEAR, -days)
            }
            dateFormat.format(cal.time)
        } catch (_: Exception) {
            dateStr
        }
    }
}
