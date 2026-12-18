package com.ibiscoach.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class IbisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        CoachState.accessibilityService = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Optional: react when ibisPaint X switches screens/tools
    }

    override fun onInterrupt() {
        CoachState.stopRequested = true
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (CoachState.accessibilityService === this) {
            CoachState.accessibilityService = null
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (CoachState.accessibilityService === this) {
            CoachState.accessibilityService = null
        }
    }

    /** Full physical screen size (including status/navigation bars) - gestures use these coordinates. */
    private fun screenSize(): Pair<Float, Float> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.maximumWindowMetrics.bounds
            Pair(b.width().toFloat(), b.height().toFloat())
        } else {
            val m = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(m)
            Pair(m.widthPixels.toFloat(), m.heightPixels.toFloat())
        }
    }

    /**
     * Runs one step. onDone(true) = finished, onDone(false) = failed/cancelled/stopped.
     * onDone is always called exactly once, on the main thread.
     */
    fun executeStep(step: DrawingStep, onDone: (Boolean) -> Unit) {
        if (CoachState.stopRequested) {
            onDone(false)
            return
        }

        when (step.actionType) {
            StepActionType.GUIDE_ONLY -> {
                onDone(true)
                return
            }
            StepActionType.WAIT -> {
                Handler(Looper.getMainLooper()).postDelayed({ onDone(!CoachState.stopRequested) }, step.durationMs)
                return
            }
            else -> Unit
        }

        if (step.points.isEmpty()) {
            onDone(false)
            return
        }

        val (w, h) = screenSize()
        val path = Path()
        val first = step.points.first()
        path.moveTo(first.x * w, first.y * h)

        val isTap = step.actionType == StepActionType.TAP || step.points.size < 2
        if (!isTap) {
            for (i in 1 until step.points.size) {
                val p = step.points[i]
                path.lineTo(p.x * w, p.y * h)
            }
        }

        val duration = if (isTap) 80L else step.durationMs.coerceAtLeast(100L)
        val stroke = GestureDescription.StrokeDescription(path, 0L, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onDone(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onDone(false)
                }
            },
            null
        )

        if (!dispatched) onDone(false)
    }
}
