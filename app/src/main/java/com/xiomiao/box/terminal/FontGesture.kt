package com.xiomiao.box.terminal

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.roundToInt

class FontGestureListener(
    ctx: Context,
    private val currentSp: () -> Float,
    private val onSize: (Float) -> Unit,
    private val onActive: (Boolean) -> Unit,
) : View.OnTouchListener {

    companion object {
        const val HOLD_MS = 1250L
        const val MIN_SP = 8f
        const val MAX_SP = 32f
    }

    private val handler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop * 2f
    private val pxPerSp = ctx.resources.displayMetrics.density * 6f

    private var pending: Runnable? = null
    private var active = false
    private var swallowUntilUp = false
    private var startY = 0f
    private var baseSp = 14f
    private var lastAvgY = 0f
    private var startPts = FloatArray(4)

    private fun pts(e: MotionEvent) = floatArrayOf(e.getX(0), e.getY(0), e.getX(1), e.getY(1))

    private fun cancelPending() {
        pending?.let { handler.removeCallbacks(it) }
        pending = null
    }

    override fun onTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelPending()
                if (e.pointerCount == 2 && !swallowUntilUp) {
                    startPts = pts(e)
                    lastAvgY = (startPts[1] + startPts[3]) / 2f
                    val r = Runnable {
                        pending = null

                        val now = android.os.SystemClock.uptimeMillis()
                        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
                        v.onTouchEvent(cancel)
                        cancel.recycle()
                        active = true
                        startY = lastAvgY
                        baseSp = currentSp()
                        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onActive(true)
                    }
                    pending = r
                    handler.postDelayed(r, HOLD_MS)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val p = pts(e)
                    lastAvgY = (p[1] + p[3]) / 2f
                    if (!active && pending != null) {
                        val moved = maxOf(
                            abs(p[0] - startPts[0]), abs(p[1] - startPts[1]),
                            abs(p[2] - startPts[2]), abs(p[3] - startPts[3]),
                        )
                        if (moved > slop) cancelPending()
                    }
                    if (active) {
                        val sp = (baseSp + (startY - lastAvgY) / pxPerSp).coerceIn(MIN_SP, MAX_SP)
                        onSize((sp * 2f).roundToInt() / 2f)
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelPending()
                if (active) {
                    active = false
                    swallowUntilUp = e.actionMasked == MotionEvent.ACTION_POINTER_UP
                    onActive(false)
                    return true
                }
                if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                    val was = swallowUntilUp
                    swallowUntilUp = false
                    if (was) return true
                }
            }
        }
        return active || swallowUntilUp
    }
}
