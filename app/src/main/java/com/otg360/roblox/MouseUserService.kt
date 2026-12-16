package com.otg360.roblox

import android.annotation.SuppressLint
import android.os.IBinder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.reflect.Method
import kotlin.math.hypot

class MouseUserService : IMouseBridge.Stub() {

    @Volatile
    private var running = false
    private var monitorThread: Thread? = null
    private var geteventProcess: Process? = null

    @Volatile
    private var centerX = 960f
    @Volatile
    private var centerY = 540f
    @Volatile
    private var maxRadius = 180f

    private var inputManagerObj: Any? = null
    private var injectMethod: Method? = null
    private var downTime: Long = 0L

    init {
        initInputManager()
    }

    @SuppressLint("PrivateApi")
    private fun initInputManager() {
        try {
            val smClass = Class.forName("android.os.ServiceManager")
            val getService = smClass.getMethod("getService", String::class.java)
            val binder = getService.invoke(null, "input") as? IBinder ?: return
            val stubClass = Class.forName("android.hardware.input.IInputManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            inputManagerObj = asInterface.invoke(null, binder)
            injectMethod = inputManagerObj?.javaClass?.getMethod(
                "injectInputEvent",
                InputEvent::class.java,
                Int::class.javaPrimitiveType
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun startMonitor(centerX: Float, centerY: Float, maxRadius: Float) {
        this.centerX = centerX
        this.centerY = centerY
        this.maxRadius = maxRadius
        if (running) return
        running = true

        monitorThread = Thread {
            try {
                val pb = ProcessBuilder("/system/bin/getevent", "-l")
                pb.redirectErrorStream(true)
                val proc = pb.start()
                geteventProcess = proc
                val reader = BufferedReader(InputStreamReader(proc.inputStream))

                var rightHeld = false
                var accX = 0f
                var accY = 0f
                var pendingDx = 0f
                var pendingDy = 0f

                var line: String? = null
                while (running && reader.readLine().also { line = it } != null) {
                    val l = line ?: continue
                    if (l.contains("BTN_RIGHT")) {
                        if (l.contains("DOWN")) {
                            rightHeld = true
                            accX = 0f
                            accY = 0f
                            pendingDx = 0f
                            pendingDy = 0f
                        } else if (l.contains("UP")) {
                            rightHeld = false
                            accX = 0f
                            accY = 0f
                        }
                    } else if (rightHeld && l.contains("EV_REL")) {
                        val parts = l.trim().split(Regex(" +"))
                        if (parts.size >= 4) {
                            val code = parts[parts.size - 2]
                            val hexVal = parts[parts.size - 1]
                            val delta = try {
                                java.lang.Long.parseLong(hexVal, 16).toInt().toFloat()
                            } catch (e: Exception) {
                                0f
                            }
                            if (code == "REL_X") pendingDx += delta
                            else if (code == "REL_Y") pendingDy += delta
                        }
                    } else if (rightHeld && l.contains("SYN_REPORT")) {
                        accX += pendingDx
                        accY += pendingDy
                        pendingDx = 0f
                        pendingDy = 0f

                        if (hypot(accX, accY) > this.maxRadius) {
                            warpMouseBackToCenter()
                            accX = 0f
                            accY = 0f
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.apply { start() }
    }

    override fun updateParams(centerX: Float, centerY: Float, maxRadius: Float) {
        this.centerX = centerX
        this.centerY = centerY
        this.maxRadius = maxRadius
    }

    override fun stopMonitor() {
        running = false
        try {
            geteventProcess?.destroy()
        } catch (_: Exception) {}
        geteventProcess = null
        monitorThread = null
    }

    override fun destroy() {
        stopMonitor()
        System.exit(0)
    }

    private fun warpMouseBackToCenter() {
        val cx = centerX
        val cy = centerY
        // 1. Nhả chuột phải tại vị trí hiện tại
        injectMouseEvent(MotionEvent.ACTION_BUTTON_RELEASE, cx, cy, 0, MotionEvent.BUTTON_SECONDARY)
        injectMouseEvent(MotionEvent.ACTION_UP, cx, cy, 0, 0)
        // 2. Đưa con trỏ chuột gốc về lại tâm màn hình
        injectMouseEvent(MotionEvent.ACTION_HOVER_MOVE, cx, cy, 0, 0)
        // 3. Nhấn giữ lại chuột phải tại tâm để tiếp tục xoay 360°
        downTime = SystemClock.uptimeMillis()
        injectMouseEvent(MotionEvent.ACTION_DOWN, cx, cy, MotionEvent.BUTTON_SECONDARY, 0)
        injectMouseEvent(MotionEvent.ACTION_BUTTON_PRESS, cx, cy, MotionEvent.BUTTON_SECONDARY, MotionEvent.BUTTON_SECONDARY)
    }

    private fun injectMouseEvent(action: Int, x: Float, y: Float, buttonState: Int, actionButton: Int) {
        val mgr = inputManagerObj ?: return
        val method = injectMethod ?: return

        val now = SystemClock.uptimeMillis()
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = if (buttonState != 0) 1.0f else 0.0f
            size = 1.0f
        })

        val event = MotionEvent.obtain(
            if (downTime > 0L) downTime else now,
            now,
            action,
            1,
            props,
            coords,
            0,
            buttonState,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_MOUSE,
            0
        )

        if (actionButton != 0) {
            try {
                val setActionBtn = MotionEvent::class.java.getMethod("setActionButton", Int::class.javaPrimitiveType)
                setActionBtn.invoke(event, actionButton)
            } catch (_: Exception) {}
        }

        try {
            method.invoke(mgr, event, 0)
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            event.recycle()
        }
    }
}
