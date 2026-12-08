package com.example.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.TaskItem
import com.example.data.model.TodoTxtParser
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ReminderDisplayData(
    val listTitle: String,
    val taskTitle: String,
    val subtitle: String,
    val dateTimeLabel: String,
    val priority: String? = null
)

object ReminderDisplayFormatter {

    private val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val spanishDateFormat = SimpleDateFormat("d MMM", Locale("es", "ES"))

    fun formatTask(
        task: TaskItem,
        reminderType: String = TaskReminderReceiver.TYPE_DUE,
        timeInfo: String = "",
        defaultTime: String = "09:00"
    ): ReminderDisplayData {
        return formatRaw(
            rawText = task.text,
            projects = task.projects,
            contexts = task.contexts,
            priority = task.priority,
            dueDate = task.dueDate,
            startTime = task.startTime,
            endTime = task.endTime,
            reminderType = reminderType,
            timeInfo = timeInfo,
            defaultTime = defaultTime
        )
    }

    fun formatRaw(
        rawText: String,
        projects: List<String> = emptyList(),
        contexts: List<String> = emptyList(),
        priority: String? = null,
        dueDate: String? = null,
        startTime: String? = null,
        endTime: String? = null,
        reminderType: String = TaskReminderReceiver.TYPE_DUE,
        timeInfo: String = "",
        defaultTime: String = "09:00"
    ): ReminderDisplayData {
        val visibleProjects = projects.filter { !it.startsWith("id_") && !it.equals("compartido", ignoreCase = true) }
        val listTitle = when {
            visibleProjects.isNotEmpty() -> visibleProjects.first()
            projects.any { it.equals("compartido", ignoreCase = true) } -> "Compartido"
            else -> "Recordatorios"
        }

        val hasAudio = rawText.contains("audio:[")
        var cleanTitle = rawText
            .replace(Regex("""title:\[(.*?)\]\s*url:\[(.*?)\](?:\s*favicon:\[(.*?)\])?(?:\s*image:\[(.*?)\])?""")) { match ->
                match.groupValues[1].ifBlank { match.groupValues[2] }
            }
            .replace(Regex("""favicon:\[.*?\]"""), "")
            .replace(Regex("""image:\[.*?\]"""), "")
            .replace(Regex("""audio:\[.*?\]"""), "")
            .replace(Regex("""due:\S+"""), "")
            .replace(Regex("""start:\S+"""), "")
            .replace(Regex("""end:\S+"""), "")
            .replace(Regex("""spent:\S+"""), "")
            .replace(Regex("""rec:\S+"""), "")
            .replace(Regex("""\+id_[^\s/]+"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()

        if (visibleProjects.isNotEmpty()) {
            cleanTitle = cleanTitle.replace("+${visibleProjects.first()}", "").replace(Regex("""\s{2,}"""), " ").trim()
        }
        if (cleanTitle.isBlank()) {
            cleanTitle = if (hasAudio) "Nota de voz" else "Tarea pendiente"
        }

        val reminderCue = when (reminderType) {
            TaskReminderReceiver.TYPE_START -> "Inicio de tarea"
            TaskReminderReceiver.TYPE_ADVANCE -> if (timeInfo.isNotBlank()) "Recordatorio ($timeInfo)" else "Recordatorio anticipado"
            else -> "Vencimiento"
        }
        val subtitleParts = mutableListOf<String>()
        if (hasAudio && !cleanTitle.equals("Nota de voz", ignoreCase = true)) {
            subtitleParts.add("Nota de voz")
        }
        if (contexts.isNotEmpty()) {
            subtitleParts.add(contexts.joinToString(" ") { "@$it" })
        }
        val extraProjects = visibleProjects.drop(1)
        if (extraProjects.isNotEmpty()) {
            subtitleParts.add(extraProjects.joinToString(" ") { "+$it" })
        }
        if (subtitleParts.isEmpty()) {
            subtitleParts.add(reminderCue)
        }

        val effectiveTime = when (reminderType) {
            TaskReminderReceiver.TYPE_START -> startTime?.takeIf { it.isNotBlank() } ?: timeInfo.takeIf { it.contains(":") }
            TaskReminderReceiver.TYPE_ADVANCE -> defaultTime.takeIf { it.isNotBlank() }
            else -> endTime?.takeIf { it.isNotBlank() }
                ?: timeInfo.takeIf { it.contains(":") }
                ?: defaultTime.takeIf { it.isNotBlank() }
        }

        val dateTimeLabel = formatSpanishDateTime(dueDate, effectiveTime)

        return ReminderDisplayData(
            listTitle = listTitle,
            taskTitle = cleanTitle,
            subtitle = subtitleParts.joinToString(" · "),
            dateTimeLabel = dateTimeLabel,
            priority = priority
        )
    }

    fun formatSpanishDateTime(dateStr: String?, timeStr: String?): String {
        val todayStr = TodoTxtParser.getTodayString()
        val calTomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val tomorrowStr = isoFormat.format(calTomorrow.time)
        val calYesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterdayStr = isoFormat.format(calYesterday.time)

        val datePart = when {
            dateStr.isNullOrBlank() -> "Hoy"
            dateStr == todayStr -> "Hoy"
            dateStr == tomorrowStr -> "Mañana"
            dateStr == yesterdayStr -> "Ayer"
            else -> runCatching {
                val parsed = isoFormat.parse(dateStr)
                if (parsed != null) spanishDateFormat.format(parsed) else dateStr
            }.getOrDefault(dateStr)
        }

        val cleanTime = timeStr?.trim()?.takeIf { it.isNotBlank() }
        return if (cleanTime != null) "$datePart, $cleanTime" else datePart
    }
}

object NotificationHelper {

    const val CHANNEL_ID = "wdtask_reminders_channel"
    const val CHANNEL_NAME = "Recordatorios de Tareas"
    const val CHANNEL_DESC = "Notificaciones de vencimiento, fecha límite e inicio de tareas"

    const val EXTRA_TASK_ID = "EXTRA_TASK_ID"
    const val EXTRA_NOTIFICATION_ID = "EXTRA_NOTIFICATION_ID"
    const val EXTRA_REMINDER_ACTION = "EXTRA_REMINDER_ACTION"
    const val EXTRA_FALLBACK_LIST = "EXTRA_FALLBACK_LIST"
    const val EXTRA_FALLBACK_TITLE = "EXTRA_FALLBACK_TITLE"
    const val EXTRA_FALLBACK_SUBTITLE = "EXTRA_FALLBACK_SUBTITLE"
    const val EXTRA_FALLBACK_DATETIME = "EXTRA_FALLBACK_DATETIME"
    const val EXTRA_FALLBACK_PRIORITY = "EXTRA_FALLBACK_PRIORITY"

    const val ACTION_MODE_OPEN = "open"
    const val ACTION_MODE_RESCHEDULE = "reschedule"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableVibration(true)
                enableLights(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    fun showTaskNotification(
        context: Context,
        notificationId: Int,
        title: String,
        content: String,
        taskId: Long = 0L,
        displayData: ReminderDisplayData? = null
    ) {
        createNotificationChannel(context)

        val resolved = displayData ?: ReminderDisplayData(
            listTitle = "Recordatorios",
            taskTitle = content,
            subtitle = title.replace("🔔 ", "").replace("⚠️ ", "").replace("⏰ ", ""),
            dateTimeLabel = "Hoy, ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())}",
            priority = "B"
        )

        val openPendingIntent = buildActivityPendingIntent(
            context = context,
            requestCode = notificationId * 10 + 1,
            taskId = taskId,
            notificationId = notificationId,
            actionMode = ACTION_MODE_OPEN,
            displayData = resolved
        )

        val reschedulePendingIntent = buildActivityPendingIntent(
            context = context,
            requestCode = notificationId * 10 + 2,
            taskId = taskId,
            notificationId = notificationId,
            actionMode = ACTION_MODE_RESCHEDULE,
            displayData = resolved
        )

        val completePendingIntent = buildReceiverPendingIntent(
            context = context,
            requestCode = notificationId * 10 + 3,
            action = TaskReminderReceiver.ACTION_COMPLETE,
            taskId = taskId,
            notificationId = notificationId,
            displayData = resolved
        )

        val dismissPendingIntent = buildReceiverPendingIntent(
            context = context,
            requestCode = notificationId * 10 + 4,
            action = TaskReminderReceiver.ACTION_DISMISS,
            taskId = taskId,
            notificationId = notificationId,
            displayData = resolved
        )

        val flagPendingIntent = buildReceiverPendingIntent(
            context = context,
            requestCode = notificationId * 10 + 5,
            action = TaskReminderReceiver.ACTION_CYCLE_PRIORITY,
            taskId = taskId,
            notificationId = notificationId,
            displayData = resolved
        )

        val flagDrawable = when (resolved.priority) {
            "A" -> R.drawable.ic_reminder_flag_red
            "C" -> R.drawable.ic_reminder_flag_blue
            else -> R.drawable.ic_reminder_flag_amber
        }

        val collapsedView = RemoteViews(context.packageName, R.layout.notification_reminder_collapsed).apply {
            setTextViewText(R.id.notif_collapsed_list, resolved.listTitle)
            setTextViewText(R.id.notif_collapsed_datetime, resolved.dateTimeLabel)
            setTextViewText(R.id.notif_collapsed_title, resolved.taskTitle)
            setOnClickPendingIntent(R.id.notif_collapsed_btn_complete, completePendingIntent)
            setOnClickPendingIntent(R.id.notif_collapsed_circle, completePendingIntent)
        }

        val expandedView = RemoteViews(context.packageName, R.layout.notification_reminder_expanded).apply {
            setTextViewText(R.id.notif_expanded_list, resolved.listTitle)
            setTextViewText(R.id.notif_expanded_title, resolved.taskTitle)
            if (resolved.subtitle.isBlank()) {
                setViewVisibility(R.id.notif_expanded_subtitle, View.GONE)
            } else {
                setViewVisibility(R.id.notif_expanded_subtitle, View.VISIBLE)
                setTextViewText(R.id.notif_expanded_subtitle, resolved.subtitle)
            }
            if (resolved.dateTimeLabel.isBlank()) {
                setViewVisibility(R.id.notif_expanded_datetime, View.GONE)
            } else {
                setViewVisibility(R.id.notif_expanded_datetime, View.VISIBLE)
                setTextViewText(R.id.notif_expanded_datetime, resolved.dateTimeLabel)
            }
            setImageViewResource(R.id.notif_btn_flag_icon, flagDrawable)

            setOnClickPendingIntent(R.id.notif_btn_dismiss, dismissPendingIntent)
            setOnClickPendingIntent(R.id.notif_task_circle, completePendingIntent)
            setOnClickPendingIntent(R.id.notif_btn_complete, completePendingIntent)
            setOnClickPendingIntent(R.id.notif_btn_reschedule, reschedulePendingIntent)
            setOnClickPendingIntent(R.id.notif_btn_open, openPendingIntent)
            setOnClickPendingIntent(R.id.notif_header_list_container, openPendingIntent)
            setOnClickPendingIntent(R.id.notif_btn_flag, flagPendingIntent)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFDB4C3F.toInt())
            .setContentTitle("${resolved.listTitle}: ${resolved.taskTitle}")
            .setContentText(
                listOf(resolved.subtitle, resolved.dateTimeLabel)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .ifBlank { content }
            )
            .setCustomContentView(collapsedView)
            .setCustomBigContentView(expandedView)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .build()

        try {
            val manager = NotificationManagerCompat.from(context)
            manager.notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Se ignora si falta permiso POST_NOTIFICATIONS en runtime
        }
    }

    private fun buildActivityPendingIntent(
        context: Context,
        requestCode: Int,
        taskId: Long,
        notificationId: Int,
        actionMode: String,
        displayData: ReminderDisplayData
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_REMINDER_ACTION, actionMode)
            putExtra(EXTRA_FALLBACK_LIST, displayData.listTitle)
            putExtra(EXTRA_FALLBACK_TITLE, displayData.taskTitle)
            putExtra(EXTRA_FALLBACK_SUBTITLE, displayData.subtitle)
            putExtra(EXTRA_FALLBACK_DATETIME, displayData.dateTimeLabel)
            putExtra(EXTRA_FALLBACK_PRIORITY, displayData.priority)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildReceiverPendingIntent(
        context: Context,
        requestCode: Int,
        action: String,
        taskId: Long,
        notificationId: Int,
        displayData: ReminderDisplayData
    ): PendingIntent {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            this.action = action
            putExtra(TaskReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(TaskReminderReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_FALLBACK_LIST, displayData.listTitle)
            putExtra(EXTRA_FALLBACK_TITLE, displayData.taskTitle)
            putExtra(EXTRA_FALLBACK_SUBTITLE, displayData.subtitle)
            putExtra(EXTRA_FALLBACK_DATETIME, displayData.dateTimeLabel)
            putExtra(EXTRA_FALLBACK_PRIORITY, displayData.priority)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
