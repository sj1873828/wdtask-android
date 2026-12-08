package com.example.data.model

/**
 * Filter types supported by the wdtask sidebar.
 */
sealed class FilterType(val id: String, val title: String) {
    object All : FilterType("all", "Bandeja de entrada")
    object Today : FilterType("today", "Hoy")
    object Yesterday : FilterType("yesterday", "Ayer")
    object Past7Days : FilterType("past7days", "Hace una semana")
    object Shared : FilterType("shared", "Compartido")
    object Week : FilterType("week", "Próximo")
    object High : FilterType("high", "Prioritarias")
    object NoProjectTag : FilterType("no-project-tag", "Sin Proyectos ni Etiquetas")
    object Done : FilterType("done", "Completado")
    object Audios : FilterType("audios", "Audios")
    data class Project(val projectName: String) : FilterType("+$projectName", "Proyecto: $projectName")
    data class Context(val contextName: String) : FilterType("@$contextName", "Etiqueta: $contextName")

    companion object {
        fun fromId(id: String): FilterType {
            return when {
                id == "all" -> All
                id == "today" -> Today
                id == "yesterday" -> Yesterday
                id == "past7days" -> Past7Days
                id == "shared" -> Shared
                id == "week" -> Week
                id == "high" -> High
                id == "no-project-tag" || id == "unassigned" -> NoProjectTag
                id == "done" -> Done
                id == "audios" -> Audios
                id.startsWith("+") -> Project(id.substring(1))
                id.startsWith("@") -> Context(id.substring(1))
                else -> All
            }
        }
    }
}
