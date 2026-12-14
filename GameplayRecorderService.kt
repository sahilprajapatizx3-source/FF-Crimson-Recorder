package com.ffrecorder.crimson.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.ffrecorder.crimson.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecordingConfig(
    val width: Int = 720,
    val height: Int = 1280,
    val fps: Int = 60,
    val bitrateMbps: Int = 6,
    val recordMic: Boolean = true
)

class GameplayRecorderService : Service() {

    companion object {
        const val ACTION_START = "ACTION_START_RECORDING"
        const val ACTION_PAUSE_RESUME = "ACTION_PAUSE_RESUME"
        const val ACTION_STOP = "ACTION_STOP_RECORDING"
        const val ACTION_MARK_HIGHLIGHT = "ACTION_MARK_HIGHLIGHT"

        const val EXTRA_RESULT_CODE = "EXTRA_RESULT_CODE"
        const val EXTRA_DATA_INTENT = "EXTRA_DATA_INTENT"
        const val EXTRA_WIDTH = "EXTRA_WIDTH"
        const val EXTRA_HEIGHT = "EXTRA_HEIGHT"
        const val EXTRA_FPS = "EXTRA_FPS"
        const val EXTRA_BITRATE_MBPS = "EXTRA_BITRATE_MBPS"
        const val EXTRA_MIC = "EXTRA_MIC"

        private const val CHANNEL_ID = "ff_crimson_recorder_channel"
        private const val NOTIFICATION_ID = 1001

        private val _isRecording = MutableStateFlow(false)
        val isRecording = _isRecording.asStateFlow()

        private val _isPaused = MutableStateFlow(false)
        val isPaused = _isPaused.asStateFlow()

        private val _highlightTimestamps = MutableStateFlow<List<String>>(emptyList())
        val highlightTimestamps = _highlightTimestamps.asStateFlow()
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null
    private var startTimeMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopAndSaveRecording()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val dataIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_DATA_INTENT)
                }

                if (resultCode == Activity.RESULT_OK && dataIntent != null) {
                    val config = RecordingConfig(
                        width = intent.getIntExtra(EXTRA_WIDTH, 720),
                        height = intent.getIntExtra(EXTRA_HEIGHT, 1280),
                        fps = intent.getIntExtra(EXTRA_FPS, 60),
                        bitrateMbps = intent.getIntExtra(EXTRA_BITRATE_MBPS, 6),
                        recordMic = intent.getBooleanExtra(EXTRA_MIC, true)
                    )
                    startForegroundWithType()
                    startRecording(resultCode, dataIntent, config)
                } else {
                    stopSelf()
                }
            }

            ACTION_PAUSE_RESUME -> {
                togglePauseResume()
            }

            ACTION_MARK_HIGHLIGHT -> {
                if (_isRecording.value) {
                    val elapsedSec = (SystemClock.elapsedRealtime() - startTimeMs) / 1000
                    val stamp = String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                    _highlightTimestamps.value = _highlightTimestamps.value + stamp
                }
            }

            ACTION_STOP -> {
                stopAndSaveRecording()
            }
        }
        return START_NOT_STICKY
    }

    private fun togglePauseResume() {
        if (!_isRecording.value || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        try {
            if (_isPaused.value) {
                mediaRecorder?.resume()
                _isPaused.value = false
            } else {
                mediaRecorder?.pause()
                _isPaused.value = true
            }
        } catch (_: Exception) {
        }
    }

    private fun startForegroundWithType() {
        createNotificationChannel()
        val notification = buildNotification("Zero-Heat Engine Active • Recording")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startRecording(resultCode: Int, dataIntent: Intent, config: RecordingConfig) {
        try {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = projectionManager.getMediaProjection(resultCode, dataIntent)?.apply {
                registerCallback(projectionCallback, null)
            }

            val pfd = createMediaStoreOutput() ?: throw IllegalStateException("MediaStore file failed")
            outputPfd = pfd

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            recorder.apply {
                if (config.recordMic) {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                }
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(pfd.fileDescriptor)

                // Hardware H.264 with thermal-safe bitrate & 1-second I-frame interval for fast seeking
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setVideoSize(config.width, config.height)
                setVideoFrameRate(config.fps)
                setVideoEncodingBitRate(config.bitrateMbps * 1_000_000)

                if (config.recordMic) {
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioEncodingBitRate(96_000) // 96kbps saves battery/heat while keeping voice crisp
                    setAudioSamplingRate(44_100)
                }

                // Auto-stop safety at 3.8 GB so file never corrupts
                setMaxFileSize(3_800_000_000L)
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) {
                        stopAndSaveRecording()
                    }
                }
                prepare()
            }

            val densityDpi = resources.displayMetrics.densityDpi
            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "FFCrimsonDisplay",
                config.width,
                config.height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                null
            )

            recorder.start()
            mediaRecorder = recorder
            startTimeMs = SystemClock.elapsedRealtime()
            _highlightTimestamps.value = emptyList()
            _isPaused.value = false
            _isRecording.value = true

        } catch (e: Exception) {
            e.printStackTrace()
            stopAndSaveRecording()
        }
    }

    private fun createMediaStoreOutput(): ParcelFileDescriptor? {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "FF_Crimson_$timestamp.mp4"

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/FFCrimsonRecorder")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        outputUri = uri
        return contentResolver.openFileDescriptor(uri, "w")
    }

    private fun stopAndSaveRecording() {
        if (!_isRecording.value && mediaRecorder == null) {
            stopSelf()
            return
        }
        _isRecording.value = false
        _isPaused.value = false

        try {
            mediaRecorder?.stop()
        } catch (_: Exception) {
        } finally {
            mediaRecorder?.reset()
            mediaRecorder?.release()
            mediaRecorder = null
        }

        virtualDisplay?.release()
        virtualDisplay = null

        mediaProjection?.unregisterCallback(projectionCallback)
        mediaProjection?.stop()
        mediaProjection = null

        try {
            outputPfd?.close()
        } catch (_: Exception) {
        }
        outputPfd = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            outputUri?.let { uri ->
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                contentResolver.update(uri, values, null, null)
            }
        }
        outputUri = null

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FF Crimson Screen Recorder",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, GameplayRecorderService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FF Crimson Pro")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_media_pause, "STOP", stopIntent)
            .setOngoing(true)
            .build()
    }
}
