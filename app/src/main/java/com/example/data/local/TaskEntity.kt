package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.TaskItem

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val originalLine: String,
    val isCompleted: Boolean,
    val priority: String?,
    val creationDate: String?,
    val completionDate: String?,
    val text: String,
    val dueDate: String?,
    val projects: String, // Comma-separated
    val contexts: String, // Comma-separated
    val hasRecurrence: String?,
    val isSubtask: Boolean,
    val parentKey: String?,
    val mdLinks: String, // Comma-separated
    val startTime: String?,
    val endTime: String?,
    val spentMinutes: Int,
    val sortOrder: Int,
    val isLocallyModified: Boolean
) {
    fun toDomain(): TaskItem {
        return TaskItem(
            id = id,
            originalLine = originalLine,
            isCompleted = isCompleted,
            priority = priority,
            creationDate = creationDate,
            completionDate = completionDate,
            text = text,
            dueDate = dueDate,
            projects = if (projects.isEmpty()) emptyList() else projects.split(",").filter { it.isNotBlank() },
            contexts = if (contexts.isEmpty()) emptyList() else contexts.split(",").filter { it.isNotBlank() },
            hasRecurrence = hasRecurrence,
            isSubtask = isSubtask,
            parentKey = parentKey,
            mdLinks = if (mdLinks.isEmpty()) emptyList() else mdLinks.split(",").filter { it.isNotBlank() },
            startTime = startTime,
            endTime = endTime,
            spentMinutes = spentMinutes,
            sortOrder = sortOrder,
            isLocallyModified = isLocallyModified
        )
    }

    companion object {
        fun fromDomain(item: TaskItem): TaskEntity {
            return TaskEntity(
                id = item.id,
                originalLine = item.originalLine,
                isCompleted = item.isCompleted,
                priority = item.priority,
                creationDate = item.creationDate,
                completionDate = item.completionDate,
                text = item.text,
                dueDate = item.dueDate,
                projects = item.projects.joinToString(","),
                contexts = item.contexts.joinToString(","),
                hasRecurrence = item.hasRecurrence,
                isSubtask = item.isSubtask,
                parentKey = item.parentKey,
                mdLinks = item.mdLinks.joinToString(","),
                startTime = item.startTime,
                endTime = item.endTime,
                spentMinutes = item.spentMinutes,
                sortOrder = item.sortOrder,
                isLocallyModified = item.isLocallyModified
            )
        }
    }
}
