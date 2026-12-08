package com.example.stt

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.example.audio.VoiceAudioStorage
import com.example.data.model.WebDavConfig
import com.example.data.remote.WebDavClient
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import dev.ffmpegkit.whisper.Whisper
import dev.ffmpegkit.whisper.WhisperConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class ResolvedOnnxModelFiles(
    val encoderFile: File,
    val decoderFile: File,
    val joinerFile: File?,
    val tokensFile: File,
    val isWhisperOnnx: Boolean,
    val isNemoTransducer: Boolean,
    val isStreaming: Boolean
)

class TranscriptionEngine(
    private val context: Context,
    private val modelManager: SttModelManager,
    private val webDavClient: WebDavClient
) {

    companion object {
        const val TARGET_SAMPLE_RATE = 16_000

        fun resolveTranscriptFile(audioFile: File): File {
            val baseName = audioFile.nameWithoutExtension.ifBlank { audioFile.name }
            return File(audioFile.parentFile ?: audioFile.absoluteFile.parentFile, "$baseName.txt")
        }

        fun resolveTranscriptFileForRef(context: Context, audioRef: String): File {
            val audioFile = VoiceAudioStorage.resolveAudioFile(context, audioRef)
            return resolveTranscriptFile(audioFile)
        }

        fun readExistingTranscript(context: Context, audioRef: String): Pair<File, String>? {
            val txtFile = resolveTranscriptFileForRef(context, audioRef)
            if (!txtFile.exists() || txtFile.length() <= 0L) return null
            val content = runCatching { txtFile.readText(Charsets.UTF_8) }.getOrNull()?.trim()
            if (content.isNullOrEmpty()) return null
            return txtFile to content
        }

        private val VOICE_NOTE_PLACEHOLDER_REGEX = Regex(
            """\b(?:Nota|Subtarea)\s+de\s+voz(?:\s*\(\d{1,2}:\d{2}\))?""",
            RegexOption.IGNORE_CASE
        )
        private val AUDIO_TAG_REGEX = Regex("""audio:\[[^\]]*\]""")

        fun applyTranscriptToTaskText(
            taskText: String,
            transcript: String,
            previousTranscript: String? = null
        ): String {
            val cleanTranscript = transcript
                .replace(Regex("""[\r\n]+"""), " ")
                .replace(Regex("""\s{2,}"""), " ")
                .trim()
            if (cleanTranscript.isBlank()) return taskText

            val cleanPrev = previousTranscript
                ?.replace(Regex("""[\r\n]+"""), " ")
                ?.replace(Regex("""\s{2,}"""), " ")
                ?.trim()
                .orEmpty()

            if (VOICE_NOTE_PLACEHOLDER_REGEX.containsMatchIn(taskText)) {
                return VOICE_NOTE_PLACEHOLDER_REGEX.replaceFirst(taskText, Regex.escapeReplacement(cleanTranscript))
                    .replace(Regex("""\s{2,}"""), " ")
                    .trim()
            }

            if (cleanPrev.isNotEmpty() && taskText.contains(cleanPrev)) {
                val idx = taskText.indexOf(cleanPrev)
                return (taskText.substring(0, idx) + cleanTranscript + taskText.substring(idx + cleanPrev.length))
                    .replace(Regex("""\s{2,}"""), " ")
                    .trim()
            }

            if (taskText.contains(cleanTranscript)) {
                return taskText
            }

            val strippedTitle = taskText
                .replace(Regex("""(?:title|url|favicon|image|audio):\[[^\]]*\]"""), " ")
                .replace(Regex("""due:\S+|rec:\S+|start:\d{1,2}:\d{2}|end:\d{1,2}:\d{2}|spent:\S+"""), " ")
                .replace(Regex("""(?:^|\s)[+@]\S+"""), " ")
                .replace(Regex("""\s{2,}"""), " ")
                .trim()

            if (strippedTitle.isEmpty()) {
                return "$cleanTranscript ${taskText.trim()}".trim()
            }

            val audioMatch = AUDIO_TAG_REGEX.find(taskText)
            if (audioMatch != null) {
                val before = taskText.substring(0, audioMatch.range.first).trimEnd()
                val after = taskText.substring(audioMatch.range.first).trimStart()
                return if (before.isEmpty()) {
                    "$cleanTranscript $after".trim()
                } else {
                    "$before - $cleanTranscript $after".trim()
                }
            }

            return "${taskText.trim()} - $cleanTranscript".trim()
        }

        /**
         * Trims silent regions while retaining brief natural speech padding (120 ms) around active frames.
         */
        fun trimSilences(
            samples: FloatArray,
            sampleRate: Int = TARGET_SAMPLE_RATE,
            rmsThreshold: Float = 0.012f
        ): FloatArray {
            if (samples.isEmpty()) return samples
            val frameSize = max(160, sampleRate / 50) // 20 ms
            val totalFrames = (samples.size + frameSize - 1) / frameSize
            if (totalFrames == 0) return samples

            val voiced = BooleanArray(totalFrames)
            var peakRms = 0f
            val frameRms = FloatArray(totalFrames)
            for (f in 0 until totalFrames) {
                val start = f * frameSize
                val end = min(samples.size, start + frameSize)
                var sumSq = 0.0
                for (i in start until end) {
                    val v = samples[i]
                    sumSq += (v * v)
                }
                val rms = sqrt(sumSq / (end - start).coerceAtLeast(1)).toFloat()
                frameRms[f] = rms
                if (rms > peakRms) peakRms = rms
            }

            if (peakRms <= 0f) return samples
            val adaptiveThreshold = min(rmsThreshold, max(0.003f, peakRms * 0.12f))
            for (f in 0 until totalFrames) {
                voiced[f] = frameRms[f] >= adaptiveThreshold
            }

            // Dilate voiced mask by 6 frames (~120 ms) on each side
            val padFrames = 6
            val keep = BooleanArray(totalFrames)
            for (f in 0 until totalFrames) {
                if (voiced[f]) {
                    val from = max(0, f - padFrames)
                    val to = min(totalFrames - 1, f + padFrames)
                    for (k in from..to) {
                        keep[k] = true
                    }
                }
            }

            val keptCount = keep.count { it }
            if (keptCount == 0 || keptCount == totalFrames) {
                return samples
            }

            val out = FloatArray(keptCount * frameSize)
            var writeIdx = 0
            for (f in 0 until totalFrames) {
                if (keep[f]) {
                    val start = f * frameSize
                    val end = min(samples.size, start + frameSize)
                    val len = end - start
                    System.arraycopy(samples, start, out, writeIdx, len)
                    writeIdx += len
                }
            }
            return out.copyOf(writeIdx)
        }

        /**
         * Splits PCM audio into chunks of [segmentMinutes] minutes, choosing the quietest boundary near target.
         */
        fun splitIntoSegments(
            samples: FloatArray,
            sampleRate: Int = TARGET_SAMPLE_RATE,
            segmentMinutes: Int
        ): List<FloatArray> {
            if (samples.isEmpty() || segmentMinutes <= 0) {
                return if (samples.isEmpty()) emptyList() else listOf(samples)
            }
            val chunkSamples = segmentMinutes.toLong() * 60L * sampleRate.toLong()
            if (samples.size <= chunkSamples) return listOf(samples)

            val segments = mutableListOf<FloatArray>()
            var offset = 0
            val searchWindow = (sampleRate * 5).coerceAtMost(chunkSamples.toInt() / 4)

            while (offset < samples.size) {
                val targetEnd = (offset + chunkSamples.toInt()).coerceAtMost(samples.size)
                if (targetEnd >= samples.size) {
                    segments.add(samples.copyOfRange(offset, samples.size))
                    break
                }
                val bestCut = findQuietestCut(samples, targetEnd, searchWindow, offset + 1, samples.size - 1)
                segments.add(samples.copyOfRange(offset, bestCut))
                offset = bestCut
            }
            return segments
        }

        private fun findQuietestCut(
            samples: FloatArray,
            targetIdx: Int,
            windowRadius: Int,
            minIdx: Int,
            maxIdx: Int
        ): Int {
            val start = max(minIdx, targetIdx - windowRadius)
            val end = min(maxIdx, targetIdx + windowRadius)
            if (start >= end) return targetIdx
            val step = 160
            var bestIdx = targetIdx
            var bestEnergy = Float.MAX_VALUE
            var i = start
            while (i + step <= end) {
                var energy = 0f
                for (j in i until i + step) {
                    energy += samples[j] * samples[j]
                }
                if (energy < bestEnergy) {
                    bestEnergy = energy
                    bestIdx = i + step / 2
                }
                i += step
            }
            return bestIdx
        }

        fun encodeWavBytes(samples: FloatArray, sampleRate: Int = TARGET_SAMPLE_RATE): ByteArray {
            val pcmByteCount = samples.size * 2
            val out = ByteArrayOutputStream(44 + pcmByteCount)
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + pcmByteCount)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM chunk size
                putShort(1.toShort()) // Audio format = PCM
                putShort(1.toShort()) // Mono
                putInt(sampleRate)
                putInt(sampleRate * 2) // Byte rate
                putShort(2.toShort()) // Block align
                putShort(16.toShort()) // Bits per sample
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(pcmByteCount)
            }
            out.write(header.array())
            val sampleBuf = ByteBuffer.allocate(pcmByteCount).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                val clamped = (s * 32767f).coerceIn(-32768f, 32767f).toInt().toShort()
                sampleBuf.putShort(clamped)
            }
            out.write(sampleBuf.array())
            return out.toByteArray()
        }

        fun isValidGgmlWhisperHeader(file: File): Boolean {
            if (!file.exists() || file.length() < 16L) return false
            return runCatching {
                file.inputStream().use { input ->
                    val magic = ByteArray(4)
                    if (input.read(magic) < 4) return@use false
                    val text = String(magic, Charsets.US_ASCII)
                    text == "lmgg" || text == "ggmf" || text == "ggjt" || text == "ggla" ||
                        text == "GGML" || text == "ggml" || text == "GGUF"
                }
            }.getOrDefault(false)
        }

        fun resolveOnnxModelFiles(modelDir: File, modelName: String): ResolvedOnnxModelFiles {
            if (!modelDir.exists() || !modelDir.isDirectory) {
                throw IllegalStateException("Directorio local del modelo ONNX no encontrado ($modelName)")
            }
            val allFiles = modelDir.walkTopDown()
                .filter { it.isFile && it.length() > 0L }
                .sortedBy { it.name.lowercase() }
                .toList()

            val encoderFile = allFiles.find { it.name.equals("encoder-int8.onnx", ignoreCase = true) }
                ?: allFiles.find { SttModelManager.isEncoderFileName(it.name) }
                ?: allFiles.find { it.name.lowercase().contains("encoder") && it.name.lowercase().endsWith(".onnx") }
                ?: throw IllegalStateException("Falta el archivo encoder*.onnx en $modelName")

            val decoderFile = allFiles.find { it.name.equals("decoder-joint-int8.onnx", ignoreCase = true) }
                ?: allFiles.find { SttModelManager.isDecoderFileName(it.name) }
                ?: allFiles.find { it.name.lowercase().contains("decoder") && it.name.lowercase().endsWith(".onnx") }
                ?: throw IllegalStateException("Falta el archivo decoder*.onnx en $modelName")

            val joinerFile = allFiles.find {
                val low = it.name.lowercase()
                low == "joiner-int8.onnx"
            } ?: allFiles.find {
                val low = it.name.lowercase()
                (low.startsWith("joiner") || low.contains("joiner")) && low.endsWith(".onnx")
            }

            val tokensFile = allFiles.find { it.name.equals("tokens.txt", ignoreCase = true) }
                ?: allFiles.find {
                    val low = it.name.lowercase()
                    low == "vocab.txt" || low.endsWith("tokens.txt") || low.endsWith("vocab.txt")
                }
                ?: throw IllegalStateException(
                    "Falta el archivo tokens.txt en la carpeta del modelo ONNX ($modelName)"
                )

            val modelLower = modelName.lowercase()
            val encLower = encoderFile.name.lowercase()
            val decLower = decoderFile.name.lowercase()

            val isWhisperOnnx = joinerFile == null &&
                !decLower.contains("joint") &&
                (modelLower.contains("whisper") || encLower.contains("whisper") || decLower.contains("whisper"))

            val isNemoTransducer = !isWhisperOnnx && joinerFile == null && (
                decLower.contains("joint") ||
                    modelLower.contains("nemo") ||
                    modelLower.contains("parakeet") ||
                    modelLower.contains("fastconformer")
                )

            val isStreaming = !isWhisperOnnx && (
                modelLower.contains("streaming") ||
                    modelLower.contains("online") ||
                    encLower.contains("chunk")
                )

            return ResolvedOnnxModelFiles(
                encoderFile = encoderFile,
                decoderFile = decoderFile,
                joinerFile = joinerFile,
                tokensFile = tokensFile,
                isWhisperOnnx = isWhisperOnnx,
                isNemoTransducer = isNemoTransducer,
                isStreaming = isStreaming
            )
        }
    }

    /**
     * Transcribes an audio attachment 100% locally on-device using the selected [SttModelInfo]
     * (.bin Whisper GGML or local ONNX model), without sending audio to any external transcription server.
     */
    suspend fun transcribeAudio(
        audioRef: String,
        model: SttModelInfo,
        prefs: TranscriptionPreferences,
        webDavConfig: WebDavConfig
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            TranscriptionEventBus.publishProgress(
                TranscriptionProgress(
                    audioRef = audioRef,
                    statusMessage = "Preparando audio para transcribir…",
                    percent = 5
                )
            )

            val resolvedModel = resolveLocalModel(model)

            var audioFile = VoiceAudioStorage.resolveAudioFile(context, audioRef)
            if (!audioFile.exists() || audioFile.length() <= 0L) {
                if (webDavConfig.serverUrl.isNotBlank()) {
                    TranscriptionEventBus.publishProgress(
                        TranscriptionProgress(
                            audioRef = audioRef,
                            statusMessage = "Descargando audio desde WebDAV…",
                            percent = 12
                        )
                    )
                    val remoteUrl = WebDavClient.resolveAudioFileUrl(webDavConfig.serverUrl, audioRef)
                    val downloadRes = webDavClient.getFile(remoteUrl, audioFile, webDavConfig)
                    if (downloadRes.isFailure) {
                        val errMsg = "No se encontró el archivo de audio local ni en WebDAV"
                        publishFailure(audioRef, errMsg)
                        return@withContext Result.failure(IOException(errMsg))
                    }
                    audioFile = downloadRes.getOrThrow()
                } else {
                    val errMsg = "No se encontró el archivo de audio local"
                    publishFailure(audioRef, errMsg)
                    return@withContext Result.failure(IOException(errMsg))
                }
            }

            TranscriptionEventBus.publishProgress(
                TranscriptionProgress(
                    audioRef = audioRef,
                    statusMessage = "Decodificando audio a 16 kHz…",
                    percent = 22
                )
            )
            var pcmSamples = decodeAudioTo16kMono(audioFile)
            if (pcmSamples.isEmpty()) {
                val errMsg = "No se pudo decodificar la pista de audio"
                publishFailure(audioRef, errMsg)
                return@withContext Result.failure(IOException(errMsg))
            }

            if (prefs.trimSilences) {
                TranscriptionEventBus.publishProgress(
                    TranscriptionProgress(
                        audioRef = audioRef,
                        statusMessage = "Recortando silencios…",
                        percent = 32
                    )
                )
                pcmSamples = trimSilences(pcmSamples, TARGET_SAMPLE_RATE)
            }

            val segments = splitIntoSegments(
                samples = pcmSamples,
                sampleRate = TARGET_SAMPLE_RATE,
                segmentMinutes = prefs.segmentMinutes
            )

            val transcriptParts = when (resolvedModel.type) {
                SttModelType.WHISPER_BIN -> transcribeWithLocalWhisper(
                    audioRef = audioRef,
                    segments = segments,
                    model = resolvedModel,
                    prefs = prefs
                )
                SttModelType.ONNX_TRANSDUCER -> transcribeWithLocalOnnx(
                    audioRef = audioRef,
                    segments = segments,
                    model = resolvedModel,
                    prefs = prefs
                )
            }

            val finalTranscript = transcriptParts.joinToString("\n\n").trim()
            if (finalTranscript.isBlank()) {
                val errMsg = "El modelo local no detectó texto hablado en este audio"
                publishFailure(audioRef, errMsg)
                return@withContext Result.failure(IllegalStateException(errMsg))
            }

            val outTxt = resolveTranscriptFile(audioFile)
            outTxt.writeText(finalTranscript, Charsets.UTF_8)

            TranscriptionEventBus.publishProgress(
                TranscriptionProgress(
                    audioRef = audioRef,
                    statusMessage = "Transcripción completada",
                    percent = 100,
                    isRunning = false,
                    isFinished = true,
                    transcriptText = finalTranscript,
                    transcriptFile = outTxt
                )
            )
            Result.success(outTxt)
        } catch (e: Exception) {
            val errMsg = e.message ?: "Error durante la transcripción local"
            publishFailure(audioRef, errMsg)
            Result.failure(e)
        }
    }

    private fun resolveLocalModel(model: SttModelInfo): SttModelInfo {
        if (!model.localPath.isNullOrBlank()) return model
        return modelManager.resolveModelById(model.id)
            ?: throw IllegalStateException("El modelo local ${model.name} no está descargado en el dispositivo")
    }

    private fun publishFailure(audioRef: String, errMsg: String) {
        TranscriptionEventBus.publishProgress(
            TranscriptionProgress(
                audioRef = audioRef,
                statusMessage = errMsg,
                isRunning = false,
                isFinished = true,
                error = errMsg
            )
        )
    }

    private suspend fun transcribeWithLocalWhisper(
        audioRef: String,
        segments: List<FloatArray>,
        model: SttModelInfo,
        prefs: TranscriptionPreferences
    ): List<String> {
        val modelFile = model.localPath?.let { File(it) }
            ?: throw IllegalStateException("No se encontró el archivo local del modelo Whisper (${model.name})")
        if (!modelFile.exists() || modelFile.length() < 1024L || !isValidGgmlWhisperHeader(modelFile)) {
            throw IllegalStateException("El archivo ${model.name} no es un modelo Whisper .bin válido")
        }

        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val threads = if (prefs.fastMode) cores else min(2, cores).coerceAtLeast(1)
        val lang = prefs.languageCode.trim().lowercase().ifBlank { "auto" }
        val config = WhisperConfig(
            language = lang,
            translate = false,
            threads = threads,
            maxSegmentLength = 0,
            printTimestamps = false
        )

        TranscriptionEventBus.publishProgress(
            TranscriptionProgress(
                audioRef = audioRef,
                statusMessage = "Cargando modelo local ${model.name}…",
                percent = 35
            )
        )

        val whisperModel = try {
            Whisper.loadModel(context, modelFile.absolutePath)
        } catch (e: UnsatisfiedLinkError) {
            throw IllegalStateException(
                "El motor nativo Whisper (.bin) no es compatible con la arquitectura de este dispositivo; prueba con un modelo ONNX.",
                e
            )
        }

        val transcriptParts = mutableListOf<String>()
        try {
            segments.forEachIndexed { idx, segmentSamples ->
                val basePct = 38 + ((idx * 55) / segments.size.coerceAtLeast(1))
                TranscriptionEventBus.publishProgress(
                    TranscriptionProgress(
                        audioRef = audioRef,
                        statusMessage = if (segments.size > 1) {
                            "Transcribiendo segmento ${idx + 1}/${segments.size} con ${model.name}…"
                        } else {
                            "Transcribiendo localmente con ${model.name}…"
                        },
                        percent = basePct
                    )
                )

                val tempWav = File.createTempFile("wdtask_whisper_seg_", ".wav", context.cacheDir)
                try {
                    tempWav.writeBytes(encodeWavBytes(segmentSamples, TARGET_SAMPLE_RATE))
                    val result = Whisper.transcribe(whisperModel, tempWav.absolutePath, config)
                    val segmentText = result.text.trim().ifBlank {
                        result.segments.joinToString(" ") { it.text.trim() }.trim()
                    }
                    appendSegmentText(transcriptParts, segmentText, idx, segments.size, prefs.segmentMinutes)
                } finally {
                    runCatching { tempWav.delete() }
                }
            }
        } finally {
            runCatching { Whisper.releaseModel(whisperModel) }
        }
        return transcriptParts
    }

    private fun transcribeWithLocalOnnx(
        audioRef: String,
        segments: List<FloatArray>,
        model: SttModelInfo,
        prefs: TranscriptionPreferences
    ): List<String> {
        val modelDir = model.localPath?.let { File(it) }
            ?: throw IllegalStateException("Directorio del modelo ONNX no encontrado")
        val resolved = resolveOnnxModelFiles(modelDir, model.name)

        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val threads = if (prefs.fastMode) cores else min(2, cores).coerceAtLeast(1)
        val featConfig = FeatureConfig(sampleRate = TARGET_SAMPLE_RATE, featureDim = 80, dither = 0.0f)

        TranscriptionEventBus.publishProgress(
            TranscriptionProgress(
                audioRef = audioRef,
                statusMessage = "Cargando modelo ONNX ${model.name}…",
                percent = 35
            )
        )

        val transcriptParts = mutableListOf<String>()
        if (resolved.isStreaming) {
            val recognizer = try {
                OnlineRecognizer(
                    config = OnlineRecognizerConfig(
                        featConfig = featConfig,
                        modelConfig = OnlineModelConfig(
                            transducer = OnlineTransducerModelConfig(
                                encoder = resolved.encoderFile.absolutePath,
                                decoder = resolved.decoderFile.absolutePath,
                                joiner = resolved.joinerFile?.absolutePath.orEmpty()
                            ),
                            tokens = resolved.tokensFile.absolutePath,
                            numThreads = threads,
                            debug = false,
                            provider = "cpu",
                            modelType = if (resolved.isNemoTransducer) "nemo_transducer" else ""
                        ),
                        decodingMethod = "greedy_search"
                    )
                )
            } catch (e: UnsatisfiedLinkError) {
                throw IllegalStateException("No se pudo cargar la librería nativa ONNX en este dispositivo", e)
            }

            try {
                segments.forEachIndexed { idx, segmentSamples ->
                    publishSegmentProgress(audioRef, model.name, idx, segments.size)
                    val stream = recognizer.createStream()
                    try {
                        stream.acceptWaveform(segmentSamples, TARGET_SAMPLE_RATE)
                        // Flush final acoustic frames with 0.4s trailing silence
                        stream.acceptWaveform(FloatArray((TARGET_SAMPLE_RATE * 2) / 5), TARGET_SAMPLE_RATE)
                        stream.inputFinished()
                        while (recognizer.isReady(stream)) {
                            recognizer.decode(stream)
                        }
                        val text = recognizer.getResult(stream).text.trim()
                        appendSegmentText(transcriptParts, text, idx, segments.size, prefs.segmentMinutes)
                    } finally {
                        stream.release()
                    }
                }
            } finally {
                recognizer.release()
            }
        } else {
            val offlineModelConfig = if (resolved.isWhisperOnnx) {
                val whisperLang = prefs.languageCode.trim().lowercase().let {
                    if (it == "auto" || it.isBlank()) "" else it
                }
                OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = resolved.encoderFile.absolutePath,
                        decoder = resolved.decoderFile.absolutePath,
                        language = whisperLang,
                        task = "transcribe"
                    ),
                    tokens = resolved.tokensFile.absolutePath,
                    numThreads = threads,
                    debug = false,
                    provider = "cpu"
                )
            } else {
                OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = resolved.encoderFile.absolutePath,
                        decoder = resolved.decoderFile.absolutePath,
                        joiner = resolved.joinerFile?.absolutePath.orEmpty()
                    ),
                    tokens = resolved.tokensFile.absolutePath,
                    numThreads = threads,
                    debug = false,
                    provider = "cpu",
                    modelType = if (resolved.isNemoTransducer) "nemo_transducer" else ""
                )
            }

            val recognizer = try {
                OfflineRecognizer(
                    config = OfflineRecognizerConfig(
                        featConfig = featConfig,
                        modelConfig = offlineModelConfig,
                        decodingMethod = "greedy_search"
                    )
                )
            } catch (e: UnsatisfiedLinkError) {
                throw IllegalStateException("No se pudo cargar la librería nativa ONNX en este dispositivo", e)
            }

            try {
                segments.forEachIndexed { idx, segmentSamples ->
                    publishSegmentProgress(audioRef, model.name, idx, segments.size)
                    val stream = recognizer.createStream()
                    try {
                        stream.acceptWaveform(segmentSamples, TARGET_SAMPLE_RATE)
                        recognizer.decode(stream)
                        val text = recognizer.getResult(stream).text.trim()
                        appendSegmentText(transcriptParts, text, idx, segments.size, prefs.segmentMinutes)
                    } finally {
                        stream.release()
                    }
                }
            } finally {
                recognizer.release()
            }
        }

        return transcriptParts
    }

    private fun publishSegmentProgress(audioRef: String, modelName: String, idx: Int, total: Int) {
        val basePct = 38 + ((idx * 55) / total.coerceAtLeast(1))
        TranscriptionEventBus.publishProgress(
            TranscriptionProgress(
                audioRef = audioRef,
                statusMessage = if (total > 1) {
                    "Transcribiendo segmento ${idx + 1}/$total con $modelName…"
                } else {
                    "Transcribiendo localmente con $modelName…"
                },
                percent = basePct
            )
        )
    }

    private fun appendSegmentText(
        transcriptParts: MutableList<String>,
        segmentText: String,
        idx: Int,
        totalSegments: Int,
        segmentMinutes: Int
    ) {
        if (segmentText.isNotBlank()) {
            if (totalSegments > 1 && segmentMinutes > 0) {
                val startMin = idx * segmentMinutes
                transcriptParts.add("[${startMin.toString().padStart(2, '0')}:00] $segmentText")
            } else {
                transcriptParts.add(segmentText)
            }
        }
    }

    private fun decodeAudioTo16kMono(file: File): FloatArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return FloatArray(0)

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return FloatArray(0)
            var inputSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else TARGET_SAMPLE_RATE
            var channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val monoSamples = mutableListOf<Float>()
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            val timeoutUs = 10_000L

            while (!sawOutputEos) {
                if (!sawInputEos) {
                    val inIndex = codec.dequeueInputBuffer(timeoutUs)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            inputSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIndex)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val shorts = ShortArray(shortBuf.remaining())
                            shortBuf.get(shorts)
                            val ch = channelCount.coerceAtLeast(1)
                            var idx = 0
                            while (idx + ch - 1 < shorts.size) {
                                var sum = 0f
                                for (c in 0 until ch) {
                                    sum += shorts[idx + c] / 32768f
                                }
                                monoSamples.add(sum / ch)
                                idx += ch
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            }

            val rawFloat = monoSamples.toFloatArray()
            return if (inputSampleRate == TARGET_SAMPLE_RATE || rawFloat.isEmpty()) {
                rawFloat
            } else {
                resampleLinear(rawFloat, inputSampleRate, TARGET_SAMPLE_RATE)
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (srcRate == dstRate || input.isEmpty()) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, input.lastIndex)
            val i1 = (i0 + 1).coerceIn(0, input.lastIndex)
            val frac = (pos - i0).toFloat()
            out[i] = input[i0] * (1f - frac) + input[i1] * frac
        }
        return out
    }
}
