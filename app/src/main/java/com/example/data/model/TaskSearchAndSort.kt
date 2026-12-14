package com.example.data.model

import com.example.data.model.TaskOrdering.sortedByPriorityAndManualOrder
import java.util.Locale

enum class TagSortCriterion(val label: String) {
    PENDING_TASKS("Tareas pendientes"),
    PENDING_SUBTASKS("Subtareas pendientes"),
    NAME("Nombre")
}

enum class SortDirection(val label: String) {
    DESCENDING("Mayor a menor"),
    ASCENDING("Menor a mayor")
}

data class TagMetrics(
    val name: String,
    val isProject: Boolean,
    val pendingTaskCount: Int,
    val pendingSubtaskCount: Int
)

data class GeneralSearchResult(
    val matchingProjects: List<TagMetrics>,
    val matchingContexts: List<TagMetrics>,
    val matchingTasks: List<TaskItem>
)

object TaskSearchAndSort {

    fun computeProjectMetrics(tasks: List<TaskItem>): List<TagMetrics> {
        val pendingMainTasks = tasks.filter { !it.isCompleted && !it.isSubtask }
        val pendingSubtasks = tasks.filter { !it.isCompleted && it.isSubtask }

        val taskIdsByProject = mutableMapOf<String, MutableSet<Long>>()
        val subtaskIdsByProject = mutableMapOf<String, MutableSet<Long>>()

        pendingMainTasks.forEach { parent ->
            val parentProjects = parent.projects.filter { !it.startsWith("id_") }
            if (parentProjects.isEmpty()) return@forEach
            val childSubtaskIds = TaskTextFormatter.getSubtasksFor(parent, pendingSubtasks)
                .map { it.id }
            parentProjects.forEach { proj ->
                taskIdsByProject.getOrPut(proj) { mutableSetOf() }.add(parent.id)
                if (childSubtaskIds.isNotEmpty()) {
                    subtaskIdsByProject.getOrPut(proj) { mutableSetOf() }.addAll(childSubtaskIds)
                }
            }
        }

        // Also include pending subtasks that explicitly tag a project directly
        pendingSubtasks.forEach { sub ->
            sub.projects.filter { !it.startsWith("id_") }.forEach { proj ->
                subtaskIdsByProject.getOrPut(proj) { mutableSetOf() }.add(sub.id)
                taskIdsByProject.putIfAbsent(proj, mutableSetOf())
            }
        }

        val allProjects = (taskIdsByProject.keys + subtaskIdsByProject.keys).distinct()
        return allProjects.map { proj ->
            TagMetrics(
                name = proj,
                isProject = true,
                pendingTaskCount = taskIdsByProject[proj]?.size ?: 0,
                pendingSubtaskCount = subtaskIdsByProject[proj]?.size ?: 0
            )
        }.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    fun computeContextMetrics(tasks: List<TaskItem>): List<TagMetrics> {
        val pendingMainTasks = tasks.filter { !it.isCompleted && !it.isSubtask }
        val pendingSubtasks = tasks.filter { !it.isCompleted && it.isSubtask }

        val taskIdsByContext = mutableMapOf<String, MutableSet<Long>>()
        val subtaskIdsByContext = mutableMapOf<String, MutableSet<Long>>()

        pendingMainTasks.forEach { parent ->
            val parentContexts = parent.contexts
            if (parentContexts.isEmpty()) return@forEach
            val childSubtaskIds = TaskTextFormatter.getSubtasksFor(parent, pendingSubtasks)
                .map { it.id }
            parentContexts.forEach { ctx ->
                taskIdsByContext.getOrPut(ctx) { mutableSetOf() }.add(parent.id)
                if (childSubtaskIds.isNotEmpty()) {
                    subtaskIdsByContext.getOrPut(ctx) { mutableSetOf() }.addAll(childSubtaskIds)
                }
            }
        }

        // Also include pending subtasks that explicitly tag a context directly
        pendingSubtasks.forEach { sub ->
            sub.contexts.forEach { ctx ->
                subtaskIdsByContext.getOrPut(ctx) { mutableSetOf() }.add(sub.id)
                taskIdsByContext.putIfAbsent(ctx, mutableSetOf())
            }
        }

        val allContexts = (taskIdsByContext.keys + subtaskIdsByContext.keys).distinct()
        return allContexts.map { ctx ->
            TagMetrics(
                name = ctx,
                isProject = false,
                pendingTaskCount = taskIdsByContext[ctx]?.size ?: 0,
                pendingSubtaskCount = subtaskIdsByContext[ctx]?.size ?: 0
            )
        }.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    fun filterAndSortTagMetrics(
        items: List<TagMetrics>,
        query: String,
        criterion: TagSortCriterion,
        direction: SortDirection
    ): List<TagMetrics> {
        val normalizedQuery = query.trim()
            .removePrefix("#")
            .removePrefix("+")
            .removePrefix("@")
            .lowercase(Locale.ROOT)

        val filtered = if (normalizedQuery.isEmpty()) {
            items
        } else {
            items.filter { it.name.lowercase(Locale.ROOT).contains(normalizedQuery) }
        }

        val comparator = Comparator<TagMetrics> { a, b ->
            val primaryCmp = when (criterion) {
                TagSortCriterion.PENDING_TASKS -> {
                    val c = a.pendingTaskCount.compareTo(b.pendingTaskCount)
                    if (c != 0) c else a.pendingSubtaskCount.compareTo(b.pendingSubtaskCount)
                }
                TagSortCriterion.PENDING_SUBTASKS -> {
                    val c = a.pendingSubtaskCount.compareTo(b.pendingSubtaskCount)
                    if (c != 0) c else a.pendingTaskCount.compareTo(b.pendingTaskCount)
                }
                TagSortCriterion.NAME -> a.name.lowercase(Locale.ROOT).compareTo(b.name.lowercase(Locale.ROOT))
            }
            val directed = if (direction == SortDirection.DESCENDING) -primaryCmp else primaryCmp
            if (directed != 0) directed
            else a.name.lowercase(Locale.ROOT).compareTo(b.name.lowercase(Locale.ROOT))
        }

        return filtered.sortedWith(comparator)
    }

    fun taskMatchesQuery(
        task: TaskItem,
        allTasks: List<TaskItem>,
        query: String,
        includeSubtasks: Boolean = true
    ): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return true

        val directMatch = TaskTextFormatter.toPlainText(task).lowercase(Locale.ROOT).contains(q) ||
            task.text.lowercase(Locale.ROOT).contains(q) ||
            task.originalLine.lowercase(Locale.ROOT).contains(q) ||
            (task.dueDate?.lowercase(Locale.ROOT)?.contains(q) == true) ||
            (task.creationDate?.lowercase(Locale.ROOT)?.contains(q) == true) ||
            task.mdLinks.any { it.lowercase(Locale.ROOT).contains(q) } ||
            task.projects.any { !it.startsWith("id_") && it.lowercase(Locale.ROOT).contains(q.removePrefix("#").removePrefix("+")) } ||
            task.contexts.any { it.lowercase(Locale.ROOT).contains(q.removePrefix("@")) }

        if (directMatch) return true
        if (!includeSubtasks || task.isSubtask) return false

        val subtasks = TaskTextFormatter.getSubtasksFor(task, allTasks)
        return subtasks.any { sub ->
            TaskTextFormatter.toPlainText(sub).lowercase(Locale.ROOT).contains(q) ||
                sub.text.lowercase(Locale.ROOT).contains(q) ||
                sub.originalLine.lowercase(Locale.ROOT).contains(q) ||
                (sub.dueDate?.lowercase(Locale.ROOT)?.contains(q) == true)
        }
    }

    fun filterTasksByQuery(
        tasks: List<TaskItem>,
        allTasks: List<TaskItem>,
        query: String,
        includeSubtasks: Boolean = true
    ): List<TaskItem> {
        if (query.isBlank()) return tasks
        return tasks.filter { taskMatchesQuery(it, allTasks, query, includeSubtasks) }
    }

    fun executeGeneralSearch(
        allTasks: List<TaskItem>,
        query: String,
        selectedProjects: Set<String>,
        selectedContexts: Set<String>
    ): GeneralSearchResult {
        val projectMetrics = computeProjectMetrics(allTasks)
        val contextMetrics = computeContextMetrics(allTasks)

        val tagQuery = query.trim()
            .removePrefix("#")
            .removePrefix("+")
            .removePrefix("@")
            .lowercase(Locale.ROOT)

        val matchingProjects = if (tagQuery.isEmpty()) {
            projectMetrics
        } else {
            projectMetrics.filter { it.name.lowercase(Locale.ROOT).contains(tagQuery) }
        }

        val matchingContexts = if (tagQuery.isEmpty()) {
            contextMetrics
        } else {
            contextMetrics.filter { it.name.lowercase(Locale.ROOT).contains(tagQuery) }
        }

        val hasQueryOrFilter = query.isNotBlank() || selectedProjects.isNotEmpty() || selectedContexts.isNotEmpty()
        if (!hasQueryOrFilter) {
            return GeneralSearchResult(
                matchingProjects = matchingProjects,
                matchingContexts = matchingContexts,
                matchingTasks = emptyList()
            )
        }

        val parentByIdKey = mutableMapOf<String, TaskItem>()
        allTasks.filter { !it.isSubtask }.forEach { parent ->
            parent.projects.filter { it.startsWith("id_") }.forEach { idTag ->
                parentByIdKey["+$idTag"] = parent
            }
            parent.projects.filter { !it.startsWith("id_") }.forEach { proj ->
                parentByIdKey.putIfAbsent("+$proj", parent)
            }
            parent.contexts.forEach { ctx ->
                parentByIdKey.putIfAbsent("@$ctx", parent)
            }
        }

        val matchingTasks = allTasks.filter { task ->
            if (task.isCompleted) return@filter false

            val parentTask = if (task.isSubtask && !task.parentKey.isNullOrBlank()) {
                parentByIdKey[task.parentKey]
            } else {
                null
            }

            val effectiveProjects = (task.projects + (parentTask?.projects ?: emptyList()))
                .filter { !it.startsWith("id_") }
                .toSet()
            val effectiveContexts = (task.contexts + (parentTask?.contexts ?: emptyList())).toSet()

            val projectOk = selectedProjects.isEmpty() || selectedProjects.any { sel ->
                effectiveProjects.any { it.equals(sel, ignoreCase = true) }
            }
            val contextOk = selectedContexts.isEmpty() || selectedContexts.any { sel ->
                effectiveContexts.any { it.equals(sel, ignoreCase = true) }
            }
            if (!projectOk || !contextOk) return@filter false

            if (query.isBlank()) {
                true
            } else {
                taskMatchesQuery(task, allTasks, query, includeSubtasks = false)
            }
        }.sortedByPriorityAndManualOrder()

        return GeneralSearchResult(
            matchingProjects = matchingProjects,
            matchingContexts = matchingContexts,
            matchingTasks = matchingTasks
        )
    }
}
