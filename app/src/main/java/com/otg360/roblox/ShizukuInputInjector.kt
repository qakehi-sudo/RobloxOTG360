package com.otg360.roblox

import android.annotation.SuppressLint
import android.os.IBinder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method

class ShizukuInputInjector {

    private var inputManagerObj: Any? = null
    private var injectMethod: Method? = null
    private var downTime: Long = 0L

    @SuppressLint("PrivateApi")
    fun init(): Boolean {
        return try {
            val binder: IBinder = SystemServiceHelper.getSystemService("input") ?: return false
            val stubClass = Class.forName("android.hardware.input.IInputManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            inputManagerObj = asInterface.invoke(null, ShizukuBinderWrapper(binder))
            injectMethod = inputManagerObj?.javaClass?.getMethod(
                "injectInputEvent",
                InputEvent::class.java,
                Int::class.javaPrimitiveType
            )
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun sendTouchDown(x: Float, y: Float) {
        downTime = SystemClock.uptimeMillis()
        injectTouch(MotionEvent.ACTION_DOWN, x, y, downTime)
    }

    fun sendTouchMove(x: Float, y: Float) {
        injectTouch(MotionEvent.ACTION_MOVE, x, y, downTime)
    }

    fun sendTouchUp(x: Float, y: Float) {
        injectTouch(MotionEvent.ACTION_UP, x, y, downTime)
    }

    private fun injectTouch(action: Int, x: Float, y: Float, downTimeMs: Long) {
        val mgr = inputManagerObj ?: return
        val method = injectMethod ?: return

        val now = SystemClock.uptimeMillis()
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_FINGER
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = 1.0f
            size = 1.0f
        })

        val event = MotionEvent.obtain(
            downTimeMs,
            now,
            action,
            1,
            props,
            coords,
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0
        )

        try {
            method.invoke(mgr, event, 0)
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            event.recycle()
        }
    }
}
