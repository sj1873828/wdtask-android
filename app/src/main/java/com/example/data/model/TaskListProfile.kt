package com.example.data.model

import androidx.compose.runtime.Immutable

/**
 * Represents a configured todo.txt / done.txt list source (on the same or another WebDAV server).
 */
@Immutable
data class TaskListProfile(
    val id: String,
    val name: String,
    val serverUrl: String,
    val doneUrl: String,
    val useSameServerAuth: Boolean = true,
    val username: String = "",
    val password: String = "",
    val useProxy: Boolean = false,
    val proxyUrl: String = "http://192.168.1.116:94"
) {
    companion object {
        const val DEFAULT_LIST_ID = "default"
    }
}
