package com.example.audio

import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object VoiceAudioStorage {
    const val AUDIOS_SUBDIR = "audio"
    const val LEGACY_AUDIOS_SUBDIR = "audios"
    const val AUDIO_BITRATE_BPS = 16_000
    const val AUDIO_SAMPLE_RATE_HZ = 16_000

    fun getAudiosDir(context: Context): File {
        return File(context.filesDir, AUDIOS_SUBDIR).apply {
            if (!exists()) mkdirs()
        }
    }

    fun createNewAudioFile(context: Context): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return File(getAudiosDir(context), "voz_$stamp.m4a")
    }

    fun resolveAudioFile(context: Context, audioRef: String): File {
        val cleaned = audioRef.trim()
            .removePrefix("$AUDIOS_SUBDIR/")
            .removePrefix("$LEGACY_AUDIOS_SUBDIR/")
            .removePrefix("/")
        val primaryFile = File(getAudiosDir(context), cleaned)
        if (primaryFile.exists() && primaryFile.length() > 0L) {
            return primaryFile
        }
        val legacyFile = File(File(context.filesDir, LEGACY_AUDIOS_SUBDIR), cleaned)
        if (legacyFile.exists() && legacyFile.length() > 0L) {
            return legacyFile
        }
        return primaryFile
    }

    fun toStoredPath(file: File): String = "$AUDIOS_SUBDIR/${file.name}"

    fun listLocalAudioFiles(context: Context): List<File> {
        val byName = linkedMapOf<String, File>()
        val dirs = listOf(
            File(context.filesDir, AUDIOS_SUBDIR),
            File(context.filesDir, LEGACY_AUDIOS_SUBDIR)
        )
        dirs.forEach { dir ->
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()
                    ?.filter { it.isFile && it.length() > 0L }
                    ?.sortedBy { it.lastModified() }
                    ?.forEach { file ->
                        if (!byName.containsKey(file.name)) {
                            byName[file.name] = file
                        }
                    }
            }
        }
        return byName.values.toList()
    }

    fun deleteLocalAudioFile(context: Context, audioRef: String) {
        val cleaned = audioRef.trim()
            .removePrefix("$AUDIOS_SUBDIR/")
            .removePrefix("$LEGACY_AUDIOS_SUBDIR/")
            .removePrefix("/")
            .trim()
        if (cleaned.isEmpty()) return

        val fileName = cleaned.substringAfterLast('/')
        val activeName = GlobalVoiceAudioPlayer.state.value.activeAudioRef
            ?.trim()
            ?.substringAfterLast('/')
        if (activeName != null && activeName == fileName) {
            GlobalVoiceAudioPlayer.stop()
        }

        val primaryFile = File(getAudiosDir(context), cleaned)
        if (primaryFile.exists()) {
            runCatching { primaryFile.delete() }
        }
        val legacyFile = File(File(context.filesDir, LEGACY_AUDIOS_SUBDIR), cleaned)
        if (legacyFile.exists()) {
            runCatching { legacyFile.delete() }
        }
    }

    fun shareAudioFile(context: Context, audioRef: String) {
        val file = resolveAudioFile(context, audioRef)
        if (!file.exists() || file.length() <= 0L) {
            Toast.makeText(context, "El archivo de audio no está disponible en este dispositivo", Toast.LENGTH_SHORT).show()
            return
        }
        shareResolvedAudioFile(context, file)
    }

    private fun shareResolvedAudioFile(context: Context, file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Compartir audio con…").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, "No se pudo compartir el archivo de audio", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun mergeAndShareAudioFiles(context: Context, audioRefs: List<String>) {
        val existingFiles = withContext(Dispatchers.IO) {
            audioRefs
                .map { resolveAudioFile(context, it) }
                .filter { it.exists() && it.length() > 0L }
        }

        if (existingFiles.isEmpty()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    "No hay archivos de audio disponibles en este dispositivo",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }

        if (existingFiles.size == 1) {
            withContext(Dispatchers.Main) {
                shareResolvedAudioFile(context, existingFiles.first())
            }
            return
        }

        val mergedFile = withContext(Dispatchers.IO) {
            mergeM4aFiles(context, existingFiles)
        }

        withContext(Dispatchers.Main) {
            if (mergedFile != null && mergedFile.exists() && mergedFile.length() > 0L) {
                shareResolvedAudioFile(context, mergedFile)
            } else {
                Toast.makeText(
                    context,
                    "No se pudieron combinar los archivos de audio",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun mergeM4aFiles(context: Context, files: List<File>): File? {
        val sharedCacheDir = File(context.cacheDir, "shared_audios").apply {
            if (!exists()) mkdirs()
        }
        // Clean up temporary combined files older than 1 hour
        val cutoff = System.currentTimeMillis() - 3_600_000L
        sharedCacheDir.listFiles()?.forEach { old ->
            if (old.lastModified() < cutoff) {
                runCatching { old.delete() }
            }
        }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(sharedCacheDir, "subtareas_audio_$stamp.m4a")

        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var muxerTrackIndex = -1
        var ptsOffsetUs = 0L

        return try {
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var buffer = ByteBuffer.allocate(256 * 1024)
            val bufferInfo = MediaCodec.BufferInfo()

            for (file in files) {
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(file.absolutePath)
                    var selectedTrack = -1
                    var trackFormat: MediaFormat? = null
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                        if (mime.startsWith("audio/")) {
                            selectedTrack = i
                            trackFormat = fmt
                            break
                        }
                    }
                    if (selectedTrack < 0 || trackFormat == null) continue

                    extractor.selectTrack(selectedTrack)
                    if (!muxerStarted) {
                        muxerTrackIndex = muxer.addTrack(trackFormat)
                        muxer.start()
                        muxerStarted = true
                    }

                    var maxSamplePtsUs = 0L
                    var wroteAnySample = false
                    while (true) {
                        buffer.clear()
                        var sampleSize = extractor.readSampleData(buffer, 0)
                        if (sampleSize < 0) break

                        val sampleTimeUs = extractor.sampleTime
                        if (sampleTimeUs < 0) break

                        // Grow buffer if a frame ever exceeds current capacity
                        if (sampleSize > buffer.capacity()) {
                            buffer = ByteBuffer.allocate(sampleSize * 2)
                            sampleSize = extractor.readSampleData(buffer, 0)
                            if (sampleSize < 0) break
                        }

                        bufferInfo.offset = 0
                        bufferInfo.size = sampleSize
                        bufferInfo.presentationTimeUs = ptsOffsetUs + sampleTimeUs
                        val extFlags = extractor.sampleFlags
                        bufferInfo.flags = if ((extFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }

                        muxer.writeSampleData(muxerTrackIndex, buffer, bufferInfo)
                        wroteAnySample = true
                        if (sampleTimeUs > maxSamplePtsUs) {
                            maxSamplePtsUs = sampleTimeUs
                        }
                        extractor.advance()
                    }

                    if (wroteAnySample) {
                        val durationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                            runCatching { trackFormat.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)
                        } else 0L
                        ptsOffsetUs += maxOf(maxSamplePtsUs + 64_000L, durationUs)
                    }
                } finally {
                    runCatching { extractor.release() }
                }
            }

            if (!muxerStarted) {
                runCatching { outFile.delete() }
                null
            } else {
                outFile
            }
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            null
        } finally {
            if (muxer != null) {
                if (muxerStarted) {
                    runCatching { muxer.stop() }
                }
                runCatching { muxer.release() }
            }
        }
    }
}

class VoiceAudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    fun startRecording(): File? {
        stopAndReleaseInternal(deleteFile = true)
        val file = VoiceAudioStorage.createNewAudioFile(context)
        return runCatching {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(VoiceAudioStorage.AUDIO_SAMPLE_RATE_HZ)
                setAudioEncodingBitRate(VoiceAudioStorage.AUDIO_BITRATE_BPS)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            outputFile = file
            file
        }.onFailure {
            runCatching { file.delete() }
            recorder = null
            outputFile = null
        }.getOrNull()
    }

    fun stopAndSave(): File? {
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        if (mr == null || file == null) return null
        return runCatching {
            mr.stop()
            mr.release()
            if (file.exists() && file.length() > 0L) file else {
                file.delete()
                null
            }
        }.onFailure {
            runCatching { mr.release() }
            runCatching { file.delete() }
        }.getOrNull()
    }

    fun cancelRecording() {
        stopAndReleaseInternal(deleteFile = true)
    }

    private fun stopAndReleaseInternal(deleteFile: Boolean) {
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        if (deleteFile && file != null) {
            runCatching { file.delete() }
        }
    }
}

