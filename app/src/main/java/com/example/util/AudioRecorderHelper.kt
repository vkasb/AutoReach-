package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AudioRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentRecordingFile: File? = null
    private var player: MediaPlayer? = null

    fun startRecording(): Result<File> {
        return try {
            stopPlayback()
            val dir = File(context.filesDir, "voice_recordings").apply { if (!exists()) mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val outputFile = File(dir, "Voice_$stamp.m4a")
            currentRecordingFile = outputFile

            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(128000)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            Result.success(outputFile)
        } catch (e: Exception) {
            recorder?.release()
            recorder = null
            currentRecordingFile?.delete()
            currentRecordingFile = null
            Result.failure(e)
        }
    }

    fun stopRecording(): File? {
        val file = currentRecordingFile
        try {
            recorder?.apply {
                stop()
                release()
            }
        } catch (_: Exception) {
            file?.delete()
            recorder = null
            currentRecordingFile = null
            return null
        }
        recorder = null
        currentRecordingFile = null
        return if (file != null && file.exists() && file.length() > 0L) file else null
    }

    fun cancelRecording() {
        try {
            recorder?.apply {
                stop()
                release()
            }
        } catch (_: Exception) {
        }
        recorder = null
        currentRecordingFile?.delete()
        currentRecordingFile = null
    }

    fun playFile(filePath: String, onCompleted: () -> Unit, onError: (String) -> Unit) {
        stopPlayback()
        try {
            val file = File(filePath)
            if (!file.exists()) {
                onError("Audio file no longer exists")
                return
            }
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    onCompleted()
                }
                setOnErrorListener { _, what, extra ->
                    stopPlayback()
                    onError("Playback error ($what/$extra)")
                    true
                }
                prepare()
                start()
            }
            player = mp
        } catch (e: Exception) {
            stopPlayback()
            onError(e.message ?: "Unable to play audio")
        }
    }

    fun stopPlayback() {
        try {
            player?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (_: Exception) {
        }
        player = null
    }

    fun getAudioDurationMs(filePath: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun importAudioUri(uri: Uri): Result<Pair<String, File>> = withContext(Dispatchers.IO) {
        try {
            val displayName = queryDisplayName(uri) ?: "Imported_${System.currentTimeMillis()}.m4a"
            val safeName = "${System.currentTimeMillis()}_${displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
            val dir = File(context.filesDir, "voice_recordings").apply { if (!exists()) mkdirs() }
            val destFile = File(dir, safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Cannot read selected audio file"))
            Result.success(displayName to destFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format(Locale.getDefault(), "%02d:%02d", min, sec)
    }
}
