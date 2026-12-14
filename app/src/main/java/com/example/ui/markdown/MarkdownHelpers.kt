package com.example.ui.markdown

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.data.model.TaskItem
import com.example.data.model.TaskTextFormatter
import com.example.data.repository.TaskRepository
import java.util.Locale

data class WikiLinkQuery(
    val query: String,
    val bracketStartIndex: Int,
    val cursorIndex: Int
)

data class TaskLinkEntry(
    val task: TaskItem,
    val label: String,
    val parentLabel: String?,
    val isSubtask: Boolean,
    val isCompleted: Boolean,
    val priority: String?
)

object MarkdownWikiLinkHelper {

    fun buildWikiLinkLabel(task: TaskItem): String {
        val rawPlain = TaskTextFormatter.toPlainText(task)
            .replace("[[", "")
            .replace("]]", "")
            .replace("[", "(")
            .replace("]", ")")
            .replace("|", "-")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return rawPlain.ifBlank { "Tarea" }
    }

    fun detectWikiLinkQuery(value: TextFieldValue): WikiLinkQuery? {
        val cursor = value.selection.start.coerceIn(0, value.text.length)
        val beforeCursor = value.text.take(cursor)
        val openIdx = beforeCursor.lastIndexOf("[[")
        if (openIdx == -1) return null
        val afterOpen = beforeCursor.substring(openIdx + 2)
        if (afterOpen.contains("]]") || afterOpen.contains('\n') || afterOpen.contains('\r')) {
            return null
        }
        return WikiLinkQuery(
            query = afterOpen,
            bracketStartIndex = openIdx,
            cursorIndex = cursor
        )
    }

    fun applyWikiLinkSuggestion(
        value: TextFieldValue,
        wikiQuery: WikiLinkQuery,
        taskLabel: String
    ): TextFieldValue {
        val prefix = value.text.substring(0, wikiQuery.bracketStartIndex)
        val suffix = value.text.substring(wikiQuery.cursorIndex)
        val cleanSuffix = if (suffix.startsWith("]]")) suffix.substring(2) else suffix
        val inserted = "[[$taskLabel]]"
        val finalInsert = when {
            cleanSuffix.isEmpty() -> "$inserted "
            cleanSuffix.startsWith(" ") || cleanSuffix.startsWith("\n") -> inserted
            else -> "$inserted "
        }
        val updated = "$prefix$finalInsert$cleanSuffix"
        return TextFieldValue(
            text = updated,
            selection = TextRange(prefix.length + finalInsert.length)
        )
    }

    fun insertWikiLinkAtCursor(
        value: TextFieldValue,
        taskLabel: String
    ): TextFieldValue {
        val start = value.selection.min.coerceIn(0, value.text.length)
        val end = value.selection.max.coerceIn(0, value.text.length)
        val prefix = value.text.substring(0, start)
        val suffix = value.text.substring(end)
        val needsLeadingSpace = prefix.isNotEmpty() && !prefix.last().isWhitespace()
        val needsTrailingSpace = suffix.isEmpty() || !suffix.first().isWhitespace()
        val insertText = buildString {
            if (needsLeadingSpace) append(' ')
            append("[[")
            append(taskLabel)
            append("]]")
            if (needsTrailingSpace) append(' ')
        }
        val updated = "$prefix$insertText$suffix"
        return TextFieldValue(
            text = updated,
            selection = TextRange(prefix.length + insertText.length)
        )
    }

    fun buildTaskLinkEntries(allTasks: List<TaskItem>): List<TaskLinkEntry> {
        val parentTasks = allTasks.filter { !it.isSubtask }
        return allTasks.map { task ->
            val parentLabel = if (task.isSubtask && !task.parentKey.isNullOrBlank()) {
                val key = task.parentKey
                val parent = when {
                    key.startsWith("+") -> {
                        val proj = key.substring(1)
                        parentTasks.find { it.projects.contains(proj) }
                    }
                    key.startsWith("@") -> {
                        val ctx = key.substring(1)
                        parentTasks.find { it.contexts.contains(ctx) }
                    }
                    else -> null
                }
                parent?.let { buildWikiLinkLabel(it) }
            } else null

            TaskLinkEntry(
                task = task,
                label = buildWikiLinkLabel(task),
                parentLabel = parentLabel,
                isSubtask = task.isSubtask,
                isCompleted = task.isCompleted,
                priority = task.priority
            )
        }.sortedWith(
            compareBy<TaskLinkEntry> { it.isCompleted }
                .thenBy { it.isSubtask }
                .thenBy { it.label.lowercase(Locale.ROOT) }
        )
    }

