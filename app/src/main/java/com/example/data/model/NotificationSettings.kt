package com.example.data.model

import androidx.compose.runtime.Immutable

/**
 * Settings for system task reminders and notifications.
 */
@Immutable
data class NotificationSettings(
    val enabled: Boolean = true,
    val notifyOnStart: Boolean = true,
    val notifyOnDue: Boolean = true,
    val reminderDaysBefore: Int = 1, // 0 = mismo día, 1 = 1 día antes, 2 = 2 días antes, etc.
    val defaultReminderTime: String = "09:00" // HH:MM para notificaciones basadas solo en fecha
)
