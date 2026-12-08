package com.example.stt

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.data.model.WebDavConfig
import com.example.data.remote.WebDavClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.zip.ZipInputStream

class SttModelManager(
    private val context: Context,
    private val webDavClient: WebDavClient
) {

    companion object {
        const val ROOT_DIR_NAME = "stt_models"
        const val BIN_DIR_NAME = "bin"
        const val ONNX_DIR_NAME = "onnx"
        const val STAGING_PREFIX = ".staging_"

        fun getModelsRootDir(filesDir: File): File =
            File(filesDir, ROOT_DIR_NAME).apply { if (!exists()) mkdirs() }

        fun getBinDir(filesDir: File): File =
            File(getModelsRootDir(filesDir), BIN_DIR_NAME).apply { if (!exists()) mkdirs() }

        fun getOnnxDir(filesDir: File): File =
            File(getModelsRootDir(filesDir), ONNX_DIR_NAME).apply { if (!exists()) mkdirs() }

        fun isEncoderFileName(fileName: String): Boolean {
            val base = fileName.substringAfterLast('/').trim().lowercase()
            return base == "encoder-int8.onnx" || (base.startsWith("encoder") && base.endsWith(".onnx"))
        }

        fun isDecoderFileName(fileName: String): Boolean {
            val base = fileName.substringAfterLast('/').trim().lowercase()
            return base == "decoder-joint-int8.onnx" || (base.startsWith("decoder") && base.endsWith(".onnx"))
        }

        fun hasRequiredOnnxFiles(fileNames: Collection<String>): Boolean {
            val hasEncoder = fileNames.any { isEncoderFileName(it) }
            val hasDecoder = fileNames.any { isDecoderFileName(it) }
            return hasEncoder && hasDecoder
        }

        fun isValidOnnxDirectory(dir: File): Boolean {
            if (!dir.exists() || !dir.isDirectory) return false
            val names = dir.walkTopDown()
                .filter { it.isFile && it.length() > 0L }
                .map { it.name }
                .toList()
            return hasRequiredOnnxFiles(names)
        }

        fun calculateDirectorySize(dir: File): Long {
            if (!dir.exists()) return 0L
            return dir.walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() }
        }

        fun calculatePercent(downloadedBytes: Long, totalBytes: Long): Int {
            if (totalBytes <= 0L) return 0
            return ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        }

        fun sanitizeName(raw: String, fallback: String = "modelo"): String {
            val cleaned = raw.trim()
                .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
                .replace(Regex("""_{2,}"""), "_")
                .trim('.', '_')
            return cleaned.ifBlank { fallback }
        }

        fun binModelId(fileName: String): String = "bin:${fileName.trim()}"
        fun onnxModelId(folderName: String): String = "onnx:${folderName.trim()}"

        fun listLocalModelsInDir(filesDir: File): List<SttModelInfo> {
            val result = mutableListOf<SttModelInfo>()
            val binDir = getBinDir(filesDir)
            binDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && it.name.endsWith(".bin", ignoreCase = true) }
                ?.sortedBy { it.name.lowercase() }
                ?.forEach { file ->
                    result.add(
                        SttModelInfo(
                            id = binModelId(file.name),
                            name = file.name,
                            type = SttModelType.WHISPER_BIN,
                            sizeBytes = file.length(),
                            isDownloaded = true,
                            localPath = file.absolutePath,
                            remoteUrl = null,
                            hasRemote = false
                        )
                    )
                }

            val onnxDir = getOnnxDir(filesDir)
            onnxDir.listFiles()
                ?.filter {
                    it.isDirectory &&
                        !it.name.startsWith(STAGING_PREFIX) &&
                        !it.name.startsWith(".") &&
                        isValidOnnxDirectory(it)
                }
                ?.sortedBy { it.name.lowercase() }
                ?.forEach { folder ->
                    result.add(
                        SttModelInfo(
                            id = onnxModelId(folder.name),
                            name = folder.name,
                            type = SttModelType.ONNX_TRANSDUCER,
                            sizeBytes = calculateDirectorySize(folder),
                            isDownloaded = true,
                            localPath = folder.absolutePath,
                            remoteUrl = null,
                            hasRemote = false
                        )
                    )
                }

            return result
        }
    }

    fun listLocalModels(): List<SttModelInfo> = listLocalModelsInDir(context.filesDir)

    fun resolveModelById(modelId: String): SttModelInfo? {
        if (modelId.isBlank()) return null
        return listLocalModels().find { it.id == modelId }
    }

    suspend fun fetchRemoteModelsWithStatus(config: WebDavConfig): Result<List<SttModelInfo>> = withContext(Dispatchers.IO) {
        val localModels = listLocalModels()
        val byId = linkedMapOf<String, SttModelInfo>()
        localModels.forEach { byId[it.id] = it }

        val whisperUrl = config.sttWhisperWebDavUrl.trim()
        val onnxUrl = config.sttOnnxWebDavUrl.trim()

        var whisperFailure: Throwable? = null
        var onnxFailure: Throwable? = null
        var anyRemoteConfigured = false
        var anyRemoteSucceeded = false

        if (whisperUrl.isNotEmpty()) {
            anyRemoteConfigured = true
            val binRes = webDavClient.listFilesByExtensions(whisperUrl, listOf("bin"), config)
            if (binRes.isSuccess) {
                anyRemoteSucceeded = true
                binRes.getOrThrow().forEach { remote ->
                    val id = binModelId(remote.name)
                    val existing = byId[id]
                    if (existing != null) {
                        byId[id] = existing.copy(
                            remoteUrl = remote.href,
                            hasRemote = true,
                            sizeBytes = if (existing.sizeBytes > 0L) existing.sizeBytes else remote.contentLength
                        )
                    } else {
                        byId[id] = SttModelInfo(
                            id = id,
                            name = remote.name,
                            type = SttModelType.WHISPER_BIN,
                            sizeBytes = remote.contentLength,
                            isDownloaded = false,
                            localPath = null,
                            remoteUrl = remote.href,
                            hasRemote = true
                        )
                    }
                }
            } else {
                whisperFailure = binRes.exceptionOrNull()
            }
        }

        if (onnxUrl.isNotEmpty()) {
            anyRemoteConfigured = true
            val onnxRes = webDavClient.listSubdirectories(onnxUrl, config)
            if (onnxRes.isSuccess) {
                anyRemoteSucceeded = true
                onnxRes.getOrThrow().forEach { remoteDir ->
                    val folderName = remoteDir.name.trim().trimEnd('/')
                    if (folderName.isNotEmpty() && !folderName.startsWith(".")) {
                        val id = onnxModelId(folderName)
                        val existing = byId[id]
                        if (existing != null) {
                            byId[id] = existing.copy(
                                remoteUrl = remoteDir.href,
                                hasRemote = true
                            )
                        } else {
                            byId[id] = SttModelInfo(
                                id = id,
                                name = folderName,
                                type = SttModelType.ONNX_TRANSDUCER,
                                sizeBytes = remoteDir.contentLength,
                                isDownloaded = false,
                                localPath = null,
                                remoteUrl = remoteDir.href,
                                hasRemote = true
                            )
                        }
                    }
                }
            } else {
                onnxFailure = onnxRes.exceptionOrNull()
            }
        }

        if (anyRemoteConfigured && !anyRemoteSucceeded) {
            val err = whisperFailure ?: onnxFailure ?: IOException("No se pudo conectar al servidor WebDAV")
            return@withContext Result.failure(err)
        }

        val sorted = byId.values.sortedWith(
            compareByDescending<SttModelInfo> { it.isDownloaded }
                .thenBy { it.type.ordinal }
                .thenBy { it.name.lowercase() }
        )
        Result.success(sorted)
    }

    suspend fun downloadModel(
        model: SttModelInfo,
        config: WebDavConfig,
        onProgress: (percent: Int, statusText: String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): Result<SttModelInfo> = withContext(Dispatchers.IO) {
        val remoteUrl = model.remoteUrl?.trim().orEmpty()
        if (remoteUrl.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Este modelo no tiene URL remota asociada"))
        }
        if (isCancelled()) {
            return@withContext Result.failure(CancellationException("Descarga cancelada"))
        }

        when (model.type) {
            SttModelType.WHISPER_BIN -> downloadWhisperBinModel(model, remoteUrl, config, onProgress, isCancelled)
            SttModelType.ONNX_TRANSDUCER -> downloadOnnxTransducerModel(model, remoteUrl, config, onProgress, isCancelled)
        }
    }

    private suspend fun downloadWhisperBinModel(
        model: SttModelInfo,
        remoteUrl: String,
        config: WebDavConfig,
        onProgress: (percent: Int, statusText: String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<SttModelInfo> {
        val safeName = sanitizeName(model.name, "whisper_model.bin").let {
            if (it.endsWith(".bin", ignoreCase = true)) it else "$it.bin"
        }
        val destFile = File(getBinDir(context.filesDir), safeName)
        onProgress(0, "Descargando $safeName…")
        val downloadRes = webDavClient.downloadToFileWithProgress(
            url = remoteUrl,
            destFile = destFile,
            config = config,
            onProgress = { bytesRead, total ->
                val effectiveTotal = if (total > 0L) total else model.sizeBytes
                val pct = calculatePercent(bytesRead, effectiveTotal)
                onProgress(pct, "Descargando $safeName ($pct%)")
            },
            isCancelled = isCancelled
        )
        return downloadRes.map { file ->
            onProgress(100, "Modelo $safeName descargado")
            model.copy(
                id = binModelId(file.name),
                name = file.name,
                sizeBytes = file.length(),
                isDownloaded = true,
                localPath = file.absolutePath
            )
        }
    }

    private suspend fun downloadOnnxTransducerModel(
        model: SttModelInfo,
        remoteDirUrl: String,
        config: WebDavConfig,
        onProgress: (percent: Int, statusText: String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<SttModelInfo> {
        val folderName = sanitizeName(model.name, "onnx_model")
        val onnxRoot = getOnnxDir(context.filesDir)
        val stagingDir = File(onnxRoot, "$STAGING_PREFIX$folderName")
        val finalDir = File(onnxRoot, folderName)

        if (stagingDir.exists()) {
            stagingDir.deleteRecursively()
        }
        if (!stagingDir.mkdirs()) {
            return Result.failure(IOException("No se pudo crear el directorio temporal de preparación"))
        }

        try {
            onProgress(0, "Analizando carpeta remota $folderName…")
            val filesRes = webDavClient.listAllFilesInDirectory(remoteDirUrl, config)
            if (filesRes.isFailure) {
                stagingDir.deleteRecursively()
                return Result.failure(filesRes.exceptionOrNull() ?: IOException("Error listando archivos ONNX"))
            }
            if (isCancelled()) {
                stagingDir.deleteRecursively()
                return Result.failure(CancellationException("Descarga cancelada"))
            }

            val remoteFiles = filesRes.getOrThrow()
            if (!hasRequiredOnnxFiles(remoteFiles.map { it.name })) {
                stagingDir.deleteRecursively()
                return Result.failure(
                    IllegalStateException(
                        "La carpeta '$folderName' no incluye los archivos obligatorios de codificador (encoder*.onnx) y decodificador (decoder*.onnx)"
                    )
                )
            }

            val totalBytes = remoteFiles.sumOf { it.contentLength.coerceAtLeast(0L) }
            var completedFilesBytes = 0L

            remoteFiles.forEachIndexed { index, remoteFile ->
                if (isCancelled()) {
                    stagingDir.deleteRecursively()
                    return Result.failure(CancellationException("Descarga cancelada"))
                }
                val relativePath = remoteFile.name.trimStart('/')
                val destFile = File(stagingDir, relativePath)
                if (!destFile.canonicalPath.startsWith(stagingDir.canonicalPath)) {
                    throw SecurityException("Ruta de archivo inválida: $relativePath")
                }
                destFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

                var lastFileBytes = 0L
                val fileRes = webDavClient.downloadToFileWithProgress(
                    url = remoteFile.href,
                    destFile = destFile,
                    config = config,
                    onProgress = { bytesRead, fileTotal ->
                        lastFileBytes = bytesRead
                        val pct = if (totalBytes > 0L) {
                            calculatePercent(completedFilesBytes + bytesRead, totalBytes)
                        } else {
                            val perFileBase = (index * 100) / remoteFiles.size
                            val inFileFraction = if (fileTotal > 0L) {
                                ((bytesRead * 100) / fileTotal / remoteFiles.size).toInt()
                            } else 0
                            (perFileBase + inFileFraction).coerceIn(0, 99)
                        }
                        onProgress(pct, "Descargando ${destFile.name} ($pct%)")
                    },
                    isCancelled = isCancelled
                )
                if (fileRes.isFailure) {
                    stagingDir.deleteRecursively()
                    return Result.failure(fileRes.exceptionOrNull() ?: IOException("Error descargando ${remoteFile.name}"))
                }
                completedFilesBytes += remoteFile.contentLength.coerceAtLeast(lastFileBytes)
            }

            if (!isValidOnnxDirectory(stagingDir)) {
                stagingDir.deleteRecursively()
                return Result.failure(IllegalStateException("Validación fallida tras descargar $folderName"))
            }

            if (finalDir.exists()) {
                finalDir.deleteRecursively()
            }
            val moved = stagingDir.renameTo(finalDir)
            if (!moved) {
                stagingDir.copyRecursively(finalDir, overwrite = true)
                stagingDir.deleteRecursively()
            }

            onProgress(100, "Modelo $folderName listo")
            return Result.success(
                model.copy(
                    id = onnxModelId(folderName),
                    name = folderName,
                    sizeBytes = calculateDirectorySize(finalDir),
                    isDownloaded = true,
                    localPath = finalDir.absolutePath
                )
            )
        } catch (e: Exception) {
            runCatching { stagingDir.deleteRecursively() }
            return Result.failure(e)
        }
    }

    suspend fun importLocalModelFromFile(uri: Uri): Result<SttModelInfo> = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri)
        val lowerName = displayName.lowercase()

        return@withContext when {
            lowerName.endsWith(".bin") -> importSingleBinFile(uri, displayName)
            lowerName.endsWith(".zip") -> importZipModelArchive(uri, displayName)
            else -> Result.failure(
                IllegalArgumentException("Formato no compatible ($displayName). Selecciona un archivo .bin, .zip o una carpeta ONNX.")
            )
        }
    }

    private fun importSingleBinFile(uri: Uri, displayName: String): Result<SttModelInfo> {
        val safeName = sanitizeName(displayName, "modelo_whisper.bin").let {
            if (it.endsWith(".bin", ignoreCase = true)) it else "$it.bin"
        }
        val destFile = File(getBinDir(context.filesDir), safeName)
        val tempFile = File(getBinDir(context.filesDir), "$safeName.import.tmp")
        return try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IOException("No se pudo abrir el archivo .bin"))
            input.use { stream ->
                tempFile.outputStream().use { out ->
                    stream.copyTo(out)
                }
            }
            if (tempFile.length() <= 0L) {
                runCatching { tempFile.delete() }
                return Result.failure(IOException("El archivo .bin está vacío"))
            }
            if (destFile.exists()) runCatching { destFile.delete() }
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                runCatching { tempFile.delete() }
            }
            Result.success(
                SttModelInfo(
                    id = binModelId(destFile.name),
                    name = destFile.name,
                    type = SttModelType.WHISPER_BIN,
                    sizeBytes = destFile.length(),
                    isDownloaded = true,
                    localPath = destFile.absolutePath,
                    hasRemote = false
                )
            )
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            Result.failure(e)
        }
    }

    private fun importZipModelArchive(uri: Uri, displayName: String): Result<SttModelInfo> {
        val baseFolder = sanitizeName(displayName.removeSuffix(".zip").removeSuffix(".ZIP"), "modelo_importado")
        val onnxRoot = getOnnxDir(context.filesDir)
        val stagingDir = File(onnxRoot, "$STAGING_PREFIX$baseFolder")
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        stagingDir.mkdirs()

        return try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IOException("No se pudo abrir el archivo .zip"))
            val extractedFiles = mutableListOf<File>()
            ZipInputStream(BufferedInputStream(input)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val outFile = File(stagingDir, entry.name)
                        if (!outFile.canonicalPath.startsWith(stagingDir.canonicalPath)) {
                            throw SecurityException("Entrada ZIP inválida: ${entry.name}")
                        }
                        outFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
                        outFile.outputStream().use { out ->
                            zis.copyTo(out)
                        }
                        extractedFiles.add(outFile)
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (extractedFiles.isEmpty()) {
                stagingDir.deleteRecursively()
                return Result.failure(IOException("El archivo .zip no contiene archivos válidos"))
            }

            // Case 1: ZIP wraps a single .bin Whisper model
            val binFiles = extractedFiles.filter { it.name.endsWith(".bin", ignoreCase = true) && it.length() > 0L }
            if (binFiles.size == 1 && !hasRequiredOnnxFiles(extractedFiles.map { it.name })) {
                val singleBin = binFiles.first()
                val binName = sanitizeName(singleBin.name, "modelo.bin")
                val destBin = File(getBinDir(context.filesDir), binName)
                singleBin.copyTo(destBin, overwrite = true)
                stagingDir.deleteRecursively()
                return Result.success(
                    SttModelInfo(
                        id = binModelId(destBin.name),
                        name = destBin.name,
                        type = SttModelType.WHISPER_BIN,
                        sizeBytes = destBin.length(),
                        isDownloaded = true,
                        localPath = destBin.absolutePath,
                        hasRemote = false
                    )
                )
            }

            // Case 2: ZIP contains an ONNX Transducer folder (possibly nested inside 1 top-level folder)
            val topChildren = stagingDir.listFiles().orEmpty()
            val candidateSourceDir = if (topChildren.size == 1 && topChildren[0].isDirectory) {
                topChildren[0]
            } else {
                stagingDir
            }

            if (!isValidOnnxDirectory(candidateSourceDir)) {
                stagingDir.deleteRecursively()
                return Result.failure(
                    IllegalStateException("El archivo .zip no contiene un modelo .bin válido ni una carpeta ONNX con encoder y decoder")
                )
            }

            val finalName = sanitizeName(
                if (candidateSourceDir != stagingDir) candidateSourceDir.name else baseFolder,
                baseFolder
            )
            val finalDir = File(onnxRoot, finalName)
            if (finalDir.exists()) finalDir.deleteRecursively()
            if (candidateSourceDir != stagingDir) {
                candidateSourceDir.copyRecursively(finalDir, overwrite = true)
                stagingDir.deleteRecursively()
            } else if (!stagingDir.renameTo(finalDir)) {
                stagingDir.copyRecursively(finalDir, overwrite = true)
                stagingDir.deleteRecursively()
            }

            Result.success(
                SttModelInfo(
                    id = onnxModelId(finalName),
                    name = finalName,
                    type = SttModelType.ONNX_TRANSDUCER,
                    sizeBytes = calculateDirectorySize(finalDir),
                    isDownloaded = true,
                    localPath = finalDir.absolutePath,
                    hasRemote = false
                )
            )
        } catch (e: Exception) {
            runCatching { stagingDir.deleteRecursively() }
            Result.failure(e)
        }
    }

    suspend fun importLocalOnnxDirectory(treeUri: Uri): Result<SttModelInfo> = withContext(Dispatchers.IO) {
        val docTree = DocumentFile.fromTreeUri(context, treeUri)
            ?: return@withContext Result.failure(IOException("No se pudo acceder a la carpeta seleccionada"))

        val folderName = sanitizeName(docTree.name ?: "modelo_onnx", "modelo_onnx")
        val collectedDocs = mutableListOf<Pair<String, DocumentFile>>()

        fun collectRecursive(dir: DocumentFile, prefix: String) {
            dir.listFiles().forEach { child ->
                val name = child.name ?: return@forEach
                val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                if (child.isDirectory) {
                    collectRecursive(child, rel)
                } else if (child.isFile) {
                    collectedDocs.add(rel to child)
                }
            }
        }
        collectRecursive(docTree, "")

        if (!hasRequiredOnnxFiles(collectedDocs.map { it.first })) {
            return@withContext Result.failure(
                IllegalStateException(
                    "La carpeta '$folderName' debe incluir un codificador (encoder*.onnx) y un decodificador (decoder*.onnx)"
                )
            )
        }

        val onnxRoot = getOnnxDir(context.filesDir)
        val stagingDir = File(onnxRoot, "$STAGING_PREFIX$folderName")
        val finalDir = File(onnxRoot, folderName)
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        stagingDir.mkdirs()

        return@withContext try {
            collectedDocs.forEach { (relPath, doc) ->
                val destFile = File(stagingDir, relPath)
                if (!destFile.canonicalPath.startsWith(stagingDir.canonicalPath)) {
                    throw SecurityException("Ruta inválida: $relPath")
                }
                destFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
                val input = context.contentResolver.openInputStream(doc.uri)
                    ?: throw IOException("No se pudo leer $relPath")
                input.use { stream ->
                    destFile.outputStream().use { out -> stream.copyTo(out) }
                }
            }
            if (!isValidOnnxDirectory(stagingDir)) {
                stagingDir.deleteRecursively()
                return@withContext Result.failure(IllegalStateException("Estructura de modelo ONNX inválida"))
            }
            if (finalDir.exists()) finalDir.deleteRecursively()
            if (!stagingDir.renameTo(finalDir)) {
                stagingDir.copyRecursively(finalDir, overwrite = true)
                stagingDir.deleteRecursively()
            }
            Result.success(
                SttModelInfo(
                    id = onnxModelId(folderName),
                    name = folderName,
                    type = SttModelType.ONNX_TRANSDUCER,
                    sizeBytes = calculateDirectorySize(finalDir),
                    isDownloaded = true,
                    localPath = finalDir.absolutePath,
                    hasRemote = false
                )
            )
        } catch (e: Exception) {
            runCatching { stagingDir.deleteRecursively() }
            Result.failure(e)
        }
    }

    fun deleteLocalModel(model: SttModelInfo): Boolean {
        val targetPath = model.localPath ?: return false
        val target = File(targetPath)
        val rootPath = getModelsRootDir(context.filesDir).canonicalPath
        if (!target.canonicalPath.startsWith(rootPath)) return false
        return if (target.isDirectory) {
            target.deleteRecursively()
        } else {
            target.delete()
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val value = cursor.getString(idx)
                    if (!value.isNullOrBlank()) return value
                }
            }
        }
        return DocumentFile.fromSingleUri(context, uri)?.name
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "modelo"
    }
}