    fun filterTaskLinkEntries(entries: List<TaskLinkEntry>, query: String): List<TaskLinkEntry> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return entries
        return entries.filter { entry ->
            entry.label.lowercase(Locale.ROOT).contains(q) ||
                (entry.parentLabel?.lowercase(Locale.ROOT)?.contains(q) == true) ||
                entry.task.projects.any { !it.startsWith("id_") && it.lowercase(Locale.ROOT).contains(q) } ||
                entry.task.contexts.any { it.lowercase(Locale.ROOT).contains(q) }
        }
    }

    fun parseWikiLinkTargetAndDisplay(rawInsideBrackets: String): Pair<String, String> {
        val pipeIdx = rawInsideBrackets.indexOf('|')
        return if (pipeIdx != -1) {
            val target = rawInsideBrackets.substring(0, pipeIdx).trim()
            val display = rawInsideBrackets.substring(pipeIdx + 1).trim().ifEmpty { target }
            target to display
        } else {
            val clean = rawInsideBrackets.trim()
            clean to clean
        }
    }

    fun findTaskForWikiLink(target: String, allTasks: List<TaskItem>): TaskItem? {
        val normalized = target.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return null
        val ordered = allTasks.sortedBy { it.isCompleted }
        return ordered.firstOrNull { buildWikiLinkLabel(it).lowercase(Locale.ROOT) == normalized }
            ?: ordered.firstOrNull { it.text.trim().lowercase(Locale.ROOT) == normalized }
            ?: ordered.firstOrNull { buildWikiLinkLabel(it).lowercase(Locale.ROOT).contains(normalized) }
    }
}

object MarkdownFileCleaner {
    private val MD_TOKEN_REGEX = Regex("""\[([a-zA-Z0-9_\-.]+\.md)\]""")

    fun extractReferencedMarkdownFiles(tasks: List<TaskItem>): Set<String> {
        val referenced = linkedSetOf<String>()
        tasks.forEach { task ->
            task.mdLinks.forEach { md ->
                val clean = md.trim().lowercase(Locale.ROOT)
                if (clean.isNotEmpty()) referenced.add(clean)
            }
            MD_TOKEN_REGEX.findAll(task.text).forEach { match ->
                val clean = match.groupValues[1].trim().lowercase(Locale.ROOT)
                if (clean.isNotEmpty()) referenced.add(clean)
            }
            MD_TOKEN_REGEX.findAll(task.originalLine).forEach { match ->
                val clean = match.groupValues[1].trim().lowercase(Locale.ROOT)
                if (clean.isNotEmpty()) referenced.add(clean)
            }
        }
        return referenced
    }

    fun findOrphanMarkdownFiles(
        remoteFiles: List<String>,
        tasks: List<TaskItem>
    ): List<String> {
        val referenced = extractReferencedMarkdownFiles(tasks)
        return remoteFiles
            .map { it.trim() }
            .filter { it.endsWith(".md", ignoreCase = true) && it.lowercase(Locale.ROOT) !in referenced }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sorted()
    }
}

class MarkdownWorkspaceController(
    val taskRepository: TaskRepository,
    val tasksProvider: () -> List<TaskItem>,
    val onOpenTaskInList: (TaskItem) -> Unit,
    val onToggleTaskCompleted: (TaskItem) -> Unit,
    val onDeleteMarkdownFile: suspend (String) -> Result<Unit>,
    val onFindOrphanMarkdownFiles: suspend () -> Result<List<String>>,
    val onDeleteOrphanMarkdownFiles: suspend (List<String>) -> Result<Int>,
    val onRefreshMarkdownFiles: () -> Unit
)

class MarkdownWorkspaceHost {
    var controller by mutableStateOf<MarkdownWorkspaceController?>(null)
}

val LocalMarkdownWorkspaceHost = staticCompositionLocalOf<MarkdownWorkspaceHost?> { null }
