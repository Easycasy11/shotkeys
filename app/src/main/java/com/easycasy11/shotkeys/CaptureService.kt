package com.easycasy11.shotkeys

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Keeps the capture button, the shake listener and the capture session alive.
 * All three capture triggers end up in [triggerCapture].
 */
class CaptureService : Service() {

    companion object {
        const val CHANNEL_ID = "shotkeys_service"
        const val NOTIF_ID = 77

        const val ACTION_START = "com.easycasy11.shotkeys.action.START"
        const val ACTION_STOP = "com.easycasy11.shotkeys.action.STOP"
        const val ACTION_CAPTURE = "com.easycasy11.shotkeys.action.CAPTURE"
        const val ACTION_PROJECTION = "com.easycasy11.shotkeys.action.PROJECTION"
        const val ACTION_REFRESH = "com.easycasy11.shotkeys.action.REFRESH"
        const val ACTION_SCROLL_CAPTURE = "com.easycasy11.shotkeys.action.SCROLL_CAPTURE"

        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        fun intent(context: Context): Intent = Intent(context, CaptureService::class.java)
    }

    private lateinit var wm: WindowManager
    private lateinit var sensorManager: SensorManager

    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var capturing = false

    private var buttonView: FrameLayout? = null
    private var buttonParams: WindowManager.LayoutParams? = null
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var moved = false

    private var shakeRegistered = false
    private var lastShakeAt = 0L

    private val shakeListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val e = event ?: return
            if (e.values.size < 3) return
            val gx = e.values[0] / SensorManager.GRAVITY_EARTH
            val gy = e.values[1] / SensorManager.GRAVITY_EARTH
            val gz = e.values[2] / SensorManager.GRAVITY_EARTH
            val force = sqrt(gx * gx + gy * gy + gz * gz)
            val now = System.currentTimeMillis()
            if (force > 2.1f && now - lastShakeAt > 1500) {
                lastShakeAt = now
                triggerCapture()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Prefs.setFloating(this, false)
                Prefs.setShake(this, false)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        startForegroundSafely()

        when (intent?.action) {
            ACTION_PROJECTION -> {
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (code == Activity.RESULT_OK && data != null) {
                    attachProjection(code, data)
                }
            }
            ACTION_CAPTURE -> triggerCapture()
            ACTION_SCROLL_CAPTURE -> startScrollCapture()
            ACTION_REFRESH -> {
                removeButton()
                updateSensors()
                syncButton()
            }
        }

        updateSensors()
        syncButton()
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterShake()
        removeButton()
        releaseProjection()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ foreground

    private fun startForegroundSafely() {
        val t = textsOf(this)
        val notification = buildNotification(t)
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (e: Exception) {
            try {
                startForeground(NOTIF_ID, notification)
            } catch (e2: Exception) {
                // nothing else we can do
            }
        }
    }

    private fun buildNotification(t: Texts): Notification {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(CHANNEL_ID, t.channelName, NotificationManager.IMPORTANCE_LOW)
                channel.setShowBadge(false)
                channel.enableVibration(false)
                channel.setSound(null, null)
                nm.createNotificationChannel(channel)
            }
        }

