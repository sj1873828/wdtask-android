package com.example.stt

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.Locale

enum class SttModelType(val label: String) {
    WHISPER_BIN("Whisper (.bin)"),
    ONNX_TRANSDUCER("ONNX Transducer")
}

data class SttModelInfo(
    val id: String,
    val name: String,
    val type: SttModelType,
    val sizeBytes: Long,
    val isDownloaded: Boolean,
    val localPath: String? = null,
    val remoteUrl: String? = null,
    val hasRemote: Boolean = false
)

data class SttLanguageOption(
    val code: String,
    val displayName: String
)

enum class SegmentIntervalOption(val minutes: Int, val label: String) {
    DISABLED(0, "Desactivado"),
    TWO_MIN(2, "Cada 2 minutos"),
    FIVE_MIN(5, "Cada 5 minutos"),
    TEN_MIN(10, "Cada 10 minutos"),
    TWENTY_MIN(20, "Cada 20 minutos");

    companion object {
        fun fromMinutes(minutes: Int): SegmentIntervalOption {
            return entries.find { it.minutes == minutes } ?: DISABLED
        }
    }
}

data class TranscriptionPreferences(
    val selectedModelId: String = "",
    val languageCode: String = "es",
    val trimSilences: Boolean = true,
    val fastMode: Boolean = false,
    val segmentMinutes: Int = 0
)

data class TranscriptionProgress(
    val audioRef: String,
    val statusMessage: String,
    val percent: Int? = null,
    val isRunning: Boolean = true,
    val isFinished: Boolean = false,
    val error: String? = null,
    val transcriptText: String? = null,
    val transcriptFile: File? = null
)

object SttSupportedLanguages {
    val all: List<SttLanguageOption> = listOf(
        SttLanguageOption("auto", "Detección automática"),
        SttLanguageOption("es", "Español"),
        SttLanguageOption("en", "Inglés"),
        SttLanguageOption("fr", "Francés"),
        SttLanguageOption("de", "Alemán"),
        SttLanguageOption("pt", "Portugués"),
        SttLanguageOption("it", "Italiano"),
        SttLanguageOption("ca", "Catalán"),
        SttLanguageOption("eu", "Euskera"),
        SttLanguageOption("gl", "Gallego"),
        SttLanguageOption("nl", "Neerlandés"),
        SttLanguageOption("pl", "Polaco"),
        SttLanguageOption("ru", "Ruso"),
        SttLanguageOption("uk", "Ucraniano"),
        SttLanguageOption("ja", "Japonés"),
        SttLanguageOption("ko", "Coreano"),
        SttLanguageOption("zh", "Chino"),
        SttLanguageOption("ar", "Árabe"),
        SttLanguageOption("hi", "Hindi"),
        SttLanguageOption("tr", "Turco")
    )

    fun displayNameFor(code: String): String {
        val clean = code.trim().lowercase()
        return all.find { it.code == clean }?.displayName ?: clean.uppercase(Locale.getDefault())
    }
}

object SttFormatting {
    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Tamaño desconocido"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}

object TranscriptionEventBus {
    private val _activeTranscriptions = MutableStateFlow<Map<String, TranscriptionProgress>>(emptyMap())
    val activeTranscriptions: StateFlow<Map<String, TranscriptionProgress>> = _activeTranscriptions.asStateFlow()

    private val _completions = MutableSharedFlow<TranscriptionProgress>(extraBufferCapacity = 16)
    val completions: SharedFlow<TranscriptionProgress> = _completions.asSharedFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun publishProgress(progress: TranscriptionProgress) {
        if (progress.isFinished) {
            _activeTranscriptions.update { it - progress.audioRef }
            _completions.tryEmit(progress)
            val msg = if (progress.error != null) {
                "Error al transcribir: ${progress.error}"
            } else {
                "Transcripción guardada en ${progress.transcriptFile?.name ?: "archivo .txt"}"
            }
            _messages.tryEmit(msg)
        } else {
            _activeTranscriptions.update { it + (progress.audioRef to progress) }
        }
    }
}
