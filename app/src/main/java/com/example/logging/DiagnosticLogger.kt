package com.example.logging

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure JVM thread-safe log file store with:
 * - Opt-in enabled flag (defaults to false; writes nothing when disabled)
 * - Automatic credential/token/secret redaction
 * - Bounded file size keeping the most recent entries
 * - Safe uncaught exception handler chaining
 */
class DiagnosticLogStore(
    private val logFile: File,
    private val maxBytes: Int = DEFAULT_MAX_BYTES,
    private val trimTargetBytes: Int = DEFAULT_TRIM_TARGET_BYTES,
    initialEnabled: Boolean = false
) {
    companion object {
        const val DEFAULT_MAX_BYTES = 128 * 1024 // 128 KB
        const val DEFAULT_TRIM_TARGET_BYTES = 96 * 1024 // ~96 KB kept after rotation
        private const val ENTRY_SEPARATOR = "----------------------------------------\n"
        private const val TRUNCATION_BANNER = "[... registros anteriores recortados por límite de tamaño ...]\n"

        private val URL_CREDENTIALS_REGEX = Regex("""(https?://)([^/\s:@]+):([^/\s@]+)@""", RegexOption.IGNORE_CASE)
        private val AUTH_HEADER_REGEX = Regex("""(?i)\b(Authorization|Proxy-Authorization)\s*[:=]\s*(Basic|Bearer|Digest)\s+[^\r\n,;]+""")
        private val BASIC_OR_BEARER_TOKEN_REGEX = Regex("""(?i)\b(Basic|Bearer)\s+[A-Za-z0-9+/=._-]{8,}""")
        private val JSON_SECRET_REGEX = Regex(
            """(?i)"(dav_?pass|password|contraseña|passwd|token|access_token|refresh_token|secret|api_key|apikey|clave)"\s*:\s*"[^"]*""""
        )
        private val KV_SECRET_REGEX = Regex(
            """(?i)\b(dav_?pass|password|contraseña|passwd|token|access_token|refresh_token|secret|api_key|apikey|clave)\s*[:=]\s*([^\s,&;\]\)]+)"""
        )

        fun sanitize(raw: String?): String {
            if (raw.isNullOrEmpty()) return ""
            var cleaned = raw
            cleaned = URL_CREDENTIALS_REGEX.replace(cleaned) { match ->
                "${match.groupValues[1]}***:***@"
            }
            cleaned = AUTH_HEADER_REGEX.replace(cleaned) { match ->
                "${match.groupValues[1]}: [REDACTADO]"
            }
            cleaned = BASIC_OR_BEARER_TOKEN_REGEX.replace(cleaned) { match ->
                "${match.groupValues[1]} [REDACTADO]"
            }
            cleaned = JSON_SECRET_REGEX.replace(cleaned) { match ->
                "\"${match.groupValues[1]}\": \"[REDACTADO]\""
            }
            cleaned = KV_SECRET_REGEX.replace(cleaned) { match ->
                "${match.groupValues[1]}=[REDACTADO]"
            }
            return cleaned
        }

        fun formatStackTrace(throwable: Throwable): String {
            val sw = StringWriter()
            val pw = PrintWriter(sw)
            throwable.printStackTrace(pw)
            pw.flush()
            return sanitize(sw.toString().trimEnd())
        }
    }

    private val lock = Any()

    @Volatile
    private var enabled: Boolean = initialEnabled

    @Volatile
    private var handlerInstalled = false

    @Volatile
    private var previousUncaughtHandler: Thread.UncaughtExceptionHandler? = null

    fun isEnabled(): Boolean = enabled

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
    }

    fun logEvent(
        level: String,
        tag: String,
        description: String,
        throwable: Throwable? = null,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        if (!enabled) return
        val formattedTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(timestampMs))
        val safeLevel = sanitize(level).ifBlank { "ERROR" }
        val safeTag = sanitize(tag).ifBlank { "App" }
        val safeDesc = sanitize(description).ifBlank { "Evento sin descripción" }

        val entry = buildString {
            append('[').append(formattedTime).append("] ")
            append(safeLevel).append(" [").append(safeTag).append("] ")
            append(safeDesc).append('\n')
            if (throwable != null) {
                append(formatStackTrace(throwable)).append('\n')
            }
            append(ENTRY_SEPARATOR)
        }

        synchronized(lock) {
            if (!enabled) return
            writeBoundedEntryLocked(entry)
        }
    }

    private fun writeBoundedEntryLocked(entry: String) {
        runCatching {
            logFile.parentFile?.let { parent ->
                if (!parent.exists()) parent.mkdirs()
            }

            var entryBytes = entry.toByteArray(Charsets.UTF_8)
            val maxSingleEntryBytes = (maxBytes - 1024).coerceAtLeast(1024)
            if (entryBytes.size > maxSingleEntryBytes) {
                val truncatedStr = String(entryBytes, 0, maxSingleEntryBytes, Charsets.UTF_8) +
                    "\n[... entrada truncada por tamaño ...]\n$ENTRY_SEPARATOR"
                entryBytes = truncatedStr.toByteArray(Charsets.UTF_8)
            }

            val existingLen = if (logFile.exists()) logFile.length() else 0L
            if (existingLen + entryBytes.size > maxBytes) {
                val existingBytes = if (logFile.exists()) logFile.readBytes() else ByteArray(0)
                val bannerBytes = TRUNCATION_BANNER.toByteArray(Charsets.UTF_8)
                val keepBudget = (trimTargetBytes - entryBytes.size - bannerBytes.size)
                    .coerceAtLeast(0)
                val combined = if (keepBudget > 0 && existingBytes.isNotEmpty()) {
                    val startOffset = (existingBytes.size - keepBudget).coerceAtLeast(0)
                    val alignedStart = alignToNextLineStart(existingBytes, startOffset)
                    val tailSlice = if (alignedStart < existingBytes.size) {
                        existingBytes.copyOfRange(alignedStart, existingBytes.size)
                    } else {
                        ByteArray(0)
                    }
                    bannerBytes + tailSlice + entryBytes
                } else {
                    entryBytes
                }
                logFile.outputStream().use { out ->
                    out.write(combined)
                    out.flush()
                }
            } else {
                java.io.FileOutputStream(logFile, true).use { out ->
                    out.write(entryBytes)
                    out.flush()
                }
            }
        }
    }

    private fun alignToNextLineStart(bytes: ByteArray, startOffset: Int): Int {
        if (startOffset <= 0) return 0
        for (i in startOffset until bytes.size) {
            if (bytes[i] == '\n'.code.toByte()) {
                return (i + 1).coerceAtMost(bytes.size)
            }
        }
        return startOffset
    }

    fun readLogs(): String {
        synchronized(lock) {
            if (!logFile.exists() || logFile.length() <= 0L) return ""
            return runCatching { logFile.readText(Charsets.UTF_8) }.getOrDefault("")
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            runCatching {
                if (logFile.exists()) {
                    logFile.writeText("", Charsets.UTF_8)
                    logFile.delete()
                }
            }
        }
    }

    fun getLogSizeBytes(): Long {
        synchronized(lock) {
            return if (logFile.exists()) logFile.length() else 0L
        }
    }

    fun installUncaughtExceptionHandler() {
        synchronized(lock) {
            if (handlerInstalled) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            previousUncaughtHandler = previous
            val wrapper = Thread.UncaughtExceptionHandler { thread, throwable ->
                try {
                    if (enabled) {
                        logEvent(
                            level = "CRASH",
                            tag = "UncaughtException",
                            description = "Excepción no controlada en el hilo '${thread.name}'",
                            throwable = throwable
                        )
                    }
                } catch (_: Throwable) {
                    // Never interfere with normal termination or mask original exception
                } finally {
                    previous?.uncaughtException(thread, throwable)
                }
            }
            Thread.setDefaultUncaughtExceptionHandler(wrapper)
            handlerInstalled = true
        }
    }
}

