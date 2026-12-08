package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Kotlin parser and serializer for the todo.txt format with wdtask custom extensions.
 */
object TodoTxtParser {

    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun getTodayString(): String = dateFormatter.format(Date())

    /**
     * Parses a single line from todo.txt into a TaskItem.
     */
    fun parse(line: String, id: Long = 0L, sortOrder: Int = 0): TaskItem? {
        val original = line.trim()
        if (original.isEmpty()) return null

        val isCompleted = original.startsWith("x ")
        var text = if (isCompleted) original.substring(2) else original

        // Priority e.g. (A)
        val priorityRegex = Regex("""^\(([A-Z])\)\s""")
        val priorityMatch = priorityRegex.find(text)
        var priority = priorityMatch?.groupValues?.get(1)
        if (priority != null) {
            text = text.substring(4)
        }

        // Completion date + Creation date or single Creation date
        var completionDate: String? = null
        var creationDate: String? = null
        val doubleDateRegex = Regex("""^(\d{4}-\d{2}-\d{2})\s(\d{4}-\d{2}-\d{2})\s""")
        val doubleDateMatch = doubleDateRegex.find(text)

        if (doubleDateMatch != null && isCompleted) {
            completionDate = doubleDateMatch.groupValues[1]
            creationDate = doubleDateMatch.groupValues[2]
            text = text.substring(doubleDateMatch.value.length)
        } else {
            val singleDateRegex = Regex("""^(\d{4}-\d{2}-\d{2})\s""")
            val singleMatch = singleDateRegex.find(text)
            if (singleMatch != null) {
                creationDate = singleMatch.groupValues[1]
                text = text.substring(singleMatch.value.length)
            }
        }

        // Subtask detection: e.g. "+id_123/Subtask text" or "+Project/Subtask text"
        var isSubtask = false
        var parentKey: String? = null
        val subtaskRegex = Regex("""^([+@][^/\s]+)/(.+)$""")
        val subtaskMatch = subtaskRegex.find(text)
        if (subtaskMatch != null) {
            isSubtask = true
            parentKey = subtaskMatch.groupValues[1]
            text = subtaskMatch.groupValues[2].trimStart()
            // Normalize legacy/edited subtasks where date or priority ended up after the slash
            val postSlashMeta = Regex("""^(?:\(([A-Z])\)\s+)?(\d{4}-\d{2}-\d{2})\s+(.+)$""").find(text)
            if (postSlashMeta != null) {
                val innerPriority = postSlashMeta.groupValues[1]
                val innerDate = postSlashMeta.groupValues[2]
                if (innerPriority.isNotEmpty() && priority == null) {
                    priority = innerPriority
                }
                if (creationDate == null) {
                    creationDate = innerDate
                }
                text = postSlashMeta.groupValues[3]
            }
        }

        // Projects (+project) and Contexts (@context) - avoid matching inside URLs or titles
        val textWithoutUrls = text
            .replace(Regex("""(?:title|url|favicon|image|audio):\[[^\]]*\]"""), " ")
            .replace(Regex("""https?://\S+"""), " ")
        val projectRegex = Regex("""(?:^|\s)\+([^\s/]+)""")
        val projects = projectRegex.findAll(textWithoutUrls).map { it.groupValues[1] }.toList()

        val contextRegex = Regex("""(?:^|\s)@([^\s/]+)""")
        val contexts = contextRegex.findAll(textWithoutUrls).map { it.groupValues[1] }.toList()

        // Due date: due:YYYY-MM-DD
        val dueRegex = Regex("""due:(\d{4}-\d{2}-\d{2})""")
        val dueDate = dueRegex.find(text)?.groupValues?.get(1)

        // Recurrence: rec:daily or rec:weekly
        val recRegex = Regex("""rec:(\w+)""")
        val hasRecurrence = recRegex.find(text)?.groupValues?.get(1)

        // Markdown files: [filename.md]
        val mdRegex = Regex("""\[([a-zA-Z0-9_\-.]+\.md)\]""")
        val mdLinks = mdRegex.findAll(text).map { it.groupValues[1] }.toList()

        // Time tracking: start:HH:MM, end:HH:MM, spent:XhYm / spent:Xm
        val startRegex = Regex("""start:(\d{2}:\d{2})""")
        val startTime = startRegex.find(text)?.groupValues?.get(1)

        val endRegex = Regex("""end:(\d{2}:\d{2})""")
        val endTime = endRegex.find(text)?.groupValues?.get(1)

        var spentMinutes = 0
        val spentHoursMinsRegex = Regex("""spent:(\d+)h(\d+)m""", RegexOption.IGNORE_CASE)
        val spentHMMatch = spentHoursMinsRegex.find(text)
        if (spentHMMatch != null) {
            val h = spentHMMatch.groupValues[1].toIntOrNull() ?: 0
            val m = spentHMMatch.groupValues[2].toIntOrNull() ?: 0
            spentMinutes = h * 60 + m
        } else {
            val spentMinsRegex = Regex("""spent:(\d+)m""", RegexOption.IGNORE_CASE)
            val spentMMatch = spentMinsRegex.find(text)
            if (spentMMatch != null) {
                spentMinutes = spentMMatch.groupValues[1].toIntOrNull() ?: 0
            }
        }

        return TaskItem(
            id = id,
            originalLine = original,
            isCompleted = isCompleted,
            priority = priority,
            creationDate = creationDate,
            completionDate = completionDate,
            text = text,
            dueDate = dueDate,
            projects = projects,
            contexts = contexts,
            hasRecurrence = hasRecurrence,
            isSubtask = isSubtask,
            parentKey = parentKey,
            mdLinks = mdLinks,
            startTime = startTime,
            endTime = endTime,
            spentMinutes = spentMinutes,
            sortOrder = sortOrder
        )
    }

    /**
     * Serializes a TaskItem back into the canonical todo.txt string line.
     */
    fun stringify(task: TaskItem): String {
        val parts = mutableListOf<String>()

        if (task.isCompleted) {
            parts.add("x")
            if (!task.completionDate.isNullOrEmpty()) {
                parts.add(task.completionDate)
            }
        }

        if (!task.priority.isNullOrEmpty()) {
            parts.add("(${task.priority})")
        }

        if (!task.creationDate.isNullOrEmpty()) {
            parts.add(task.creationDate)
        }

        var cleanText = task.text
            .replace(Regex("""start:\d{2}:\d{2}\s*"""), "")
            .replace(Regex("""end:\d{2}:\d{2}\s*"""), "")
            .replace(Regex("""spent:\d+h\d+m\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""spent:\d+m\s*""", RegexOption.IGNORE_CASE), "")
            .trim()

        if (task.isSubtask && !task.parentKey.isNullOrEmpty()) {
            parts.add("${task.parentKey}/$cleanText")
        } else {
            parts.add(cleanText)
        }

        if (!task.startTime.isNullOrEmpty()) {
            parts.add("start:${task.startTime}")
        }
        if (!task.endTime.isNullOrEmpty()) {
            parts.add("end:${task.endTime}")
        }
        if (task.spentMinutes > 0) {
            val h = task.spentMinutes / 60
            val m = task.spentMinutes % 60
            parts.add("spent:${h}h${m}m")
        }

        return parts.joinToString(" ")
    }
}
