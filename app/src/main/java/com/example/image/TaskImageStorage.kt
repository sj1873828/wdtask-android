package com.example.image

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TaskImageStorage {
    const val IMAGES_SUBDIR = "imagen"
    private const val MAX_IMAGE_DIMENSION = 2048

    fun getImagesDir(context: Context): File {
        return File(context.filesDir, IMAGES_SUBDIR).apply {
            if (!exists()) mkdirs()
        }
    }

    fun isLocalImageRef(ref: String?): Boolean {
        val trimmed = ref?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("undefined", ignoreCase = true)) return false
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true)
        ) {
            return false
        }
        return true
    }

    fun toStoredPath(file: File): String = "$IMAGES_SUBDIR/${file.name}"

    fun createNewImageFile(context: Context, extension: String = "jpg"): File {
        val safeExt = extension.lowercase(Locale.US)
            .removePrefix(".")
            .takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif") }
            ?: "jpg"
        val normalizedExt = if (safeExt == "jpeg") "jpg" else safeExt
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return File(getImagesDir(context), "img_$stamp.$normalizedExt")
    }

    fun resolveImageFile(context: Context, imageRef: String): File {
        val cleaned = imageRef.trim()
            .removePrefix("$IMAGES_SUBDIR/")
            .removePrefix("imagenes/")
            .removePrefix("/")
            .substringAfterLast('/')
            .trim()
        return File(getImagesDir(context), cleaned)
    }

    fun mimeTypeForFile(file: File): String {
        return when (file.extension.lowercase(Locale.US)) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            else -> "image/jpeg"
        }
    }

    fun listLocalImageFiles(context: Context): List<File> {
        val dir = File(context.filesDir, IMAGES_SUBDIR)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.length() > 0L }
            ?.sortedBy { it.lastModified() }
            ?: emptyList()
    }

    fun deleteLocalImageFile(context: Context, imageRef: String) {
        val cleaned = imageRef.trim()
        if (cleaned.isEmpty()) return
        val file = resolveImageFile(context, cleaned)
        if (file.exists()) {
            runCatching { file.delete() }
        }
    }

    suspend fun saveImageFromUri(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
        runCatching {
            val mimeType = context.contentResolver.getType(uri)?.lowercase(Locale.US)
            val extFromUri = uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() }
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes()
            } ?: return@withContext null
            saveImageBytes(context, rawBytes, mimeType, extFromUri)
        }.getOrNull()
    }

    suspend fun saveImageBytes(
        context: Context,
        rawBytes: ByteArray,
        mimeType: String? = null,
        extHint: String? = null
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            if (rawBytes.isEmpty()) return@withContext null
            val normalizedMime = mimeType?.lowercase(Locale.US)
            val extFromMime = normalizedMime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }

            // Validate it's a real image
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext null
            }

            // Preserve GIF directly without re-encoding
            val isGif = extFromMime.equals("gif", true) || bounds.outMimeType.equals("image/gif", true)
            if (isGif) {
                val outFile = createNewImageFile(context, "gif")
                FileOutputStream(outFile).use { it.write(rawBytes) }
                return@withContext outFile
            }

            val prefersPng = extFromMime.equals("png", true) ||
                extHint.equals("png", true) ||
                bounds.outMimeType.equals("image/png", true)
            val targetExt = if (prefersPng) "png" else "jpg"

            val needsResize = bounds.outWidth > MAX_IMAGE_DIMENSION || bounds.outHeight > MAX_IMAGE_DIMENSION
            if (!needsResize && rawBytes.size <= 4 * 1024 * 1024) {
                val finalExt = extFromMime ?: extHint ?: targetExt
                val outFile = createNewImageFile(context, finalExt)
                FileOutputStream(outFile).use { it.write(rawBytes) }
                return@withContext outFile
            }

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIMENSION, MAX_IMAGE_DIMENSION)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return@withContext null

            try {
                val outFile = createNewImageFile(context, targetExt)
                val format = if (targetExt == "png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                val quality = if (targetExt == "png") 100 else 88
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(format, quality, out)
                }
                if (outFile.exists() && outFile.length() > 0L) outFile else null
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }

    suspend fun saveImageFromDataUri(context: Context, dataUri: String): File? = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = dataUri.trim()
            if (!trimmed.startsWith("data:image/", ignoreCase = true)) return@withContext null
            val commaIdx = trimmed.indexOf(',')
            if (commaIdx <= 0) return@withContext null
            val header = trimmed.substring(0, commaIdx).lowercase(Locale.US)
            val payload = trimmed.substring(commaIdx + 1)
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            if (bytes.isEmpty()) return@withContext null

            val ext = when {
                header.contains("png") -> "png"
                header.contains("webp") -> "webp"
                header.contains("gif") -> "gif"
                else -> "jpg"
            }
            val outFile = createNewImageFile(context, ext)
            FileOutputStream(outFile).use { it.write(bytes) }
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        }.getOrNull()
    }

    suspend fun saveBitmapAsImage(context: Context, bitmap: Bitmap): File? = withContext(Dispatchers.IO) {
        runCatching {
            val outFile = createNewImageFile(context, "png")
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            FileOutputStream(outFile).use { it.write(baos.toByteArray()) }
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        }.getOrNull()
    }

    suspend fun importFromClipboard(context: Context): File? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return null
        val clip = clipboard.primaryClip ?: return null
        val description = clip.description

        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            val uri = item.uri ?: item.intent?.data
            if (uri != null) {
                val hasImageMime = description?.let { desc ->
                    (0 until desc.mimeTypeCount).any { idx ->
                        val mime = desc.getMimeType(idx)
                        mime.startsWith("image/", ignoreCase = true) ||
                            mime == ClipDescription.MIMETYPE_TEXT_URILIST
                    }
                } ?: true
                if (hasImageMime || context.contentResolver.getType(uri)?.startsWith("image/", true) == true) {
                    val saved = saveImageFromUri(context, uri)
                    if (saved != null) return saved
                }
            }
            val text = item.text?.toString()?.trim().orEmpty()
            if (text.startsWith("data:image/", ignoreCase = true)) {
                val saved = saveImageFromDataUri(context, text)
                if (saved != null) return saved
            }
            if (text.startsWith("content://", ignoreCase = true) || text.startsWith("file://", ignoreCase = true)) {
                val parsedUri = runCatching { Uri.parse(text) }.getOrNull()
                if (parsedUri != null) {
                    val saved = saveImageFromUri(context, parsedUri)
                    if (saved != null) return saved
                }
            }
        }
        return null
    }

    fun shareImageFile(context: Context, imageRef: String) {
        val file = resolveImageFile(context, imageRef)
        if (!file.exists() || file.length() <= 0L) {
            Toast.makeText(context, "La imagen no está disponible en este dispositivo", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeTypeForFile(file)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Compartir imagen con…").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, "No se pudo compartir la imagen", Toast.LENGTH_SHORT).show()
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