/**
 * Application-wide diagnostic logger writing exclusively to app-private storage (`filesDir/diagnostic_logs`).
 * Disabled by default (`false`) and never records passwords, tokens, auth headers, or personal data.
 */
object DiagnosticLogger {
    private const val META_PREFS = "wdtask_diagnostic_meta"
    private const val KEY_ENABLED_MIRROR = "diagnostic_logs_enabled_mirror"
    private const val LOG_DIR = "diagnostic_logs"
    private const val LOG_FILE = "wdtask_diagnostic.log"

    @Volatile
    private var store: DiagnosticLogStore? = null

    @Volatile
    private var metaPrefs: SharedPreferences? = null

    fun init(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
        metaPrefs = prefs
        val persistedEnabled = prefs.getBoolean(KEY_ENABLED_MIRROR, false)
        if (store == null) {
            synchronized(this) {
                if (store == null) {
                    val file = File(File(appCtx.filesDir, LOG_DIR), LOG_FILE)
                    store = DiagnosticLogStore(
                        logFile = file,
                        initialEnabled = persistedEnabled
                    )
                }
            }
        } else {
            store?.setEnabled(persistedEnabled)
        }
        store?.installUncaughtExceptionHandler()
    }

    fun isEnabled(): Boolean = store?.isEnabled() == true

    fun setEnabled(enabled: Boolean) {
        metaPrefs?.edit()?.putBoolean(KEY_ENABLED_MIRROR, enabled)?.apply()
        store?.setEnabled(enabled)
    }

    fun logError(tag: String, description: String, throwable: Throwable? = null) {
        store?.logEvent(
            level = "ERROR",
            tag = tag,
            description = description,
            throwable = throwable
        )
    }

    fun logWarning(tag: String, description: String, throwable: Throwable? = null) {
        store?.logEvent(
            level = "WARN",
            tag = tag,
            description = description,
            throwable = throwable
        )
    }

    fun logInfo(tag: String, description: String) {
        store?.logEvent(
            level = "INFO",
            tag = tag,
            description = description,
            throwable = null
        )
    }

    fun readLogs(): String = store?.readLogs().orEmpty()

    fun clearLogs() {
        store?.clearLogs()
    }

    fun getLogSizeBytes(): Long = store?.getLogSizeBytes() ?: 0L
}
