package com.touchx.fg2.monitor

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat

/** Measures how often the mirrored screen updates, not a game's internal render rate. */
class FpsMonitorService : Service() {
    companion object {
        const val ACTION_STOP = "com.touchx.fg2.STOP"
        private const val CHANNEL = "fg2_monitor"
        private const val NOTIFICATION_ID = 1
        var running by mutableStateOf(false)
            private set
        var fps by mutableFloatStateOf(0f)
            private set
        var frameMs by mutableFloatStateOf(0f)
            private set
        var jitterMs by mutableFloatStateOf(0f)
            private set
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var overlay: TextView? = null
    private val tracker = FrameTimeTracker()
    private var lastFrameTime = 0L
    private val handler = Handler(Looper.getMainLooper())

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() { stopSelf() }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (System.nanoTime() - lastFrameTime > 1_000_000_000L) tracker.reset()
            fps = tracker.getFps()
            frameMs = tracker.getFrameTimeMs()
            jitterMs = tracker.getJitterMs()
            val text = "%.0f FPS  %.1f ms".format(fps, frameMs)
            overlay?.let { if (it.text.toString() != text) it.text = text }
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(text))
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        if (running) return START_NOT_STICKY
        // Activity.RESULT_OK is -1, so the default must be something else
        val resultCode = intent.getIntExtra("resultCode", Activity.RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val resultData = intent.getParcelableExtra<Intent>("resultData")
        if (resultCode != Activity.RESULT_OK || resultData == null) {
            stopSelf(); return START_NOT_STICKY
        }
        startForegroundNotification()
        startMonitoring(resultCode, resultData)
        return START_NOT_STICKY
    }

    private fun buildNotification(text: String): Notification {
        val stop = PendingIntent.getService(this, 0,
            Intent(this, FpsMonitorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("Touch X FG2")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stop)
            .build()
    }

    private fun startForegroundNotification() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "FPS Monitor", NotificationManager.IMPORTANCE_LOW))
        startForeground(NOTIFICATION_ID, buildNotification("Starting..."),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    private fun startMonitoring(resultCode: Int, resultData: Intent) {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = manager.getMediaProjection(resultCode, resultData)
        if (projection == null) { stopSelf(); return }
        mediaProjection = projection
        projection.registerCallback(projectionCallback, handler)
        val reader = ImageReader.newInstance(64, 64, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        reader.setOnImageAvailableListener({ r ->
            r.acquireLatestImage()?.let { image ->
                val now = System.nanoTime()
                if (now - lastFrameTime > 1_000_000_000L) tracker.reset()
                tracker.recordFrame(now)
                lastFrameTime = now
                image.close()
            }
        }, handler)
        virtualDisplay = projection.createVirtualDisplay(
            "FG2Monitor", 64, 64, resources.displayMetrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, null)
        running = true
        showOverlay()
        handler.postDelayed(ticker, 1000)
    }

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) return
        val view = TextView(this).apply {
            setTextColor(Color.CYAN)
            setBackgroundColor(Color.BLACK)
            setPadding(16, 8, 16, 8)
            text = "-- FPS"
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = 0.8f // Android 12+ blocks touches under more opaque overlays
        }
        getSystemService(WindowManager::class.java).addView(view, params)
        overlay = view
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        overlay?.let { getSystemService(WindowManager::class.java).removeView(it) }
        overlay = null
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null
        mediaProjection?.let {
            it.unregisterCallback(projectionCallback)
            it.stop()
        }
        mediaProjection = null
        running = false
        fps = 0f
        frameMs = 0f
        jitterMs = 0f
        super.onDestroy()
    }
}
