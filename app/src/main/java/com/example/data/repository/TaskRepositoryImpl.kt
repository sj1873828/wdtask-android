package com.example.data.repository

import android.content.Context
import com.example.audio.VoiceAudioStorage
import com.example.data.local.PreferencesDataStore
import com.example.data.local.TaskDao
import com.example.data.local.TaskEntity
import com.example.data.model.TaskItem
import com.example.data.model.TaskOrdering
import com.example.data.model.TodoTxtParser
import com.example.data.model.WebDavConfig
import com.example.data.remote.HttpStatusException
import com.example.data.remote.WebDavClient
import com.example.image.TaskImageStorage
import com.example.logging.DiagnosticLogger
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class TaskRepositoryImpl(
    private val context: Context,
    private val taskDao: TaskDao,
    private val webDavClient: WebDavClient,
    private val preferencesDataStore: PreferencesDataStore
) : TaskRepository {

    private val syncMutex = Mutex()

    companion object {
        private val AUDIO_REF_REGEX = Regex("""audio:\[(.*?)\]""")
        private val IMAGE_REF_REGEX = Regex("""image:\[(.*?)\]""")

        fun extractAudioRefs(text: String): List<String> =
            AUDIO_REF_REGEX.findAll(text)
                .mapNotNull { match ->
                    match.groupValues.getOrNull(1)
                        ?.trim()
                        ?.takeIf { it.isNotBlank() && it != "undefined" }
                }
                .distinct()
                .toList()

        fun extractLocalImageRefs(text: String): List<String> =
            IMAGE_REF_REGEX.findAll(text)
                .mapNotNull { match ->
                    match.groupValues.getOrNull(1)
                        ?.trim()
                        ?.takeIf { TaskImageStorage.isLocalImageRef(it) }
                }
                .distinct()
                .toList()
    }

    override val tasksFlow: Flow<List<TaskItem>> = taskDao.getAllTasksFlow().map { entities ->
        entities.map { it.toDomain() }.sortedWith(TaskOrdering.PriorityAndManualOrderComparator)
    }

    override suspend fun getTaskById(id: Long): TaskItem? = withContext(Dispatchers.IO) {
        taskDao.getTaskById(id)?.toDomain()
    }

    override suspend fun addTask(task: TaskItem): Long = withContext(Dispatchers.IO) {
        val localTask = task.copy(isLocallyModified = true)
        val canonicalLine = TodoTxtParser.stringify(localTask)
        val newId = taskDao.insertTask(
            TaskEntity.fromDomain(localTask.copy(originalLine = canonicalLine))
        )
        val allDomain = taskDao.getAllTasks().map { it.toDomain() }
        val normalized = TaskOrdering.insertNewTaskRespectingPriority(allDomain, newId)
        taskDao.insertAll(normalized.map { TaskEntity.fromDomain(it) })
        newId
    }

    override suspend fun updateTask(task: TaskItem) = withContext(Dispatchers.IO) {
        val updated = task.copy(
            isLocallyModified = true,
            originalLine = TodoTxtParser.stringify(task)
        )
        taskDao.updateTask(TaskEntity.fromDomain(updated))
    }

    override suspend fun deleteTask(id: Long) = withContext(Dispatchers.IO) {
        val existing = taskDao.getTaskById(id)?.toDomain()
        taskDao.deleteTask(id)
        if (existing != null) {
            val audioRefs = (extractAudioRefs(existing.text) + extractAudioRefs(existing.originalLine)).distinct()
            deleteAudioFilesIfUnused(audioRefs)
            val imageRefs = (extractLocalImageRefs(existing.text) + extractLocalImageRefs(existing.originalLine)).distinct()
            deleteImageFilesIfUnused(imageRefs)
        }
    }

    override suspend fun reorderTasks(tasks: List<TaskItem>) = withContext(Dispatchers.IO) {
        val updated = tasks.mapIndexed { index, task ->
            val withOrder = task.copy(sortOrder = index, isLocallyModified = true)
            TaskEntity.fromDomain(withOrder.copy(originalLine = TodoTxtParser.stringify(withOrder)))
        }
        taskDao.insertAll(updated)
    }

    override suspend fun archiveCompletedTasks(): Result<Int> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            try {
                val allTasks = taskDao.getAllTasks().map { it.toDomain() }
                val completed = allTasks.filter { it.isCompleted }
                if (completed.isEmpty()) return@withLock Result.success(0)

                val config = preferencesDataStore.configFlow.first()
                val doneContent = completed.joinToString("\n") { TodoTxtParser.stringify(it) }

                // Fetch existing done.txt to append
                val existingDoneResult = webDavClient.get(config.doneUrl, config)
                val existingDone = existingDoneResult.getOrDefault("")
                val newDoneText = if (existingDone.isBlank()) doneContent else "$existingDone\n$doneContent"
                webDavClient.put(config.doneUrl, newDoneText, config)

                // Remove from local database
                taskDao.deleteCompletedTasks()

                // Save remaining tasks to remote todo.txt
                saveToWebDavInternal()

                Result.success(completed.size)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    override suspend fun deleteCompletedTasks(): Unit = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val completedTasks = taskDao.getAllTasks()
                .map { it.toDomain() }
                .filter { it.isCompleted }
            val completedAudioRefs = completedTasks
                .flatMap { extractAudioRefs(it.text) + extractAudioRefs(it.originalLine) }
                .distinct()
            val completedImageRefs = completedTasks
                .flatMap { extractLocalImageRefs(it.text) + extractLocalImageRefs(it.originalLine) }
                .distinct()
            taskDao.deleteCompletedTasks()
            saveToWebDavInternal()
            deleteAudioFilesIfUnused(completedAudioRefs)
            deleteImageFilesIfUnused(completedImageRefs)
        }
    }

    override suspend fun syncWithWebDav(): Result<Unit> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            syncWithWebDavInternal()
        }
    }

    override suspend fun diagnoseWebDav404(config: WebDavConfig): WebDavClient.Connection404Diagnosis =
        webDavClient.diagnoseConnection404(config)

    private suspend fun syncWithWebDavInternal(): Result<Unit> {
        return try {
            val activeId = preferencesDataStore.activeListIdFlow.first()
            val config = preferencesDataStore.configFlow.first()
            val targetUrl = WebDavClient.resolveTodoFileUrl(config.serverUrl)
            if (targetUrl.isEmpty()) {
                return Result.failure(IllegalArgumentException("URL de servidor WebDAV vacía"))
            }

            var effectiveUrl = targetUrl
            var createdInitialRemote = false
            var fetchResult = webDavClient.get(effectiveUrl, config)
            if (fetchResult.isFailure) {
                val err = fetchResult.exceptionOrNull()
                if (err is HttpStatusException && (err.code == 404 || err.code == 405)) {
                    // Check if targetUrl itself is actually a WebDAV directory/collection
                    val collectionCheck = webDavClient.isDirectoryCollection(effectiveUrl, config)
                    val checkErr = collectionCheck.exceptionOrNull()
                    if (checkErr is HttpStatusException && (checkErr.code == 401 || checkErr.code == 403)) {
                        DiagnosticLogger.logWarning("TaskRepository", "Autenticación WebDAV rechazada (${checkErr.code})", checkErr)
                        return Result.failure(checkErr)
                    }
                    if (collectionCheck.getOrDefault(false)) {
                        effectiveUrl = "${effectiveUrl.trimEnd('/')}/todo.txt"
                        fetchResult = webDavClient.get(effectiveUrl, config)
                    }
                }
            }

            val content = if (fetchResult.isSuccess) {
                fetchResult.getOrThrow()
            } else {
                val err = fetchResult.exceptionOrNull()
                if (err is HttpStatusException && err.code == 404) {
                    // First-time connection where todo.txt or its folder does not exist yet on WebDAV
                    val parentDirUrl = effectiveUrl.substringBeforeLast('/') + "/"
                    val dirRes = webDavClient.ensureDirectoryHierarchy(parentDirUrl, config)
                    val dirErr = dirRes.exceptionOrNull()
                    if (dirErr is HttpStatusException && (dirErr.code == 401 || dirErr.code == 403)) {
                        DiagnosticLogger.logWarning("TaskRepository", "Error de permisos/autenticación creando carpeta WebDAV", dirErr)
                        return Result.failure(dirErr)
                    }
                    if (dirErr != null && DiagnosticLogger.isEnabled()) {
                        DiagnosticLogger.logWarning(
                            "TaskRepository",
                            "No se pudo verificar/crear carpeta padre ($parentDirUrl): ${dirErr.message}",
                            dirErr
                        )
                    }

                    val pendingLocal = taskDao.getAllTasks().filter { it.isLocallyModified }
                    val initialContent = pendingLocal
                        .map { it.toDomain() }
                        .sortedWith(TaskOrdering.PriorityAndManualOrderComparator)
                        .joinToString("\n") { TodoTxtParser.stringify(it) }

                    var initPut = webDavClient.put(effectiveUrl, initialContent, config)
                    if (initPut.isFailure) {
                        val putErr = initPut.exceptionOrNull()
                        if (putErr is HttpStatusException && (putErr.code == 404 || putErr.code == 405 || putErr.code == 411) && initialContent.isEmpty()) {
                            val parentCheck = webDavClient.isDirectoryCollection(parentDirUrl, config)
                            val parentCheckErr = parentCheck.exceptionOrNull()
                            if (parentCheckErr is HttpStatusException && (parentCheckErr.code == 401 || parentCheckErr.code == 403)) {
                                DiagnosticLogger.logWarning("TaskRepository", "Autenticación rechazada al verificar carpeta padre", parentCheckErr)
                                return Result.failure(parentCheckErr)
                            }
                            if (parentCheck.getOrDefault(false) || dirRes.isSuccess || putErr.code == 411) {
                                // Some HTTP WebDAV servers reject empty 0-byte PUT bodies
                                initPut = webDavClient.put(effectiveUrl, "\n", config)
                            }
                        }
                    }
                    if (initPut.isFailure) {
                        val finalErr = initPut.exceptionOrNull() ?: err
                        if (DiagnosticLogger.isEnabled() && finalErr is HttpStatusException && finalErr.code == 404) {
                            val grandParentDir = parentDirUrl.trimEnd('/').substringBeforeLast('/', "") + "/"
                            if (grandParentDir.startsWith("http://", ignoreCase = true) ||
                                grandParentDir.startsWith("https://", ignoreCase = true)
                            ) {
                                webDavClient.isDirectoryCollection(grandParentDir, config)
                            }
                        }
                        DiagnosticLogger.logError("TaskRepository", "No se pudo inicializar todo.txt en WebDAV ($effectiveUrl)", finalErr)
                        return Result.failure(finalErr)
                    }
                    createdInitialRemote = true
                    initialContent
                } else {
                    val finalErr = err ?: Exception("Error desconocido conectando con WebDAV")
                    DiagnosticLogger.logError("TaskRepository", "Fallo sincronizando con WebDAV ($effectiveUrl)", finalErr)
                    return Result.failure(finalErr)
                }
            }

            val lines = content.split("\n")
            val parsedTasks = mutableListOf<TaskEntity>()

            lines.forEachIndexed { index, line ->
                val task = TodoTxtParser.parse(line, sortOrder = index)
                if (task != null) {
                    parsedTasks.add(TaskEntity.fromDomain(task))
                }
            }

            // Preserve locally created/modified tasks that have not been pushed to WebDAV yet
            val remoteCanonicalLines = parsedTasks.map { it.originalLine.trim() }.toSet()
            val pendingLocal = if (createdInitialRemote) {
                emptyList()
            } else {
                taskDao.getAllTasks().filter { localEntity ->
                    localEntity.isLocallyModified && !remoteCanonicalLines.contains(localEntity.originalLine.trim())
                }
            }

            taskDao.clearAll()
            // Insert pending local tasks first so their IDs remain intact, then parsed remote tasks (id = 0)
            if (pendingLocal.isNotEmpty()) {
                taskDao.insertAll(pendingLocal)
            }
            taskDao.insertAll(parsedTasks)

            // If there were unpushed local tasks preserved, push the merged list back to WebDAV
            if (pendingLocal.isNotEmpty()) {
                saveToWebDavInternal()
            } else {
                preferencesDataStore.saveListCache(activeId, content)
                preferencesDataStore.updateLastSync()
                uploadPendingAudiosForList(activeId, config)
                uploadPendingImagesForList(activeId, config)
            }

            Result.success(Unit)
        } catch (e: Exception) {
            DiagnosticLogger.logError("TaskRepository", "Excepción sincronizando tareas con WebDAV", e)
            Result.failure(e)
        }
    }

    override suspend fun saveToWebDav(): Result<Unit> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            saveToWebDavInternal()
        }
    }

    override suspend fun switchTaskList(targetListId: String): Result<Unit> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            try {
                val currentListId = preferencesDataStore.activeListIdFlow.first()
                if (currentListId == targetListId) {
                    return@withLock syncWithWebDavInternal()
                }

                // 1. Snapshot current list locally and attempt to push pending edits before switching
                val currentEntities = taskDao.getAllTasks()
                val currentSnapshot = currentEntities.map { it.toDomain() }
                    .joinToString("\n") { TodoTxtParser.stringify(it) }
                preferencesDataStore.saveListCache(currentListId, currentSnapshot)
                if (currentEntities.any { it.isLocallyModified }) {
                    saveToWebDavInternal()
                }

                // 2. Switch active list ID
                preferencesDataStore.setActiveListId(targetListId)

                // 3. Load cached snapshot for target list immediately
                taskDao.clearAll()
                val cached = preferencesDataStore.getListCache(targetListId)
                if (!cached.isNullOrBlank()) {
                    val cachedEntities = cached.split("\n").mapIndexedNotNull { index, line ->
                        TodoTxtParser.parse(line, sortOrder = index)?.let { TaskEntity.fromDomain(it) }
                    }
                    if (cachedEntities.isNotEmpty()) {
                        taskDao.insertAll(cachedEntities)
                    }
                }

                // 4. Sync remote content for the newly active list
                syncWithWebDavInternal()
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private suspend fun saveToWebDavInternal(): Result<Unit> {
        return try {
            val activeId = preferencesDataStore.activeListIdFlow.first()
            val config = preferencesDataStore.configFlow.first()
            var effectiveUrl = WebDavClient.resolveTodoFileUrl(config.serverUrl)
            val allEntities = taskDao.getAllTasks()
            val allTasks = allEntities.map { it.toDomain() }
                .sortedWith(TaskOrdering.PriorityAndManualOrderComparator)
            val data = allTasks.joinToString("\n") { TodoTxtParser.stringify(it) }
            preferencesDataStore.saveListCache(activeId, data)
            var putResult = webDavClient.put(effectiveUrl, data, config)
            if (putResult.isFailure) {
                val err = putResult.exceptionOrNull()
                if (err is HttpStatusException && (err.code == 404 || err.code == 405 || err.code == 409 || err.code == 411)) {
                    val isCollection = webDavClient.isDirectoryCollection(effectiveUrl, config).getOrDefault(false)
                    if (isCollection) {
                        effectiveUrl = "${effectiveUrl.trimEnd('/')}/todo.txt"
                    }
                    val parentDirUrl = effectiveUrl.substringBeforeLast('/') + "/"
                    val dirRes = webDavClient.ensureDirectoryHierarchy(parentDirUrl, config)
                    val dirErr = dirRes.exceptionOrNull()
                    if (dirErr is HttpStatusException && (dirErr.code == 401 || dirErr.code == 403)) {
                        DiagnosticLogger.logWarning("TaskRepository", "Autenticación WebDAV rechazada al guardar", dirErr)
                        return Result.failure(dirErr)
                    }
                    putResult = webDavClient.put(effectiveUrl, data, config)
                    if (putResult.isFailure && data.isEmpty()) {
                        val retryErr = putResult.exceptionOrNull()
                        if (retryErr is HttpStatusException && (retryErr.code == 404 || retryErr.code == 405 || retryErr.code == 411)) {
                            putResult = webDavClient.put(effectiveUrl, "\n", config)
                        }
                    }
                }
            }
            if (putResult.isSuccess) {
                val dirty = allEntities.filter { it.isLocallyModified }
                if (dirty.isNotEmpty()) {
                    taskDao.insertAll(dirty.map { it.copy(isLocallyModified = false) })
                }
                preferencesDataStore.updateLastSync()
                uploadPendingAudiosForList(activeId, config)
                uploadPendingImagesForList(activeId, config)
                Result.success(Unit)
            } else {
                val finalErr = putResult.exceptionOrNull() ?: Exception("Error guardando en WebDAV")
                DiagnosticLogger.logError("TaskRepository", "Error guardando tareas en WebDAV", finalErr)
                Result.failure(finalErr)
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("TaskRepository", "Excepción guardando tareas en WebDAV", e)
            Result.failure(e)
        }
    }

    private fun resolveMarkdownDirUrl(serverUrl: String): String {
        val todoUrl = WebDavClient.resolveTodoFileUrl(serverUrl)
        return todoUrl.substringBeforeLast('/', "")
            .takeIf { it.isNotBlank() }
            ?.let { "$it/" }
            ?: ""
    }

    override suspend fun fetchMarkdownFiles(): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val config = preferencesDataStore.configFlow.first()
            val dirUrl = resolveMarkdownDirUrl(config.serverUrl)
            if (dirUrl.isEmpty()) return@withContext Result.success(emptyList())
            val result = webDavClient.propfind(dirUrl, config)
            if (result.isSuccess) {
                val mdFiles = result.getOrThrow().filter { it.endsWith(".md", ignoreCase = true) }
                Result.success(mdFiles)
            } else {
                Result.failure(result.exceptionOrNull() ?: Exception("Error fetching files"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun fetchMarkdownContent(filename: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val config = preferencesDataStore.configFlow.first()
            val dirUrl = resolveMarkdownDirUrl(config.serverUrl)
            if (dirUrl.isEmpty()) return@withContext Result.failure(IllegalStateException("URL WebDAV no configurada"))
            val fileUrl = dirUrl + filename
            webDavClient.get(fileUrl, config)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun saveMarkdownContent(filename: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val config = preferencesDataStore.configFlow.first()
            val dirUrl = resolveMarkdownDirUrl(config.serverUrl)
            if (dirUrl.isEmpty()) return@withContext Result.failure(IllegalStateException("URL WebDAV no configurada"))
            val fileUrl = dirUrl + filename
            val result = webDavClient.put(fileUrl, content, config)
            if (result.isSuccess) Result.success(Unit) else Result.failure(result.exceptionOrNull() ?: Exception("Error"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteMarkdownFile(filename: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanName = filename.trim()
            if (cleanName.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Nombre de archivo vacío"))
            }
            val config = preferencesDataStore.configFlow.first()
            val dirUrl = resolveMarkdownDirUrl(config.serverUrl)
            if (dirUrl.isEmpty()) return@withContext Result.failure(IllegalStateException("URL WebDAV no configurada"))
            val fileUrl = dirUrl + cleanName
            webDavClient.delete(fileUrl, config).map { Unit }
        } catch (e: Exception) {
            DiagnosticLogger.logError("TaskRepository", "Error eliminando Markdown '$filename' en WebDAV", e)
            Result.failure(e)
        }
    }

    override suspend fun uploadAudioFile(audioRef: String): Result<String> = withContext(Dispatchers.IO) {
        val activeId = preferencesDataStore.activeListIdFlow.first()
        try {
            val localFile = VoiceAudioStorage.resolveAudioFile(context, audioRef)
            if (!localFile.exists() || localFile.length() <= 0L) {
                return@withContext Result.failure(IllegalStateException("Archivo de audio local no encontrado"))
            }
            val config = preferencesDataStore.configFlow.first()
            val audioDirUrl = WebDavClient.resolveAudioDirUrl(config.serverUrl)
            val audioFileUrl = WebDavClient.resolveAudioFileUrl(config.serverUrl, audioRef)
            if (audioDirUrl.isEmpty() || audioFileUrl.isEmpty()) {
                preferencesDataStore.addPendingAudioUpload(activeId, audioRef)
                return@withContext Result.failure(IllegalArgumentException("URL de servidor WebDAV inválida"))
            }

            // Persist in pending queue first; removed as soon as PUT succeeds
            preferencesDataStore.addPendingAudioUpload(activeId, audioRef)

            // Ensure the remote /audio/ subfolder exists (best-effort MKCOL before PUT)
            webDavClient.ensureDirectory(audioDirUrl, config)

            val putResult = webDavClient.putFile(
                url = audioFileUrl,
                file = localFile,
                contentType = "audio/mp4",
                config = config
            )
            if (putResult.isSuccess) {
                preferencesDataStore.removePendingAudioUpload(activeId, audioRef)
                Result.success(audioFileUrl)
            } else {
                val err = putResult.exceptionOrNull() ?: Exception("Error al subir el audio a WebDAV")
                DiagnosticLogger.logError("TaskRepository", "Fallo al subir audio '$audioRef'", err)
                Result.failure(err)
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("TaskRepository", "Excepción subiendo audio '$audioRef'", e)
            runCatching { preferencesDataStore.addPendingAudioUpload(activeId, audioRef) }
            Result.failure(e)
        }
    }

    override suspend fun uploadImageFile(imageRef: String): Result<String> = withContext(Dispatchers.IO) {
        val activeId = preferencesDataStore.activeListIdFlow.first()
        try {
            val localFile = TaskImageStorage.resolveImageFile(context, imageRef)
            if (!localFile.exists() || localFile.length() <= 0L) {
                return@withContext Result.failure(IllegalStateException("Archivo de imagen local no encontrado"))
            }
            val config = preferencesDataStore.configFlow.first()
            val imageDirUrl = WebDavClient.resolveImageDirUrl(config.serverUrl)
            val imageFileUrl = WebDavClient.resolveImageFileUrl(config.serverUrl, imageRef)
            if (imageDirUrl.isEmpty() || imageFileUrl.isEmpty()) {
                preferencesDataStore.addPendingImageUpload(activeId, imageRef)
                return@withContext Result.failure(IllegalArgumentException("URL de servidor WebDAV inválida"))
            }

            preferencesDataStore.addPendingImageUpload(activeId, imageRef)
            webDavClient.ensureDirectoryHierarchy(imageDirUrl, config)

            val putResult = webDavClient.putFile(
                url = imageFileUrl,
                file = localFile,
                contentType = TaskImageStorage.mimeTypeForFile(localFile),
                config = config
            )
            if (putResult.isSuccess) {
                preferencesDataStore.removePendingImageUpload(activeId, imageRef)
                Result.success(imageFileUrl)
            } else {
                val err = putResult.exceptionOrNull() ?: Exception("Error al subir la imagen a WebDAV")
                DiagnosticLogger.logError("TaskRepository", "Fallo al subir imagen '$imageRef'", err)
                Result.failure(err)
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("TaskRepository", "Excepción subiendo imagen '$imageRef'", e)
            runCatching { preferencesDataStore.addPendingImageUpload(activeId, imageRef) }
            Result.failure(e)
        }
    }

    override suspend fun downloadImageFile(imageRef: String): Result<File> = withContext(Dispatchers.IO) {
        try {
            val localFile = TaskImageStorage.resolveImageFile(context, imageRef)
            if (localFile.exists() && localFile.length() > 0L) {
                return@withContext Result.success(localFile)
            }
            val config = preferencesDataStore.configFlow.first()
            val imageFileUrl = WebDavClient.resolveImageFileUrl(config.serverUrl, imageRef)
            if (imageFileUrl.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("URL de imagen inválida"))
            }
            webDavClient.getFile(imageFileUrl, localFile, config)
        } catch (e: Exception) {
            DiagnosticLogger.logError("TaskRepository", "Excepción descargando imagen '$imageRef'", e)
            Result.failure(e)
        }
    }

    override suspend fun hasPendingSyncWork(): Boolean = withContext(Dispatchers.IO) {
        val activeId = preferencesDataStore.activeListIdFlow.first()
        val hasDirtyTasks = taskDao.getAllTasks().any { it.isLocallyModified }
        val hasPendingAudios = preferencesDataStore.hasPendingAudioUploads(activeId)
        val hasPendingImages = preferencesDataStore.hasPendingImageUploads(activeId)
        hasDirtyTasks || hasPendingAudios || hasPendingImages
    }

    override suspend fun reuploadMissingAudios(): Result<AudioReuploadReport> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            try {
                val activeId = preferencesDataStore.activeListIdFlow.first()
                val config = preferencesDataStore.configFlow.first()
                val audioDirUrl = WebDavClient.resolveAudioDirUrl(config.serverUrl)
                if (audioDirUrl.isEmpty()) {
                    return@withLock Result.failure(IllegalArgumentException("URL de servidor WebDAV inválida"))
                }

                // Collect all audio files stored in the app (filesystem + any local task-referenced audios)
                val filesByName = linkedMapOf<String, File>()
                VoiceAudioStorage.listLocalAudioFiles(context).forEach { file ->
                    filesByName[file.name] = file
                }
                taskDao.getAllTasks()
                    .map { it.toDomain() }
                    .flatMap { extractAudioRefs(it.text) + extractAudioRefs(it.originalLine) }
                    .forEach { ref ->
                        val resolved = VoiceAudioStorage.resolveAudioFile(context, ref)
                        if (resolved.exists() && resolved.length() > 0L && !filesByName.containsKey(resolved.name)) {
                            filesByName[resolved.name] = resolved
                        }
                    }

                val localFiles = filesByName.values.toList()
                if (localFiles.isEmpty()) {
                    if (taskDao.getAllTasks().any { it.isLocallyModified }) {
                        saveToWebDavInternal()
                    }
                    return@withLock Result.success(
                        AudioReuploadReport(
                            totalLocal = 0,
                            uploaded = 0,
                            alreadyOnServer = 0,
                            failed = 0
                        )
                    )
                }

                // Ensure remote /audio/ folder exists before listing
                val mkcolResult = webDavClient.ensureDirectory(audioDirUrl, config)
                val propfindResult = webDavClient.propfind(audioDirUrl, config)

                val remoteFileNames: Set<String>? = if (propfindResult.isSuccess) {
                    propfindResult.getOrThrow().toSet()
                } else {
                    val err = propfindResult.exceptionOrNull()
                    if (err is HttpStatusException && (err.code == 405 || err.code == 501 || err.code == 403)) {
                        // Server doesn't support PROPFIND on this collection; fallback to HEAD per file
                        null
                    } else {
                        // If MKCOL also failed with network error or PROPFIND failed due to connectivity, abort cleanly
                        val rootErr = err ?: mkcolResult.exceptionOrNull()
                        return@withLock Result.failure(
                            rootErr ?: IOException("No se pudo conectar con la carpeta de audios en WebDAV")
                        )
                    }
                }

                var uploaded = 0
                var alreadyOnServer = 0
                var failed = 0

                for (file in localFiles) {
                    val existsRemotely = if (remoteFileNames != null) {
                        remoteFileNames.contains(file.name)
                    } else {
                        val fileUrl = WebDavClient.resolveAudioFileUrl(config.serverUrl, file.name)
                        val existsRes = webDavClient.exists(fileUrl, config)
                        if (existsRes.isFailure) {
                            return@withLock Result.failure(
                                existsRes.exceptionOrNull()
                                    ?: IOException("Error comprobando audios en el servidor")
                            )
                        }
                        existsRes.getOrDefault(false)
                    }

                    val canonicalRef = "${VoiceAudioStorage.AUDIOS_SUBDIR}/${file.name}"
                    if (existsRemotely) {
                        alreadyOnServer++
                        preferencesDataStore.removePendingAudioUpload(activeId, canonicalRef)
                    } else {
                        val fileUrl = WebDavClient.resolveAudioFileUrl(config.serverUrl, file.name)
                        val putRes = webDavClient.putFile(
                            url = fileUrl,
                            file = file,
                            contentType = "audio/mp4",
                            config = config
                        )
                        if (putRes.isSuccess) {
                            uploaded++
                            preferencesDataStore.removePendingAudioUpload(activeId, canonicalRef)
                        } else {
                            failed++
                        }
                    }
                }

                if (taskDao.getAllTasks().any { it.isLocallyModified }) {
                    saveToWebDavInternal()
                }

                Result.success(
                    AudioReuploadReport(
                        totalLocal = localFiles.size,
                        uploaded = uploaded,
                        alreadyOnServer = alreadyOnServer,
                        failed = failed
                    )
                )
            } catch (e: Exception) {
                DiagnosticLogger.logError("TaskRepository", "Excepción al resubir audios faltantes", e)
                Result.failure(e)
            }
        }
    }

    private suspend fun uploadPendingAudiosForList(activeId: String, config: WebDavConfig) {
        val queuedRefs = preferencesDataStore.getPendingAudioUploads(activeId)
        val dirtyTaskAudioRefs = taskDao.getAllTasks()
            .filter { it.isLocallyModified }
            .map { it.toDomain() }
            .flatMap { extractAudioRefs(it.text) + extractAudioRefs(it.originalLine) }

        val refsToUpload = (queuedRefs + dirtyTaskAudioRefs)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.substringAfterLast('/').trim() }

        if (refsToUpload.isEmpty()) return

        val audioDirUrl = WebDavClient.resolveAudioDirUrl(config.serverUrl)
        if (audioDirUrl.isEmpty()) return

        webDavClient.ensureDirectory(audioDirUrl, config)

        for (audioRef in refsToUpload) {
            val localFile = VoiceAudioStorage.resolveAudioFile(context, audioRef)
            if (!localFile.exists() || localFile.length() <= 0L) {
                preferencesDataStore.removePendingAudioUpload(activeId, audioRef)
                continue
            }
            val audioFileUrl = WebDavClient.resolveAudioFileUrl(config.serverUrl, audioRef)
            if (audioFileUrl.isEmpty()) continue

            val putResult = webDavClient.putFile(
                url = audioFileUrl,
                file = localFile,
                contentType = "audio/mp4",
                config = config
            )
            if (putResult.isSuccess) {
                preferencesDataStore.removePendingAudioUpload(activeId, audioRef)
            }
        }
    }

    private suspend fun deleteAudioFilesIfUnused(audioRefs: List<String>) {
        if (audioRefs.isEmpty()) return

        val remainingAudioFilenames = taskDao.getAllTasks()
            .map { it.toDomain() }
            .flatMap { extractAudioRefs(it.text) + extractAudioRefs(it.originalLine) }
            .map { it.substringAfterLast('/').trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val refsToDelete = audioRefs
            .filter { ref ->
                val fileName = ref.substringAfterLast('/').trim()
                fileName.isNotEmpty() && !remainingAudioFilenames.contains(fileName)
            }
            .distinctBy { it.substringAfterLast('/').trim() }

        if (refsToDelete.isEmpty()) return

        val config = preferencesDataStore.configFlow.first()
        for (audioRef in refsToDelete) {
            preferencesDataStore.removePendingAudioUploadByFilename(audioRef)
            VoiceAudioStorage.deleteLocalAudioFile(context, audioRef)
            val remoteUrl = WebDavClient.resolveAudioFileUrl(config.serverUrl, audioRef)
            if (remoteUrl.isNotEmpty()) {
                runCatching { webDavClient.delete(remoteUrl, config) }
            }
        }
    }

    private suspend fun uploadPendingImagesForList(activeId: String, config: WebDavConfig) {
        val queuedRefs = preferencesDataStore.getPendingImageUploads(activeId)
        val dirtyTaskImageRefs = taskDao.getAllTasks()
            .filter { it.isLocallyModified }
            .map { it.toDomain() }
            .flatMap { extractLocalImageRefs(it.text) + extractLocalImageRefs(it.originalLine) }

        val refsToUpload = (queuedRefs + dirtyTaskImageRefs)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.substringAfterLast('/').trim() }

        if (refsToUpload.isEmpty()) return

        val imageDirUrl = WebDavClient.resolveImageDirUrl(config.serverUrl)
        if (imageDirUrl.isEmpty()) return

        webDavClient.ensureDirectoryHierarchy(imageDirUrl, config)

        for (imageRef in refsToUpload) {
            val localFile = TaskImageStorage.resolveImageFile(context, imageRef)
            if (!localFile.exists() || localFile.length() <= 0L) {
                preferencesDataStore.removePendingImageUpload(activeId, imageRef)
                continue
            }
            val imageFileUrl = WebDavClient.resolveImageFileUrl(config.serverUrl, imageRef)
            if (imageFileUrl.isEmpty()) continue

            val putResult = webDavClient.putFile(
                url = imageFileUrl,
                file = localFile,
                contentType = TaskImageStorage.mimeTypeForFile(localFile),
                config = config
            )
            if (putResult.isSuccess) {
                preferencesDataStore.removePendingImageUpload(activeId, imageRef)
            }
        }
    }

    private suspend fun deleteImageFilesIfUnused(imageRefs: List<String>) {
        if (imageRefs.isEmpty()) return

        val remainingImageFilenames = taskDao.getAllTasks()
            .map { it.toDomain() }
            .flatMap { extractLocalImageRefs(it.text) + extractLocalImageRefs(it.originalLine) }
            .map { it.substringAfterLast('/').trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val refsToDelete = imageRefs
            .filter { ref ->
                val fileName = ref.substringAfterLast('/').trim()
                fileName.isNotEmpty() && !remainingImageFilenames.contains(fileName)
            }
            .distinctBy { it.substringAfterLast('/').trim() }

        if (refsToDelete.isEmpty()) return

        val config = preferencesDataStore.configFlow.first()
        for (imageRef in refsToDelete) {
            preferencesDataStore.removePendingImageUploadByFilename(imageRef)
            TaskImageStorage.deleteLocalImageFile(context, imageRef)
            val remoteUrl = WebDavClient.resolveImageFileUrl(config.serverUrl, imageRef)
            if (remoteUrl.isNotEmpty()) {
                runCatching { webDavClient.delete(remoteUrl, config) }
            }
        }
    }
}