data class AudioPlaybackState(
    val activeAudioRef: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
)

object GlobalVoiceAudioPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun togglePlayPause(context: Context, audioRef: String) {
        val current = _state.value
        val mp = mediaPlayer

        if (current.activeAudioRef == audioRef && mp != null) {
            if (current.isPlaying) {
                runCatching { mp.pause() }
                _state.value = current.copy(isPlaying = false, positionMs = runCatching { mp.currentPosition }.getOrDefault(current.positionMs))
            } else {
                runCatching { mp.start() }
                _state.value = current.copy(isPlaying = true)
            }
            return
        }

        stop()

        val file = VoiceAudioStorage.resolveAudioFile(context, audioRef)
        if (!file.exists() || file.length() <= 0L) {
            Toast.makeText(context, "El archivo de audio no existe en el dispositivo", Toast.LENGTH_SHORT).show()
            return
        }

        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    stop()
                }
                start()
            }
            mediaPlayer = player
            _state.value = AudioPlaybackState(
                activeAudioRef = audioRef,
                isPlaying = true,
                positionMs = 0,
                durationMs = player.duration.coerceAtLeast(0)
            )
        }.onFailure {
            stop()
            Toast.makeText(context, "No se pudo reproducir el audio", Toast.LENGTH_SHORT).show()
        }
    }

    fun refreshProgress() {
        val mp = mediaPlayer ?: return
        val current = _state.value
        if (current.activeAudioRef != null && current.isPlaying) {
            val pos = runCatching { mp.currentPosition }.getOrDefault(current.positionMs)
            val dur = runCatching { mp.duration }.getOrDefault(current.durationMs)
            _state.value = current.copy(positionMs = pos, durationMs = dur.coerceAtLeast(0))
        }
    }

    fun stop() {
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        _state.value = AudioPlaybackState()
    }
}
