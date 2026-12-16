package com.otg360.roblox

import android.annotation.SuppressLint
import android.os.IBinder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.io.BufferedReader
import java.io.FileInputStream
import java.io.InputStreamReader
import java.lang.reflect.Method
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.hypot

class MouseUserService : IMouseBridge.Stub() {

    @Volatile
    private var running = false
    private var monitorThread: Thread? = null
    @Volatile
    private var debugStatus = "Đang khởi tạo..."

    @Volatile
    private var centerX = 960f
    @Volatile
    private var centerY = 540f
    @Volatile
    private var maxRadius = 180f

    private var inputManagerObj: Any? = null
    private var injectMethod: Method? = null
    private var downTime: Long = 0L
    private var mouseDeviceId: Int = 0

    init {
        initInputManager()
        findMouseDeviceId()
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

    private fun findMouseDeviceId() {
        try {
            for (id in InputDevice.getDeviceIds()) {
                val dev = InputDevice.getDevice(id) ?: continue
                if ((dev.sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) {
                    mouseDeviceId = id
                    break
                }
            }
        } catch (_: Exception) {}
    }

    private fun findMouseEventDevice(): String? {
        try {
            val pb = ProcessBuilder("/system/bin/getevent", "-pl")
            pb.redirectErrorStream(true)
            val proc = pb.start()
            val reader = BufferedReader(InputStreamReader(proc.inputStream))
            var currentDev: String? = null
            var hasRelX = false
            var hasBtnRight = false
            var line: String? = null
            while (reader.readLine().also { line = it } != null) {
                val l = line ?: continue
                if (l.startsWith("add device")) {
                    if (currentDev != null && hasRelX && hasBtnRight) {
                        proc.destroy()
                        return currentDev
                    }
                    val idx = l.indexOf("/dev/input/event")
                    currentDev = if (idx >= 0) l.substring(idx).trim() else null
                    hasRelX = false
                    hasBtnRight = false
                } else if (l.contains("REL_X")) {
                    hasRelX = true
                } else if (l.contains("BTN_RIGHT")) {
                    hasBtnRight = true
                }
            }
            if (currentDev != null && hasRelX && hasBtnRight) {
                return currentDev
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    override fun startMonitor(centerX: Float, centerY: Float, maxRadius: Float) {
        this.centerX = centerX
        this.centerY = centerY
        this.maxRadius = maxRadius
        if (running) return
        running = true
        findMouseDeviceId()

        debugStatus = "Đang tìm chuột..."
        monitorThread = Thread {
            val devPath = findMouseEventDevice()
            if (devPath == null) {
                debugStatus = "Không thấy chuột (/dev/input)"
                return@Thread
            }
            debugStatus = "Mở: $devPath"
            try {
                FileInputStream(devPath).use { fis ->
                    debugStatus = "Đang nghe: $devPath"
                    // struct input_event trên Android arm64 = 24 bytes (16B timeval + 2B type + 2B code + 4B value)
                    val buf = ByteArray(24)
                    val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)

                    var rightHeld = false
                    var accX = 0f
                    var accY = 0f
                    var pendingDx = 0f
                    var pendingDy = 0f

                    while (running) {
                        var readBytes = 0
                        while (readBytes < 24 && running) {
                            val r = fis.read(buf, readBytes, 24 - readBytes)
                            if (r <= 0) break
                            readBytes += r
                        }
                        if (readBytes < 24) break

                        val type = bb.getShort(16).toInt() and 0xFFFF
                        val code = bb.getShort(18).toInt() and 0xFFFF
                        val value = bb.getInt(20)

                        if (type == 1 && code == 273) { // EV_KEY, BTN_RIGHT (0x111 = 273)
                            if (value == 1) {
                                rightHeld = true
                                debugStatus = "Đang giữ chuột phải"
                                accX = 0f
                                accY = 0f
                                pendingDx = 0f
                                pendingDy = 0f
                            } else if (value == 0) {
                                rightHeld = false
                                accX = 0f
                                accY = 0f
                            }
                        } else if (rightHeld && type == 2) { // EV_REL
                            if (code == 0) pendingDx += value.toFloat() // REL_X
                            else if (code == 1) pendingDy += value.toFloat() // REL_Y
                        } else if (rightHeld && type == 0 && code == 0) { // EV_SYN, SYN_REPORT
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
                }
            } catch (e: Exception) {
                debugStatus = "Lỗi: ${e.javaClass.simpleName}: ${e.message}"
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
        monitorThread = null
    }

    override fun destroy() {
        stopMonitor()
        System.exit(0)
    }

    override fun getDebugStatus(): String = debugStatus

    private fun warpMouseBackToCenter() {
        val cx = centerX
        val cy = centerY
        debugStatus = "Đã đưa về tâm!"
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
            mouseDeviceId,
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
