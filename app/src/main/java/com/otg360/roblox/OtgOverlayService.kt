package com.otg360.roblox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import rikka.shizuku.Shizuku

class OtgOverlayService : Service() {

    companion object {
        var isRunning = false
        private const val CHANNEL_ID = "otg_360_channel"
    }

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleView: View
    private lateinit var captureView: View
    private lateinit var cursorView: CursorOverlayView
    private lateinit var cursorParams: WindowManager.LayoutParams
    private lateinit var tvBubbleStatus: TextView

    private var isCaptureEnabled = false
    private var isRightButtonHeld = false
    private var isLeftButtonHeld = false
    private var isBackKeyRightClickHeld = false

    private var screenW = 1920f
    private var screenH = 1080f

    private var cursorX = 960f
    private var cursorY = 540f

    private var centerX = 1400f
    private var centerY = 540f
    private var virtualX = 1400f
    private var virtualY = 540f

    private val shizukuInjector = ShizukuInputInjector()
    private var useShizuku = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        startForegroundNotification()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        updateScreenDimensions()
        cursorX = screenW * 0.5f
        cursorY = screenH * 0.5f

        useShizuku = try {
            Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED &&
                shizukuInjector.init()
        } catch (e: Exception) {
            false
        }

        setupCaptureOverlay()
        setupCursorOverlay()
        setupBubbleView()
    }

    private fun updateScreenDimensions() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        screenW = metrics.widthPixels.toFloat()
        screenH = metrics.heightPixels.toFloat()
        centerX = screenW * 0.60f
        centerY = screenH * 0.45f
        virtualX = centerX
        virtualY = centerY
    }

    private fun setupCaptureOverlay() {
        captureView = object : View(this) {
            override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
                super.onWindowFocusChanged(hasWindowFocus)
                if (hasWindowFocus && isCaptureEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    requestPointerCapture()
                }
            }

            override fun onCapturedPointerEvent(event: MotionEvent): Boolean {
                return handleCapturedMouse(event)
            }

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (!isCaptureEnabled) return super.dispatchKeyEvent(event)
                // Trên Tecno HiOS / Xiaomi, chuột phải OTG hay bị map thành KEYCODE_BACK
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_DOWN && !isBackKeyRightClickHeld) {
                        isBackKeyRightClickHeld = true
                        startRightRotate()
                    } else if (event.action == KeyEvent.ACTION_UP && isBackKeyRightClickHeld) {
                        isBackKeyRightClickHeld = false
                        stopNativeShizukuMouseWarp()
        try {
            Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true)
        } catch (_: Exception) {}
        stopRightRotate()
                    }
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }

        captureView.setOnGenericMotionListener { _, event ->
            handleCapturedMouse(event)
        }

        val params = WindowManager.LayoutParams(
            1, 1,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        windowManager.addView(captureView, params)
    }

    private fun setupCursorOverlay() {
        cursorView = CursorOverlayView(this)
        cursorView.visibility = View.GONE
        cursorParams = WindowManager.LayoutParams(
            48, 48,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cursorX.toInt()
            y = cursorY.toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        windowManager.addView(cursorView, cursorParams)
    }

    private fun updateCursorPosition() {
        cursorParams.x = cursorX.toInt()
        cursorParams.y = cursorY.toInt()
        windowManager.updateViewLayout(cursorView, cursorParams)
    }

    private fun setupBubbleView() {
        bubbleView = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)
        tvBubbleStatus = bubbleView.findViewById(R.id.tvBubbleStatus)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 120
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        bubbleView.setOnClickListener {
            toggleCaptureMode()
        }

        windowManager.addView(bubbleView, params)
    }

    private fun toggleCaptureMode() {
        isCaptureEnabled = !isCaptureEnabled
        updateScreenDimensions()

        val prefs = getSharedPreferences("otg_prefs", Context.MODE_PRIVATE)
        val nativeCursorMode = prefs.getBoolean("native_cursor_mode", true)
        val params = captureView.layoutParams as WindowManager.LayoutParams

        if (isCaptureEnabled) {
            val modeLabel = if (useShizuku) "Shizuku" else "Trợ năng"
            tvBubbleStatus.text = "OTG 360: BẬT ($modeLabel)"

            if (nativeCursorMode) {
                // Chế độ Chuột gốc 100% (giống Umesat): Không vẽ chuột mới, không chặn Roblox
                cursorView.visibility = View.GONE
                startNativeShizukuMouseWarp()
                return
            } else {
                // Chế độ Con trỏ tự do + Đè chuột phải xoay 360°
                cursorView.visibility = View.VISIBLE
                cursorView.alpha = 1.0f
                updateCursorPosition()
            }

            params.width = 1
            params.height = 1
            params.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            windowManager.updateViewLayout(captureView, params)
            captureView.isFocusable = true
            captureView.isFocusableInTouchMode = true
            captureView.requestFocus()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && captureView.hasWindowFocus()) {
                captureView.requestPointerCapture()
            }
        } else {
            tvBubbleStatus.text = "OTG 360: TẮT"
            stopNativeShizukuMouseWarp()
            cursorView.visibility = View.GONE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                captureView.releasePointerCapture()
            }
            isBackKeyRightClickHeld = false
            stopRightRotate()
            if (isLeftButtonHeld) {
                isLeftButtonHeld = false
                if (useShizuku) shizukuInjector.sendTouchUp(cursorX, cursorY)
            }
            params.width = 1
            params.height = 1
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            windowManager.updateViewLayout(captureView, params)
        }
    }

    private var mouseBridge: IMouseBridge? = null
    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(android.content.ComponentName(packageName, MouseUserService::class.java.name))
            .daemon(false)
            .processNameSuffix("mouse_service")
            .debuggable(false)
            .version(1)
    }

    private val userServiceConnection = object : android.content.ServiceConnection {
        override fun onServiceConnected(name: android.content.ComponentName?, service: IBinder?) {
            mouseBridge = IMouseBridge.Stub.asInterface(service)
            try {
                mouseBridge?.startMonitor(screenW * 0.5f, screenH * 0.5f, 180f)
                startStatusPolling()
            } catch (e: Exception) {
                tvBubbleStatus.text = "Lỗi kết nối: ${e.message}"
                e.printStackTrace()
            }
        }

        override fun onServiceDisconnected(name: android.content.ComponentName?) {
            mouseBridge = null
        }
    }

    private val statusHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val statusRunnable = object : Runnable {
        override fun run() {
            if (!isCaptureEnabled) return
            try {
                val st = mouseBridge?.debugStatus ?: "Đang nối Shizuku..."
                tvBubbleStatus.text = "OTG 360: $st"
            } catch (_: Exception) {}
            statusHandler.postDelayed(this, 400L)
        }
    }

    private fun startStatusPolling() {
        statusHandler.removeCallbacks(statusRunnable)
        statusHandler.post(statusRunnable)
    }

    private fun startNativeShizukuMouseWarp() {
        if (!useShizuku) {
            tvBubbleStatus.text = "OTG 360: Chưa bật Shizuku!"
            return
        }
        tvBubbleStatus.text = "OTG 360: Đang nối Shizuku..."
        startStatusPolling()
        try {
            if (mouseBridge != null) {
                mouseBridge?.startMonitor(screenW * 0.5f, screenH * 0.5f, 180f)
            } else {
                Shizuku.bindUserService(userServiceArgs, userServiceConnection)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopNativeShizukuMouseWarp() {
        statusHandler.removeCallbacks(statusRunnable)
        try {
            mouseBridge?.stopMonitor()
        } catch (_: Exception) {}
    }

    private fun startRightRotate() {
        if (isRightButtonHeld) return
        isRightButtonHeld = true
        cursorView.alpha = 0.35f
        virtualX = centerX
        virtualY = centerY
        if (useShizuku) {
            shizukuInjector.sendTouchDown(virtualX, virtualY)
        }
    }

    private fun stopRightRotate() {
        if (!isRightButtonHeld) return
        isRightButtonHeld = false
        cursorView.alpha = 1.0f
        if (useShizuku) {
            shizukuInjector.sendTouchUp(virtualX, virtualY)
        }
    }

    private fun handleCapturedMouse(event: MotionEvent): Boolean {
        if (!isCaptureEnabled) return false

        val prefs = getSharedPreferences("otg_prefs", Context.MODE_PRIVATE)
        val nativeCursorMode = prefs.getBoolean("native_cursor_mode", true)

        val isSecondaryState = (event.buttonState and MotionEvent.BUTTON_SECONDARY) != 0
        val isSecondaryPress = event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS &&
            event.actionButton == MotionEvent.BUTTON_SECONDARY
        val isSecondaryRelease = event.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE &&
            event.actionButton == MotionEvent.BUTTON_SECONDARY

        val isLeftPressed = (event.buttonState and MotionEvent.BUTTON_PRIMARY) != 0

        val rawDx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && captureView.hasPointerCapture()) {
            event.x
        } else {
            event.getAxisValue(MotionEvent.AXIS_RELATIVE_X)
        }
        val rawDy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && captureView.hasPointerCapture()) {
            event.y
        } else {
            event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y)
        }

        // Bấm chuột giữa để nhanh chóng tắt/mở chế độ xoay 360°
        if (event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS &&
            event.actionButton == MotionEvent.BUTTON_TERTIARY) {
            toggleCaptureMode()
            return true
        }

        if (isSecondaryPress || (isSecondaryState && !isRightButtonHeld)) {
            startRightRotate()
            return true
        }

        if (isSecondaryRelease || (!isSecondaryState && !isBackKeyRightClickHeld && isRightButtonHeld)) {
            stopRightRotate()
            return true
        }

        // Trong chế độ Chuột gốc: chỉ cần đang BẬT (rê chuột hoặc đè chuột phải đều xoay 360°)
        // Trong chế độ Con trỏ tự do: chỉ xoay 360° khi đang đè chuột phải
        val shouldRotate = if (nativeCursorMode) true else isRightButtonHeld

        if (shouldRotate) {
            if (nativeCursorMode && !isRightButtonHeld && (rawDx != 0f || rawDy != 0f)) {
                startRightRotate()
            }
            if ((event.actionMasked == MotionEvent.ACTION_MOVE ||
                    event.actionMasked == MotionEvent.ACTION_HOVER_MOVE) &&
                (rawDx != 0f || rawDy != 0f)
            ) {
                val sens = prefs.getFloat("sensitivity", 1.5f)
                val invertY = prefs.getBoolean("invert_y", false)

                val dx = rawDx * sens
                val dy = (if (invertY) -rawDy else rawDy) * sens

                if (useShizuku) {
                    virtualX += dx
                    virtualY += dy
                    val dist = kotlin.math.hypot(virtualX - centerX, virtualY - centerY)
                    if (dist > 180f) {
                        shizukuInjector.sendTouchUp(virtualX, virtualY)
                        virtualX = centerX
                        virtualY = centerY
                        shizukuInjector.sendTouchDown(virtualX, virtualY)
                    } else {
                        shizukuInjector.sendTouchMove(virtualX, virtualY)
                    }
                } else {
                    OtgTouchAccessibilityService.instance?.queueSwipe(
                        centerX, centerY, dx, dy, screenW, screenH
                    )
                }
            }

            if (nativeCursorMode) {
                val tapX = screenW * 0.5f
                val tapY = screenH * 0.5f
                if (isLeftPressed && !isLeftButtonHeld) {
                    isLeftButtonHeld = true
                    if (useShizuku) shizukuInjector.sendTouchDown(tapX, tapY)
                    else OtgTouchAccessibilityService.instance?.dispatchTap(tapX, tapY)
                } else if (!isLeftPressed && isLeftButtonHeld) {
                    isLeftButtonHeld = false
                    if (useShizuku) shizukuInjector.sendTouchUp(tapX, tapY)
                }
            }
            return true
        }

        // Con trỏ tự do khi chưa đè chuột phải (đã fix tọa độ toàn màn hình)
        if ((event.actionMasked == MotionEvent.ACTION_MOVE ||
                event.actionMasked == MotionEvent.ACTION_HOVER_MOVE) &&
            (rawDx != 0f || rawDy != 0f)
        ) {
            cursorX = (cursorX + rawDx).coerceIn(0f, screenW - 10f)
            cursorY = (cursorY + rawDy).coerceIn(0f, screenH - 10f)
            updateCursorPosition()
            if (isLeftButtonHeld && useShizuku) {
                shizukuInjector.sendTouchMove(cursorX, cursorY)
            }
        }

        if (isLeftPressed && !isLeftButtonHeld) {
            isLeftButtonHeld = true
            if (useShizuku) {
                shizukuInjector.sendTouchDown(cursorX, cursorY)
            } else {
                OtgTouchAccessibilityService.instance?.dispatchTap(cursorX, cursorY)
            }
        } else if (!isLeftPressed && isLeftButtonHeld) {
            isLeftButtonHeld = false
            if (useShizuku) {
                shizukuInjector.sendTouchUp(cursorX, cursorY)
            }
        }

        return true
    }

    private fun startForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "OTG 360° Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Roblox OTG 360° đang chạy")
            .setContentText("Chạm nút nổi hoặc nút giữa chuột để Bật/Tắt xoay 360°")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        stopRightRotate()
        if (::bubbleView.isInitialized) windowManager.removeView(bubbleView)
        if (::captureView.isInitialized) windowManager.removeView(captureView)
        if (::cursorView.isInitialized) windowManager.removeView(cursorView)
    }

    private class CursorOverlayView(context: Context) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        private val arrowPath = Path().apply {
            moveTo(2f, 2f)
            lineTo(2f, 34f)
            lineTo(11f, 26f)
            lineTo(17f, 40f)
            lineTo(22f, 38f)
            lineTo(16f, 24f)
            lineTo(28f, 24f)
            close()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawPath(arrowPath, fillPaint)
            canvas.drawPath(arrowPath, strokePaint)
        }
    }
}
