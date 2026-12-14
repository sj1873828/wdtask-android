package com.example.ui.tasks

import androidx.compose.runtime.Immutable
import com.example.data.model.FilterType
import com.example.data.model.TagMetrics
import com.example.data.model.TaskItem
import com.example.data.model.TaskListProfile
import com.example.data.model.TaskSearchAndSort
import com.example.stt.TranscriptionPreferences
import com.example.stt.TranscriptionProgress

enum class SyncStatus {
    SAVED,
    UNSAVED,
    SYNCING,
    ERROR
}

@Immutable
data class TaskUiState(
    val isLoading: Boolean = false,
    val tasks: List<TaskItem> = emptyList(),
    val currentFilter: FilterType = FilterType.All,
    val selectedWeekDate: String? = null,
    val syncStatus: SyncStatus = SyncStatus.SAVED,
    val errorMessage: String? = null,
    val activeTimeTrackingTaskId: Long? = null,
    val activeTimeElapsedSeconds: Long = 0L,
    val expandedParentTaskIds: Set<Long> = emptySet(),
    val collapsedGroupKeys: Set<String> = emptySet(),
    val activeSubtaskParent: TaskItem? = null,
    val sectionSearchQuery: String = "",
    val subtaskSearchQuery: String = "",
    val searchQuery: String = "",
    val searchSelectedProjects: Set<String> = emptySet(),
    val searchSelectedContexts: Set<String> = emptySet(),
    val searchResults: List<TaskItem> = emptyList(),
    val availableMarkdownFiles: List<String> = emptyList(),
    val isQuickAddVisible: Boolean = false,
    val showImages: Boolean = true,
    val showFavicons: Boolean = true,
    val showPinActions: Boolean = false,
    val fontScale: Float = 1.0f,
    val pinnedTags: List<String> = emptyList(),
    val availableLists: List<TaskListProfile> = emptyList(),
    val activeListId: String = TaskListProfile.DEFAULT_LIST_ID,
    val audioTranscriptionUrl: String = "http://192.168.1.116:8439/",
    val transcriptionPreferences: TranscriptionPreferences = TranscriptionPreferences(),
    val activeTranscriptions: Map<String, TranscriptionProgress> = emptyMap(),
    val transcriptRevision: Int = 0
) {
    val projectMetrics: List<TagMetrics>
        get() = TaskSearchAndSort.computeProjectMetrics(tasks)

    val contextMetrics: List<TagMetrics>
        get() = TaskSearchAndSort.computeContextMetrics(tasks)

    val projectCounts: Map<String, Int>
        get() {
            val counts = mutableMapOf<String, Int>()
            tasks.filter { !it.isCompleted && !it.isSubtask }.forEach { t ->
                t.projects.filter { !it.startsWith("id_") }.forEach { p ->
                    counts[p] = (counts[p] ?: 0) + 1
                }
            }
            return counts
        }

    val contextCounts: Map<String, Int>
        get() {
            val counts = mutableMapOf<String, Int>()
            tasks.filter { !it.isCompleted && !it.isSubtask }.forEach { t ->
                t.contexts.forEach { c ->
                    counts[c] = (counts[c] ?: 0) + 1
                }
            }
            return counts
        }

    val filterCounts: Map<String, Int>
        get() {
            val todayStr = com.example.data.model.TodoTxtParser.getTodayString()
            val cal = java.util.Calendar.getInstance()
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
            val yesterdayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)
            cal.add(java.util.Calendar.DAY_OF_YEAR, -6)
            val weekAgoStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)
            val calNext = java.util.Calendar.getInstance()
            calNext.add(java.util.Calendar.DAY_OF_YEAR, 7)
            val next7Str = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(calNext.time)

            var all = 0
            var today = 0
            var yesterday = 0
            var past7days = 0
            var shared = 0
            var week = 0
            var high = 0
            var noProjectTag = 0
            var done = 0
            var audios = 0

            tasks.forEach { t ->
                val audioCount = com.example.data.repository.TaskRepositoryImpl.extractAudioRefs(t.text).size
                if (audioCount > 0) {
                    audios += audioCount
                }
                if (t.isCompleted) {
                    done++
                } else if (!t.isSubtask) {
                    all++
                    if (t.projects.isEmpty() && t.contexts.isEmpty()) noProjectTag++
                    if (t.projects.any { it.equals("compartido", ignoreCase = true) }) shared++
                    if (t.priority in listOf("A", "B", "C")) high++
                    if (t.creationDate == todayStr) today++
                    if (t.creationDate == yesterdayStr) yesterday++
                    if (t.creationDate != null && t.creationDate >= weekAgoStr && t.creationDate <= todayStr) past7days++
                    if ((t.dueDate != null && t.dueDate >= todayStr && t.dueDate <= next7Str) ||
                        (t.creationDate != null && t.creationDate >= todayStr && t.creationDate <= next7Str)
                    ) week++
                }
            }

            return mapOf(
                "all" to all,
                "today" to today,
                "yesterday" to yesterday,
                "past7days" to past7days,
                "shared" to shared,
                "week" to week,
                "high" to high,
                "no-project-tag" to noProjectTag,
                "done" to done,
                "audios" to audios
            )
        }

    val todayNotifications: List<TaskItem>
        get() {
            val todayStr = com.example.data.model.TodoTxtParser.getTodayString()
            return tasks.filter { !it.isCompleted && !it.isSubtask && (it.creationDate == todayStr || it.dueDate == todayStr) }
        }
}
