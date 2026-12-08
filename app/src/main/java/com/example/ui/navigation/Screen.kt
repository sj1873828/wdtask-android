package com.example.ui.navigation

sealed class Screen(val route: String) {
    object TaskList : Screen("task_list?filter={filter}") {
        fun createRoute(filter: String = "today"): String = "task_list?filter=$filter"
    }
    object TaskDetail : Screen("task_detail/{taskId}") {
        fun createRoute(taskId: Long): String = "task_detail/$taskId"
    }
    object AgendaStats : Screen("agenda_stats")
    object Dashboard : Screen("dashboard")
    object Timeline : Screen("timeline")
    object Calendar : Screen("calendar")
    object MarkdownViewer : Screen("markdown_viewer/{filename}") {
        fun createRoute(filename: String): String = "markdown_viewer/$filename"
    }
    object Settings : Screen("settings")
}
