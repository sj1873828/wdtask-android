package com.example.ui.tasks.components

import androidx.compose.runtime.Composable

@Composable
fun QuickNewTaskDialog(
    initialDueDate: String? = null,
    initialPriority: String? = null,
    availableProjects: List<String> = emptyList(),
    availableContexts: List<String> = emptyList(),
    availableMarkdownFiles: List<String> = emptyList(),
    onCreateMarkdownFile: (rawName: String, onCreated: (String) -> Unit) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    onCreate: (text: String, priority: String?, dueDate: String?, startTime: String?, endTime: String?) -> Unit
) {
    TaskBottomComposerSheet(
        taskToEdit = null,
        initialDueDate = initialDueDate,
        initialPriority = initialPriority,
        availableProjects = availableProjects,
        availableContexts = availableContexts,
        availableMarkdownFiles = availableMarkdownFiles,
        onCreateMarkdownFile = onCreateMarkdownFile,
        onDismiss = onDismiss,
        onCreateTask = onCreate
    )
}

