package com.otg360.roblox

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class OtgTouchAccessibilityService : AccessibilityService() {

    companion object {
        var instance: OtgTouchAccessibilityService? = null
    }

    @Volatile
    private var isDispatching = false
    private var pendingDx = 0f
    private var pendingDy = 0f

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    fun queueSwipe(centerX: Float, centerY: Float, dx: Float, dy: Float, maxW: Float, maxH: Float) {
        pendingDx += dx
        pendingDy += dy
        if (isDispatching) return
        dispatchNext(centerX, centerY, maxW, maxH)
    }

    private fun dispatchNext(centerX: Float, centerY: Float, maxW: Float, maxH: Float) {
        val dx = pendingDx
        val dy = pendingDy
        pendingDx = 0f
        pendingDy = 0f

        if (kotlin.math.abs(dx) < 1f && kotlin.math.abs(dy) < 1f) {
            isDispatching = false
            return
        }

        isDispatching = true
        val endX = (centerX + dx).coerceIn(maxW * 0.45f, maxW - 40f)
        val endY = (centerY + dy).coerceIn(40f, maxH - 40f)

        val path = Path().apply {
            moveTo(centerX, centerY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                dispatchNext(centerX, centerY, maxW, maxH)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                isDispatching = false
            }
        }, null)
    }

    fun dispatchTap(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 25L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }
}
