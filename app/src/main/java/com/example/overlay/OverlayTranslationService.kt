package com.example.overlay

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.GeminiTranslationEngine
import com.example.data.LensLingoDatabase
import com.example.data.OverlayStatus
import com.example.data.PreferencesManager
import com.example.data.SupportedLanguages
import com.example.data.TranslationRepository
import com.example.quickaccess.LensLingoShortcutsUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

class OverlayTranslationService : Service() {

    companion object {
        private const val TAG = "OverlayService"
        private const val CHANNEL_ID = "lenslingo_overlay_channel"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.overlay.ACTION_START"
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
        const val ACTION_TRANSLATE_NOW = "com.example.overlay.ACTION_TRANSLATE_NOW"
        const val ACTION_TOGGLE_AUTO = "com.example.overlay.ACTION_TOGGLE_AUTO"
        const val ACTION_APPLY_SETTINGS = "com.example.overlay.ACTION_APPLY_SETTINGS"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun startOverlay(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, OverlayTranslationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, OverlayTranslationService::class.java).apply {
                this.action = action
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isBusyTranslating = AtomicBoolean(false)

    private lateinit var windowManager: WindowManager
    private lateinit var displayManager: DisplayManager
    private lateinit var prefs: PreferencesManager
    private lateinit var repository: TranslationRepository
    private val aiEngine by lazy { GeminiTranslationEngine() }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var projectionCallback: MediaProjection.Callback? = null

    private var overlayView: TranslationOverlayView? = null
    private var bubbleView: FloatingControlBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var screenWidth = 1080
    private var screenHeight = 2400
    private var screenDensity = 420

    private var autoLoopJob: Job? = null
    private var isAutoRealtime = true
    private var isOverlayVisible = true
    private var lastFrameSignature: IntArray? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        displayManager = getSystemService(DisplayManager::class.java)
        prefs = PreferencesManager.getInstance(this)
        repository = TranslationRepository(LensLingoDatabase.getInstance(this).translationDao())
        createNotificationChannel()
        updateScreenDimensions()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (!Settings.canDrawOverlays(this)) {
                    OverlayStateHolder.update {
                        it.copy(
                            status = OverlayStatus.ERROR,
                            isRunning = false,
                            errorMessage = getString(R.string.error_overlay_permission_needed),
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundCompat()

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    OverlayStateHolder.update {
                        it.copy(
                            status = OverlayStatus.ERROR,
                            isRunning = false,
                            errorMessage = getString(R.string.error_projection_denied),
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }

                prefs.refreshFromDisk()
                isAutoRealtime = prefs.settings.value.autoRealtimeEnabled
                isOverlayVisible = true
                setupMediaProjection(resultCode, resultData)
                attachOverlayViews()

                OverlayStateHolder.update {
                    it.copy(
                        status = OverlayStatus.ACTIVE,
                        isRunning = true,
                        isAutoRealtime = isAutoRealtime,
                        isOverlayVisible = true,
                        errorMessage = null,
                    )
                }
                refreshBubbleAndHud()
                updateNotification()
                LensLingoShortcutsUpdater.syncAll(this)

                if (isAutoRealtime) {
                    startAutoRealtimeLoop()
                } else {
                    // Run an initial capture right after user leaves permission dialog
                    serviceScope.launch {
                        delay(700L)
                        captureAndTranslate(forceTranslate = true)
                    }
                }
            }

            ACTION_TRANSLATE_NOW -> {
                serviceScope.launch {
                    captureAndTranslate(forceTranslate = true)
                }
            }

            ACTION_TOGGLE_AUTO -> {
                toggleAutoRealtime()
            }

            ACTION_APPLY_SETTINGS -> {
                prefs.refreshFromDisk()
                applyStyleToOverlay()
                refreshBubbleAndHud()
                if (isAutoRealtime && autoLoopJob?.isActive == true) {
                    startAutoRealtimeLoop()
                }
            }

            ACTION_STOP -> {
                stopOverlayAndSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateScreenDimensions()
        if (mediaProjection != null) {
            recreateImageSurface()
        }
        overlayView?.invalidate()
    }

    override fun onDestroy() {
        autoLoopJob?.cancel()
        detachOverlayViews()
        tearDownProjection()
        serviceScope.cancel()
        OverlayStateHolder.update {
            it.copy(
                status = OverlayStatus.STOPPED,
                isRunning = false,
                isAutoRealtime = false,
            )
        }
        LensLingoShortcutsUpdater.syncAll(this)
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun setupMediaProjection(resultCode: Int, resultData: Intent) {
        tearDownProjection()
        val manager = getSystemService(MediaProjectionManager::class.java)
        val projection = manager.getMediaProjection(resultCode, resultData) ?: run {
            OverlayStateHolder.update {
                it.copy(
                    status = OverlayStatus.ERROR,
                    isRunning = false,
                    errorMessage = "Could not start screen capture session.",
                )
            }
            stopSelf()
            return
        }

        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                mainHandler.post {
                    Log.i(TAG, "MediaProjection stopped by system")
                    stopOverlayAndSelf()
                }
            }
        }
        projection.registerCallback(callback, mainHandler)
        projectionCallback = callback
        mediaProjection = projection
        createVirtualDisplaySurface()
    }

    @SuppressLint("WrongConstant")
    private fun createVirtualDisplaySurface() {
        val projection = mediaProjection ?: return
        imageReader?.close()
        val reader = ImageReader.newInstance(
            screenWidth,
            screenHeight,
            PixelFormat.RGBA_8888,
            2,
        )
        imageReader = reader
        virtualDisplay?.release()
        virtualDisplay = projection.createVirtualDisplay(
            "LensLingoCapture",
            screenWidth,
            screenHeight,
            screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler,
        )
    }

    private fun recreateImageSurface() {
        val vd = virtualDisplay ?: run {
            createVirtualDisplaySurface()
            return
        }
        val oldReader = imageReader
        @SuppressLint("WrongConstant")
        val newReader = ImageReader.newInstance(
            screenWidth,
            screenHeight,
            PixelFormat.RGBA_8888,
            2,
        )
        imageReader = newReader
        vd.resize(screenWidth, screenHeight, screenDensity)
        vd.surface = newReader.surface
        oldReader?.close()
        lastFrameSignature = null
    }

    private fun tearDownProjection() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        projectionCallback?.let { cb ->
            runCatching { mediaProjection?.unregisterCallback(cb) }
        }
        projectionCallback = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    private fun attachOverlayViews() {
        detachOverlayViews()

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val fullParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val tv = TranslationOverlayView(this)
        overlayView = tv
        runCatching { windowManager.addView(tv, fullParams) }
            .onFailure { Log.e(TAG, "Failed to add translation overlay view", it) }

        val bParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - dp(68)
            y = (screenHeight * 0.36f).toInt()
        }
        bubbleParams = bParams

        val bv = FloatingControlBubbleView(
            context = this,
            onTranslateClick = {
                serviceScope.launch { captureAndTranslate(forceTranslate = true) }
            },
            onToggleAutoClick = { toggleAutoRealtime() },
            onToggleVisibilityClick = {
                isOverlayVisible = !isOverlayVisible
                overlayView?.visibility = if (isOverlayVisible) View.VISIBLE else View.INVISIBLE
                OverlayStateHolder.update { it.copy(isOverlayVisible = isOverlayVisible) }
                refreshBubbleAndHud()
            },
            onOpenAppClick = {
                val launch = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(launch)
            },
            onStopClick = { stopOverlayAndSelf() },
            onDragBy = { dx, dy ->
                val p = bubbleParams ?: return@FloatingControlBubbleView
                p.x = (p.x + dx).coerceIn(0, (screenWidth - dp(60)).coerceAtLeast(0))
                p.y = (p.y + dy).coerceIn(dp(24), (screenHeight - dp(80)).coerceAtLeast(dp(24)))
                bubbleView?.let { v -> runCatching { windowManager.updateViewLayout(v, p) } }
            },
            onDragEnd = {
                val p = bubbleParams ?: return@FloatingControlBubbleView
                val snapRight = p.x > screenWidth / 2
                p.x = if (snapRight) (screenWidth - dp(66)).coerceAtLeast(0) else dp(6)
                bubbleView?.let { v -> runCatching { windowManager.updateViewLayout(v, p) } }
            },
        )
        bubbleView = bv
        runCatching { windowManager.addView(bv, bParams) }
            .onFailure { Log.e(TAG, "Failed to add floating bubble view", it) }

        applyStyleToOverlay()
    }

    private fun detachOverlayViews() {
        overlayView?.let { runCatching { windowManager.removeView(it) } }
        overlayView = null
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
        bubbleParams = null
    }

    private fun toggleAutoRealtime() {
        isAutoRealtime = !isAutoRealtime
        prefs.update { it.copy(autoRealtimeEnabled = isAutoRealtime) }
        OverlayStateHolder.update {
            it.copy(
                isAutoRealtime = isAutoRealtime,
                status = if (isAutoRealtime) OverlayStatus.ACTIVE else OverlayStatus.PAUSED,
            )
        }
        if (isAutoRealtime) {
            startAutoRealtimeLoop()
        } else {
            autoLoopJob?.cancel()
            autoLoopJob = null
        }
        refreshBubbleAndHud()
        updateNotification()
        LensLingoShortcutsUpdater.syncAll(this)
    }

    private fun startAutoRealtimeLoop() {
        autoLoopJob?.cancel()
        autoLoopJob = serviceScope.launch {
            delay(650L)
            while (isActive && isAutoRealtime) {
                captureAndTranslate(forceTranslate = false)
                val waitMs = (prefs.settings.value.realtimeIntervalSeconds * 1000f).toLong()
                    .coerceIn(2000L, 8000L)
                delay(waitMs)
            }
        }
    }

    private suspend fun captureAndTranslate(forceTranslate: Boolean) {
        if (!isBusyTranslating.compareAndSet(false, true)) return
        try {
            val prevOverlayVis = overlayView?.visibility ?: View.VISIBLE
            val prevBubbleVis = bubbleView?.visibility ?: View.VISIBLE

            // Briefly hide overlay layers so Gemini translates only the underlying screen content
            overlayView?.visibility = View.INVISIBLE
            bubbleView?.visibility = View.INVISIBLE
            delay(150L)

            val bitmap = withContext(Dispatchers.Default) { acquireLatestBitmap() }

            overlayView?.visibility = if (isOverlayVisible) prevOverlayVis else View.INVISIBLE
            bubbleView?.visibility = prevBubbleVis

            if (bitmap == null) {
                if (forceTranslate) {
                    OverlayStateHolder.update {
                        it.copy(errorMessage = "Waiting for screen frame… Try again.")
                    }
                }
                return
            }

            // Skip redundant Gemini calls in auto mode if screen content didn't change
            val signature = withContext(Dispatchers.Default) { computeFrameSignature(bitmap) }
            if (!forceTranslate && lastFrameSignature != null && !hasFrameChanged(lastFrameSignature!!, signature)) {
                bitmap.recycle()
                return
            }
            lastFrameSignature = signature

            val settings = prefs.settings.value
            val targetShort = SupportedLanguages.findByCode(settings.targetLangCode).shortCode

            OverlayStateHolder.update {
                it.copy(status = OverlayStatus.TRANSLATING, errorMessage = null)
            }
            overlayView?.setScanning(true, "SCAN → $targetShort")
            refreshBubbleAndHud()
            LensLingoShortcutsUpdater.syncAll(this)

            val result = aiEngine.translateScreenBitmap(
                bitmap = bitmap,
                sourceLangCode = settings.sourceLangCode,
                targetLangCode = settings.targetLangCode,
                includePronunciation = settings.showPronunciation,
            )
            bitmap.recycle()

            val srcShort = result.detectedLanguageCode.uppercase().ifBlank { "AUTO" }
            val chipLabel = if (result.blocks.isEmpty()) {
                "NO FOREIGN TEXT"
            } else {
                "$srcShort → $targetShort · ${result.blocks.size}"
            }

            OverlayStateHolder.update {
                it.copy(
                    status = OverlayStatus.ACTIVE,
                    detectedLanguage = result.detectedLanguage,
                    blockCount = result.blocks.size,
                    lastTranslatedAtMs = result.timestampMs,
                    errorMessage = null,
                    lastResult = result,
                )
            }

            overlayView?.setScanning(false, chipLabel)
            overlayView?.updateData(
                newBlocks = result.blocks,
                style = settings.overlayStyle,
                opacity = settings.overlayOpacity,
                scale = settings.fontScale,
                showPron = settings.showPronunciation,
                showChip = settings.showHudStatusChip,
                label = chipLabel,
            )
            refreshBubbleAndHud()
            LensLingoShortcutsUpdater.syncAll(this)

            if (settings.autoSaveToHistory && result.blocks.isNotEmpty()) {
                serviceScope.launch(Dispatchers.IO) {
                    runCatching {
                        repository.saveScreenTranslation(
                            mode = "overlay",
                            targetLangCode = settings.targetLangCode,
                            result = result,
                        )
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Screen translation timed out", e)
            overlayView?.setScanning(false, "TIMEOUT")
            OverlayStateHolder.update {
                it.copy(
                    status = OverlayStatus.ERROR,
                    errorMessage = "Translation timed out. Tap translate to retry.",
                )
            }
            refreshBubbleAndHud()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Overlay translation error", e)
            val msg = e.localizedMessage ?: "Translation failed."
            overlayView?.setScanning(false, "ERROR")
            OverlayStateHolder.update {
                it.copy(
                    status = OverlayStatus.ERROR,
                    errorMessage = msg,
                )
            }
            refreshBubbleAndHud()
        } finally {
            isBusyTranslating.set(false)
        }
    }

    private fun acquireLatestBitmap(): Bitmap? {
        val reader = imageReader ?: return null
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return null
        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val paddedWidth = image.width + (rowPadding / pixelStride)
            val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(buffer)
            if (paddedWidth == image.width) {
                padded
            } else {
                val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
                padded.recycle()
                cropped
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read frame from ImageReader", e)
            null
        } finally {
            image.close()
        }
    }

    private fun computeFrameSignature(bitmap: Bitmap): IntArray {
        val grid = 12
        val result = IntArray(grid * grid)
        val w = bitmap.width
        val h = bitmap.height
        for (y in 0 until grid) {
            val sy = ((y + 0.5f) / grid * h).toInt().coerceIn(0, h - 1)
            for (x in 0 until grid) {
                val sx = ((x + 0.5f) / grid * w).toInt().coerceIn(0, w - 1)
                val c = bitmap.getPixel(sx, sy)
                result[y * grid + x] = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
            }
        }
        return result
    }

    private fun hasFrameChanged(previous: IntArray, current: IntArray): Boolean {
        if (previous.size != current.size) return true
        var diffSum = 0
        for (i in previous.indices) {
            diffSum += abs(previous[i] - current[i])
        }
        val avgDiff = diffSum.toFloat() / previous.size
        return avgDiff > 6.5f
    }

    private fun applyStyleToOverlay() {
        val settings = prefs.settings.value
        val lastResult = OverlayStateHolder.state.value.lastResult
        val targetShort = SupportedLanguages.findByCode(settings.targetLangCode).shortCode
        val label = if (lastResult != null && lastResult.blocks.isNotEmpty()) {
            val srcShort = lastResult.detectedLanguageCode.uppercase().ifBlank { "AUTO" }
            "$srcShort → $targetShort · ${lastResult.blocks.size}"
        } else {
            if (isAutoRealtime) "LIVE → $targetShort" else "READY → $targetShort"
        }
        overlayView?.updateData(
            newBlocks = lastResult?.blocks ?: emptyList(),
            style = settings.overlayStyle,
            opacity = settings.overlayOpacity,
            scale = settings.fontScale,
            showPron = settings.showPronunciation,
            showChip = settings.showHudStatusChip,
            label = label,
        )
    }

    private fun refreshBubbleAndHud() {
        val s = OverlayStateHolder.state.value
        val targetShort = SupportedLanguages.findByCode(prefs.settings.value.targetLangCode).shortCode
        val shortLabel = when (s.status) {
            OverlayStatus.TRANSLATING, OverlayStatus.CAPTURING -> "SCAN…"
            OverlayStatus.ERROR -> "ERR"
            else -> if (isAutoRealtime) "LIVE $targetShort" else "TAP $targetShort"
        }
        bubbleView?.updateStatus(s.status, isAutoRealtime, isOverlayVisible, shortLabel)
    }

    private fun updateScreenDimensions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            screenWidth = bounds.width().coerceAtLeast(1)
            screenHeight = bounds.height().coerceAtLeast(1)
            screenDensity = resources.displayMetrics.densityDpi
        } else {
            val metrics = DisplayMetrics()
            val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY)
            @Suppress("DEPRECATION")
            display?.getRealMetrics(metrics)
            screenWidth = metrics.widthPixels.coerceAtLeast(1)
            screenHeight = metrics.heightPixels.coerceAtLeast(1)
            screenDensity = metrics.densityDpi.coerceAtLeast(160)
        }
    }

    private fun stopOverlayAndSelf() {
        autoLoopJob?.cancel()
        autoLoopJob = null
        detachOverlayViews()
        tearDownProjection()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.overlay_notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val translateIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayTranslationService::class.java).apply { action = ACTION_TRANSLATE_NOW },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val toggleAutoIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OverlayTranslationService::class.java).apply { action = ACTION_TOGGLE_AUTO },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, OverlayTranslationService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val contentText = if (isAutoRealtime) {
            getString(R.string.overlay_notification_text_live)
        } else {
            getString(R.string.overlay_notification_text_idle)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, getString(R.string.action_translate_now), translateIntent)
            .addAction(
                0,
                getString(if (isAutoRealtime) R.string.action_pause else R.string.action_resume),
                toggleAutoIntent,
            )
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .build()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
