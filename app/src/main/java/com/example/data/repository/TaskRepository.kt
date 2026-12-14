package com.example.data.repository

import com.example.data.model.TaskItem
import com.example.data.model.WebDavConfig
import com.example.data.remote.WebDavClient
import kotlinx.coroutines.flow.Flow
import java.io.File

data class AudioReuploadReport(
    val totalLocal: Int,
    val uploaded: Int,
    val alreadyOnServer: Int,
    val failed: Int
)

interface TaskRepository {
    val tasksFlow: Flow<List<TaskItem>>
    suspend fun getTaskById(id: Long): TaskItem?
    suspend fun addTask(task: TaskItem): Long
    suspend fun updateTask(task: TaskItem)
    suspend fun deleteTask(id: Long)
    suspend fun reorderTasks(tasks: List<TaskItem>)
    suspend fun archiveCompletedTasks(): Result<Int>
    suspend fun deleteCompletedTasks()
    suspend fun syncWithWebDav(): Result<Unit>
    suspend fun saveToWebDav(): Result<Unit>
    suspend fun switchTaskList(targetListId: String): Result<Unit>
    suspend fun fetchMarkdownFiles(): Result<List<String>>
    suspend fun fetchMarkdownContent(filename: String): Result<String>
    suspend fun saveMarkdownContent(filename: String, content: String): Result<Unit>
    suspend fun deleteMarkdownFile(filename: String): Result<Unit>
    suspend fun uploadAudioFile(audioRef: String): Result<String>
    suspend fun reuploadMissingAudios(): Result<AudioReuploadReport>
    suspend fun uploadImageFile(imageRef: String): Result<String>
    suspend fun downloadImageFile(imageRef: String): Result<File>
    suspend fun hasPendingSyncWork(): Boolean
    suspend fun diagnoseWebDav404(config: WebDavConfig): WebDavClient.Connection404Diagnosis
}
