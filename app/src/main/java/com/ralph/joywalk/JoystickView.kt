package com.ralph.joywalk

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/** Simple on-screen joystick. Reports x/y in -1..1 (up = negative y). */
class JoystickView(context: Context) : View(context) {

    var onMove: ((Float, Float) -> Unit)? = null

    private var knobX = 0f
    private var knobY = 0f
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(110, 30, 30, 30) }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 255, 255, 255); style = Paint.Style.STROKE; strokeWidth = 4f
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(230, 33, 150, 243) }

    private val radius get() = min(width, height) / 2f
    private val knobRadius get() = radius * 0.38f

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        canvas.drawCircle(cx, cy, radius - 2, basePaint)
        canvas.drawCircle(cx, cy, radius - 2, ringPaint)
        canvas.drawCircle(cx + knobX, cy + knobY, knobRadius, knobPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                var dx = e.x - width / 2f
                var dy = e.y - height / 2f
                val max = radius - knobRadius
                val dist = hypot(dx, dy)
                if (dist > max) { dx = dx / dist * max; dy = dy / dist * max }
                knobX = dx; knobY = dy
                onMove?.invoke(dx / max, dy / max)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                knobX = 0f; knobY = 0f
                onMove?.invoke(0f, 0f)
            }
        }
        invalidate()
        return true
    }
}
