package com.example.data.model

object TaskOrdering {

    fun normalizedPriority(priority: String?): String? =
        priority?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }

    fun priorityRank(priority: String?): Int {
        val norm = normalizedPriority(priority) ?: return Int.MAX_VALUE
        val ch = norm.first()
        return if (ch in 'A'..'Z') ch - 'A' else 100 + ch.code
    }

    /**
     * Sorts tasks by:
     * 1. Completion state (pending first, completed last)
     * 2. Priority tier: (A) < (B) < (C) < ... < no priority
     * 3. Manual user order (`sortOrder` ascending)
     * 4. Stable ID tie-breaker
     */
    val PriorityAndManualOrderComparator: Comparator<TaskItem> = Comparator { a, b ->
        if (a.isCompleted != b.isCompleted) {
            return@Comparator if (a.isCompleted) 1 else -1
        }
        val rankA = priorityRank(a.priority)
        val rankB = priorityRank(b.priority)
        if (rankA != rankB) {
            return@Comparator rankA.compareTo(rankB)
        }
        val sortCmp = a.sortOrder.compareTo(b.sortOrder)
        if (sortCmp != 0) return@Comparator sortCmp
        a.id.compareTo(b.id)
    }

    fun List<TaskItem>.sortedByPriorityAndManualOrder(): List<TaskItem> =
        sortedWith(PriorityAndManualOrderComparator)

    fun samePriorityBucket(a: TaskItem, b: TaskItem): Boolean =
        a.isCompleted == b.isCompleted &&
            normalizedPriority(a.priority) == normalizedPriority(b.priority)

    /**
     * Moves item at [fromIndex] to [toIndex] inside [groupTasks], clamping [toIndex] so that
     * the task never crosses into another completion status or priority tier.
     */
    fun reorderGroupWithinPriority(
        groupTasks: List<TaskItem>,
        fromIndex: Int,
        toIndex: Int
    ): List<TaskItem> {
        if (fromIndex !in groupTasks.indices || toIndex !in groupTasks.indices || fromIndex == toIndex) {
            return groupTasks
        }
        val dragged = groupTasks[fromIndex]
        var tierStart = fromIndex
        while (tierStart > 0 && samePriorityBucket(groupTasks[tierStart - 1], dragged)) {
            tierStart--
        }
        var tierEnd = fromIndex
        while (tierEnd < groupTasks.lastIndex && samePriorityBucket(groupTasks[tierEnd + 1], dragged)) {
            tierEnd++
        }
        val clampedTo = toIndex.coerceIn(tierStart, tierEnd)
        if (clampedTo == fromIndex) return groupTasks

        val mutable = groupTasks.toMutableList()
        val removed = mutable.removeAt(fromIndex)
        mutable.add(clampedTo, removed)
        return mutable
    }

    /**
     * Applies a reordered group subset back onto the full task list, preserving global
     * priority tiers and assigning clean sequential `sortOrder` values.
     */
    fun applyGroupReorderToAllTasks(
        allTasks: List<TaskItem>,
        reorderedGroup: List<TaskItem>
    ): List<TaskItem> {
        if (reorderedGroup.isEmpty()) return allTasks
        val orderedAll = allTasks.sortedByPriorityAndManualOrder().toMutableList()
        val groupIdSet = reorderedGroup.map { it.id }.toSet()
        val slots = orderedAll.indices.filter { orderedAll[it].id in groupIdSet }
        if (slots.size != reorderedGroup.size) {
            return orderedAll
        }
        slots.forEachIndexed { idx, slotIndex ->
            orderedAll[slotIndex] = reorderedGroup[idx]
        }
        return orderedAll
            .sortedWith(PriorityAndManualOrderComparator.let { _ ->
                // Preserve exact slot assignment while still enforcing priority safety
                Comparator { a, b ->
                    if (a.isCompleted != b.isCompleted) {
                        if (a.isCompleted) 1 else -1
                    } else {
                        priorityRank(a.priority).compareTo(priorityRank(b.priority))
                    }
                }
            })
            .mapIndexed { index, item ->
                item.copy(sortOrder = index)
            }
    }

    /**
     * Places a newly inserted task at the top of its priority tier and normalizes `sortOrder`.
     */
    fun insertNewTaskRespectingPriority(
        allTasksWithNew: List<TaskItem>,
        newTaskId: Long
    ): List<TaskItem> {
        val newTask = allTasksWithNew.find { it.id == newTaskId }
            ?: return allTasksWithNew.sortedByPriorityAndManualOrder().mapIndexed { idx, item ->
                item.copy(sortOrder = idx)
            }
        val others = allTasksWithNew
            .filter { it.id != newTaskId }
            .sortedByPriorityAndManualOrder()
            .toMutableList()

        val insertIdx = others.indexOfFirst { existing ->
            when {
                newTask.isCompleted != existing.isCompleted -> existing.isCompleted
                else -> priorityRank(newTask.priority) <= priorityRank(existing.priority)
            }
        }.let { if (it == -1) others.size else it }

        others.add(insertIdx, newTask)
        return others.mapIndexed { idx, item ->
            item.copy(sortOrder = idx)
        }
    }
}