        val captureIntent = PendingIntent.getService(
            this, 1, intent(this).setAction(ACTION_CAPTURE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openApp = PendingIntent.getActivity(
            this, 3, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 2, intent(this).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val captureAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_capture_notif), t.notifCapture, captureIntent
        ).build()
        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_stop_notif), t.notifStop, stopIntent
        ).build()

        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder
            .setSmallIcon(R.drawable.ic_capture_notif)
            .setContentTitle(t.notifServiceTitle)
            .setContentText(t.notifServiceBody)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setPriority(Notification.PRIORITY_LOW)
            .setContentIntent(openApp)
            .addAction(captureAction)
            .addAction(stopAction)
            .build()
    }

    // ------------------------------------------------------------------ projection

    private fun attachProjection(resultCode: Int, data: Intent) {
        releaseProjection()
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val p = manager.getMediaProjection(resultCode, data) ?: return
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    if (projection === p) {
                        projection = null
                    }
                }
            }
            p.registerCallback(callback, Handler(mainLooper))
            projection = p
            projectionCallback = callback
            // A projection is only valid for one capture session on newer Android.
            Handler(mainLooper).postDelayed({ captureWithProjection() }, 250)
        } catch (e: Exception) {
            projection = null
        }
    }

    private fun releaseProjection() {
        try {
            projectionCallback?.let { cb -> projection?.unregisterCallback(cb) }
        } catch (e: Exception) {
            // ignore
        }
        projectionCallback = null
        try {
            projection?.stop()
        } catch (e: Exception) {
            // ignore
        }
        projection = null
    }

    /** Any capture trigger lands here: reuse the session, or ask the system again. */
    private fun triggerCapture() {
        if (capturing) return
        val p = projection
        if (p == null) {
            try {
                startActivity(CaptureActivity.intentForCapture(this, fromService = true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                Utils.toast(this, textsOf(this).captureFailed)
            }
        } else {
            captureWithProjection()
        }
    }

    private fun captureWithProjection() {
        val p = projection
        if (p == null || capturing) return
        capturing = true
        setButtonVisible(false)

        Thread {
            var bitmap: Bitmap? = null
            var reader: ImageReader? = null
            var virtual: android.hardware.display.VirtualDisplay? = null
            val thread = HandlerThread("shotkeys-capture")
            try {
                thread.start()
                val metrics = realMetrics()
                val width = metrics.widthPixels
                val height = metrics.heightPixels
                val dpi = metrics.densityDpi

                reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
                virtual = p.createVirtualDisplay(
                    "shotkeys",
                    width, height, dpi,
                    android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    reader.surface, null, Handler(thread.looper)
                )

                val deadline = System.currentTimeMillis() + 4000
                var image = reader.acquireLatestImage()
                while (image == null && System.currentTimeMillis() < deadline) {
                    Thread.sleep(60)
                    image = reader.acquireLatestImage()
                }
                if (image != null) {
                    val plane = image.planes[0]
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width
                    val raw = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
                    raw.copyPixelsFromBuffer(plane.buffer)
                    bitmap = Bitmap.createBitmap(raw, 0, 0, width, height)
                    image.close()
                }
            } catch (e: Exception) {
                bitmap = null
            } finally {
                try {
                    virtual?.release()
                } catch (e: Exception) {
                    // ignore
                }
                try {
                    reader?.close()
                } catch (e: Exception) {
                    // ignore
                }
                try {
                    thread.quitSafely()
                } catch (e: Exception) {
                    // ignore
                }
            }

            Handler(mainLooper).post {
                capturing = false
                setButtonVisible(true)
                val shot = bitmap
                if (shot == null) {
                    Utils.toast(this, textsOf(this).captureFailed)
                } else {
                    val file = ShotStore.saveToApp(this, shot)
                    if (file == null) {
                        Utils.toast(this, textsOf(this).captureFailed)
                    } else {
                        openEditor(file)
                    }
                }
            }
        }.start()
    }


    private fun startScrollCapture() {
        if (!ScrollingCapture.isAccessibilityEnabled(this)) {
            Utils.toast(this, textsOf(this).scrollNotReady)
            return
        }
        if (projection == null) {
            try {
                startActivity(
                    CaptureActivity.intentForCapture(this, fromService = true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(CaptureActivity.EXTRA_SCROLL, true)
                )
            } catch (e: Exception) {
                Utils.toast(this, textsOf(this).scrollFailed)
            }
            return
        }
        runScrollCapture()
    }

    private fun runScrollCapture() {
        val p = projection ?: return
        if (capturing) return
        capturing = true
        setButtonVisible(false)

        Thread {
            val frames = ArrayList<Bitmap>()
            var result: Bitmap? = null
            try {
                Thread.sleep(2500)
                var index = 0
                while (index < ScrollingCapture.MAX_FRAMES) {
                    val frame = grabFrame(p)
                    if (frame == null) break
                    frames.add(frame)
                    index++
                    if (index >= ScrollingCapture.MAX_FRAMES) break
                    if (!ShotAccessibilityService.swipeUp()) break
                    Thread.sleep(900)
                }
                result = ScrollingCapture.stitch(frames)
            } catch (e: Exception) {
                result = null
            } finally {
                for (f in frames) {
                    if (f !== result) {
                        try {
                            f.recycle()
                        } catch (e: Exception) {
                            // ignore
                        }
                    }
                }
            }

            val shot = result
            Handler(mainLooper).post {
                capturing = false
                setButtonVisible(true)
                if (shot == null) {
                    Utils.toast(this, textsOf(this).scrollFailed)
                } else {
                    val file = ShotStore.saveToApp(this, shot, "scroll_" + ShotStore.newName())
                    if (file == null) Utils.toast(this, textsOf(this).scrollFailed) else openEditor(file)
                }
            }
        }.start()
    }

    /** Grabs one frame from the live projection. */
    private fun grabFrame(p: MediaProjection): Bitmap? {
        var reader: ImageReader? = null
        var virtual: android.hardware.display.VirtualDisplay? = null
        val thread = HandlerThread("shotkeys-frame")
        var bitmap: Bitmap? = null
        try {
            thread.start()
            val metrics = realMetrics()
            val width = metrics.widthPixels
            val height = metrics.heightPixels
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            virtual = p.createVirtualDisplay(
                "shotkeys-scroll",
                width, height, metrics.densityDpi,
                android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface, null, Handler(thread.looper)
            )
            val deadline = System.currentTimeMillis() + 4000
            var image = reader.acquireLatestImage()
            while (image == null && System.currentTimeMillis() < deadline) {
                Thread.sleep(60)
                image = reader.acquireLatestImage()
            }
            if (image != null) {
                val plane = image.planes[0]
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * width
                val raw = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
                raw.copyPixelsFromBuffer(plane.buffer)
                bitmap = Bitmap.createBitmap(raw, 0, 0, width, height)
                image.close()
            }
        } catch (e: Exception) {
            bitmap = null
        } finally {
            try {
                virtual?.release()
            } catch (e: Exception) {
                // ignore
            }
            try {
                reader?.close()
            } catch (e: Exception) {
                // ignore
            }
            try {
                thread.quitSafely()
            } catch (e: Exception) {
                // ignore
            }
        }
        return bitmap
    }

    private fun openEditor(file: java.io.File) {
        try {
            startActivity(
                EditorActivity.intentFor(this, file).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Utils.toast(this, textsOf(this).captureFailed)
        }
    }

    private fun realMetrics(): DisplayMetrics {
        val dm = DisplayMetrics()
        if (Build.VERSION.SDK_INT >= 30) {
            val bounds = wm.currentWindowMetrics.bounds
            dm.widthPixels = bounds.width()
            dm.heightPixels = bounds.height()
            dm.densityDpi = resources.displayMetrics.densityDpi
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
        }
        return dm
    }

    // ------------------------------------------------------------------ floating button

    private fun syncButton() {
        val want = Prefs.floating(this) && android.provider.Settings.canDrawOverlays(this)
        if (want && buttonView == null) addButton()
        if (!want && buttonView != null) removeButton()
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun addButton() {
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels
        val sizePx = Ui.dp(this, 56)
        val margin = Ui.dp(this, 8)

        val box = FrameLayout(this)
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF4F8DF7.toInt(), 0xFF1D4ED8.toInt())
        )
        bg.shape = GradientDrawable.OVAL
        bg.setStroke(Ui.dp(this, 1), 0x66FFFFFF)
        box.background = bg
        box.alpha = 0.9f
        box.contentDescription = textsOf(this).capture

        val icon = ImageView(this)
        icon.setImageResource(R.drawable.ic_camera)
        box.addView(icon, FrameLayout.LayoutParams((sizePx * 0.5f).toInt(), (sizePx * 0.5f).toInt(), Gravity.CENTER))

        val lp = WindowManager.LayoutParams(
            sizePx, sizePx, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.LEFT
        lp.x = if (Prefs.btnEdge(this) == 1) screenW - sizePx - margin else margin
        lp.y = ((screenH - sizePx) * Prefs.btnPosY(this)).toInt().coerceIn(margin, screenH - sizePx - margin)

        val slop = ViewConfiguration.get(this).scaledTouchSlop

        box.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) moved = true
                    if (moved) {
                        lp.x = (startX + dx).coerceIn(0, (screenW - sizePx).coerceAtLeast(0))
                        lp.y = (startY + dy).coerceIn(0, (screenH - sizePx).coerceAtLeast(0))
                        try {
                            wm.updateViewLayout(v, lp)
                        } catch (e: Exception) {
                            // ignore
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) {
                        val edge = if (lp.x + sizePx / 2 > screenW / 2) 1 else 0
                        lp.x = if (edge == 1) screenW - sizePx - margin else margin
                        Prefs.setBtnEdge(this, edge)
                        Prefs.setBtnPosY(this, lp.y.toFloat() / (screenH - sizePx).coerceAtLeast(1))
                        try {
                            wm.updateViewLayout(v, lp)
                        } catch (e: Exception) {
                            // ignore
                        }
                    } else {
                        triggerCapture()
                    }
                    true
                }
                else -> false
            }
        }

        buttonView = box
        buttonParams = lp
        try {
            wm.addView(box, lp)
        } catch (e: Exception) {
            buttonView = null
            buttonParams = null
        }
    }

    private fun setButtonVisible(visible: Boolean) {
        val v = buttonView ?: return
        v.alpha = if (visible) 0.9f else 0f
    }

    private fun removeButton() {
        val v = buttonView ?: return
        try {
            wm.removeView(v)
        } catch (e: Exception) {
            // ignore
        }
        buttonView = null
        buttonParams = null
    }

    // ------------------------------------------------------------------ shake

    private fun updateSensors() {
        if (Prefs.shake(this)) registerShake() else unregisterShake()
    }

    private fun registerShake() {
        if (shakeRegistered) return
        try {
            val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            sensorManager.registerListener(shakeListener, accel, SensorManager.SENSOR_DELAY_UI)
            shakeRegistered = true
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun unregisterShake() {
        if (!shakeRegistered) return
        try {
            sensorManager.unregisterListener(shakeListener)
        } catch (e: Exception) {
            // ignore
        }
        shakeRegistered = false
    }
}
