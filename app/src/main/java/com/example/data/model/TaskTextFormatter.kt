package com.example.data.model

import com.example.data.model.TaskOrdering.sortedByPriorityAndManualOrder

object TaskTextFormatter {

    private val COMPLEX_LINK_REGEX = Regex(
        """title:\[(.*?)\]\s*url:\[(.*?)\](?:\s*favicon:\[(.*?)\])?(?:\s*image:\[(.*?)\])?"""
    )
    private val FAVICON_REGEX = Regex("""favicon:\[.*?\]""")
    private val IMAGE_REGEX = Regex("""image:\[.*?\]""")
    private val AUDIO_REGEX = Regex("""audio:\[.*?\]""")
    private val DUE_REGEX = Regex("""due:\S+""")
    private val REC_REGEX = Regex("""rec:\S+""")
    private val START_REGEX = Regex("""start:\d{1,2}:\d{2}""")
    private val END_REGEX = Regex("""end:\d{1,2}:\d{2}""")
    private val SPENT_REGEX = Regex("""spent:\S+""")
    private val PROJECT_TAG_REGEX = Regex("""(^|\s)\+(?!/)[^\s/()\[\]]+""")
    private val CONTEXT_TAG_REGEX = Regex("""(^|\s)@(?!/)[^\s/()\[\]]+""")
    private val MD_IMAGE_REGEX = Regex("""!\[([^\]]*)\]\([^)]+\)""")
    private val MD_LINK_REGEX = Regex("""\[([^\]]+)\]\([^)]+\)""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

    /**
     * Converts a task to clean, human-readable plain text without todo.txt syntax
     * (`(A)`, dates, `+project`, `@context`, `due:`, `audio:[...]`, `start:`, `end:`, `spent:`,
     * `title:[...] url:[...]`, markdown link syntax, or formatting symbols).
     */
    fun toPlainText(task: TaskItem): String {
        var clean = task.text

        // Convert structured title:[T] url:[U] tokens to just the readable title (or URL if blank)
        clean = COMPLEX_LINK_REGEX.replace(clean) { match ->
            val title = match.groupValues[1].trim()
            val url = match.groupValues[2].trim()
            if (title.isNotBlank() && !title.equals("undefined", ignoreCase = true)) title else url
        }

        clean = clean
            .replace(AUDIO_REGEX, "")
            .replace(FAVICON_REGEX, "")
            .replace(IMAGE_REGEX, "")
            .replace(DUE_REGEX, "")
            .replace(REC_REGEX, "")
            .replace(START_REGEX, "")
            .replace(END_REGEX, "")
            .replace(SPENT_REGEX, "")
            .replace(PROJECT_TAG_REGEX, "$1")
            .replace(CONTEXT_TAG_REGEX, "$1")

        // Unwrap markdown images & links to readable label
        clean = MD_IMAGE_REGEX.replace(clean) { it.groupValues[1].trim() }
        clean = MD_LINK_REGEX.replace(clean) { it.groupValues[1].trim() }

        // Strip attached [notes.md] references from task line text
        task.mdLinks.forEach { md ->
            clean = clean.replace("[$md]", "")
        }
        clean = clean.replace(Regex("""\[[a-zA-Z0-9_\-.]+\.md\]"""), "")

        // Strip common inline markdown markers (**bold**, *italic*, __underline__, ~~strike~~, `code`)
        clean = clean
            .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
            .replace(Regex("""__(.+?)__"""), "$1")
            .replace(Regex("""~~(.+?)~~"""), "$1")
            .replace(Regex("""`([^`]+)`"""), "$1")
            .replace(Regex("""(?<!\w)\*([^*]+)\*(?!\w)"""), "$1")
            .replace(Regex("""(?<!\w)_([^_]+)_(?!\w)"""), "$1")

        val normalized = MULTI_SPACE_REGEX.replace(clean, " ").trim()
        if (normalized.isNotEmpty()) return normalized

        return when {
            AUDIO_REGEX.containsMatchIn(task.text) -> "Nota de voz"
            IMAGE_REGEX.containsMatchIn(task.text) -> "Imagen"
            else -> ""
        }
    }

    fun getSubtasksFor(parent: TaskItem, allTasks: List<TaskItem>): List<TaskItem> {
        return allTasks.filter { sub ->
            if (!sub.isSubtask || sub.parentKey == null) return@filter false
            val pKey = sub.parentKey
            when {
                pKey.startsWith("+") -> parent.projects.contains(pKey.substring(1))
                pKey.startsWith("@") -> parent.contexts.contains(pKey.substring(1))
                else -> false
            }
        }.sortedByPriorityAndManualOrder()
    }

    fun formatTaskWithSubtasksPlainText(
        parent: TaskItem,
        allTasks: List<TaskItem>
    ): String {
        val lines = mutableListOf<String>()
        val parentPlain = toPlainText(parent)
        if (parentPlain.isNotEmpty()) {
            lines.add(parentPlain)
        }
        getSubtasksFor(parent, allTasks).forEach { sub ->
            val subPlain = toPlainText(sub)
            if (subPlain.isNotEmpty()) {
                lines.add("- $subPlain")
            }
        }
        return lines.joinToString("\n")
    }

    fun formatTasksListWithSubtasksPlainText(
        visibleTasks: List<TaskItem>,
        allTasks: List<TaskItem>,
        activeParent: TaskItem? = null
    ): String {
        if (activeParent != null) {
            return formatTaskWithSubtasksPlainText(activeParent, allTasks)
        }

        val lines = mutableListOf<String>()
        val emittedIds = mutableSetOf<Long>()

        visibleTasks.sortedByPriorityAndManualOrder().forEach { task ->
            if (!emittedIds.add(task.id)) return@forEach
            val parentPlain = toPlainText(task)
            if (parentPlain.isNotEmpty()) {
                lines.add(parentPlain)
            }
            if (!task.isSubtask) {
                getSubtasksFor(task, allTasks).forEach { sub ->
                    if (task.isCompleted || !sub.isCompleted) {
                        if (emittedIds.add(sub.id)) {
                            val subPlain = toPlainText(sub)
                            if (subPlain.isNotEmpty()) {
                                lines.add("- $subPlain")
                            }
                        }
                    }
                }
            }
        }

        return lines.joinToString("\n")
    }
}
