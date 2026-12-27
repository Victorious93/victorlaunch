package com.victorious.launch.launcher

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.hypot

/**
 * Holds a widget's [android.appwidget.AppWidgetHostView]. A long press on the widget is taken by
 * the launcher (to open widget edit mode) instead of the widget. Once the long press fires, the
 * rest of that touch is reported here as a drag, so you can keep holding and drag the widget.
 * Taps, scrolls and swipes still reach the widget.
 */
class WidgetTouchFrame(context: Context) : FrameLayout(context) {
    var onLongPress: () -> Unit = {}
    /** Drag after the long press, in pixels from where the finger went down. */
    var onDrag: (Float, Float) -> Unit = { _, _ -> }
    var onDragEnd: (Float, Float) -> Unit = { _, _ -> }
    var onDragCancel: () -> Unit = {}
    /** False while the layout is locked or the slot is already editing. */
    var longPressEnabled: Boolean = true

    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var stolen = false
    private var waiting = false

    private val fire =
        Runnable {
            if (!waiting) return@Runnable
            waiting = false
            stolen = true
            parent?.requestDisallowInterceptTouchEvent(true)
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            // Stop the widget from acting on this touch.
            val now = android.os.SystemClock.uptimeMillis()
            val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downX, downY, 0)
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            onLongPress()
        }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stolen = false
                downX = ev.x
                downY = ev.y
                removeCallbacks(fire)
                waiting = longPressEnabled
                if (waiting) postDelayed(fire, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                waiting = false
                removeCallbacks(fire)
            }
            MotionEvent.ACTION_MOVE -> {
                if (waiting && hypot(ev.x - downX, ev.y - downY) > slop) {
                    waiting = false
                    removeCallbacks(fire)
                }
                if (stolen) {
                    onDrag(ev.x - downX, ev.y - downY)
                    return true
                }
            }
            MotionEvent.ACTION_UP -> {
                waiting = false
                removeCallbacks(fire)
                if (stolen) {
                    stolen = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    onDragEnd(ev.x - downX, ev.y - downY)
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                waiting = false
                removeCallbacks(fire)
                if (stolen) {
                    stolen = false
                    onDragCancel()
                    return true
                }
            }
        }
        if (stolen) return true
        return super.dispatchTouchEvent(ev)
    }
}
