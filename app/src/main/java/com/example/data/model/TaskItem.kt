package com.example.data.model

import androidx.compose.runtime.Immutable

/**
 * Domain model representing a single task item according to the todo.txt standard,
 * extended with wdtask extensions (subtasks, markdown attachments, time tracking, etc.).
 */
@Immutable
data class TaskItem(
    val id: Long = 0L,
    val originalLine: String,
    val isCompleted: Boolean = false,
    val priority: String? = null, // "A", "B", "C" or null
    val creationDate: String? = null, // YYYY-MM-DD
    val completionDate: String? = null, // YYYY-MM-DD
    val text: String,
    val dueDate: String? = null, // YYYY-MM-DD
    val projects: List<String> = emptyList(), // without '+'
    val contexts: List<String> = emptyList(), // without '@'
    val hasRecurrence: String? = null, // e.g. "daily", "weekly"
    val isSubtask: Boolean = false,
    val parentKey: String? = null, // e.g. "+id_abc" or "@context"
    val mdLinks: List<String> = emptyList(), // e.g. ["notes.md"]
    val startTime: String? = null, // HH:MM
    val endTime: String? = null, // HH:MM
    val spentMinutes: Int = 0,
    val sortOrder: Int = 0,
    val isLocallyModified: Boolean = false
) {
    /**
     * Formats spent minutes into human-readable representation: "1h 30m" or "45m".
     */
    val formattedSpentTime: String
        get() {
            if (spentMinutes <= 0) return ""
            val h = spentMinutes / 60
            val m = spentMinutes % 60
            return if (h > 0) "${h}h ${if (m > 0) "${m}m" else ""}".trim() else "${m}m"
        }

    /**
     * Checks if task is overdue given today's date (YYYY-MM-DD).
     */
    fun isOverdue(today: String): Boolean {
        return !isCompleted && dueDate != null && dueDate < today
    }
}
