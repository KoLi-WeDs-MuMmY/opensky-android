package com.opensky.android.voice

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Binder
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VoiceForegroundService : Service() {

    private val binder = LocalBinder()
    private var audioRecord: AudioRecord? = null
    private var isRecording = false
    private var recordingJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    var onPartialResult: ((String) -> Unit)? = null
    var onFinalResult: ((String) -> Unit)? = null

    inner class LocalBinder : Binder() {
        fun getService(): VoiceForegroundService = this@VoiceForegroundService
    }

    override fun onBind(intent: Intent): IBinder {
        return binder
    }

    override fun onUnbind(intent: Intent): Boolean {
        stopRecording()
        return true
    }

    fun startListening() {
        if (isRecording) return
        isRecording = true
        recordingJob = scope.launch {
            try {
                withContext(Dispatchers.Default) {
                    runAudioCapture()
                }
            } catch (e: Exception) {
                Log.e("VoiceForegroundService", "Audio capture error", e)
            } finally {
                isRecording = false
            }
        }
    }

    fun stopRecording() {
        isRecording = false
        recordingJob?.cancel()
        recordingJob = null
        audioRecord?.release()
        audioRecord = null
    }

    private fun runAudioCapture() {
        val sampleRate = 16000
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            bufferSize
        )

        audioRecord?.startRecording()
        val buffer = ShortArray(bufferSize / 2)

        while (isRecording) {
            val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
            if (read > 0) {
                // Simple voice activity detection - check if there's significant audio
                var sum = 0L
                for (i in 0 until read) {
                    sum += buffer[i].toLong() * buffer[i].toLong()
                }
                val rms = Math.sqrt((sum / read).toDouble()).toInt()
                if (rms > 1000) {
                    // Voice detected - in a real implementation, send to STT
                    // For now, just log
                }
            }
        }

        audioRecord?.stop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopRecording()
        super.onDestroy()
    }
}
