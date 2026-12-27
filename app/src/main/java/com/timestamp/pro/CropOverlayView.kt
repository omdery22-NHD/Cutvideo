package com.timestamp.pro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

class CropOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var cropRect = RectF(0.1f, 0.1f, 0.9f, 0.85f)
        private set

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#22C55E")
        style = Paint.Style.FILL
    }
    private val dimPaint = Paint().apply {
        color = Color.parseColor("#88000000")
    }

    private enum class Mode { NONE, MOVE, TL, TR, BL, BR }
    private var mode = Mode.NONE
    private var lastX = 0f
    private var lastY = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val l = cropRect.left * width
        val t = cropRect.top * height
        val r = cropRect.right * width
        val b = cropRect.bottom * height

        canvas.drawRect(0f, 0f, width.toFloat(), t, dimPaint)
        canvas.drawRect(0f, b, width.toFloat(), height.toFloat(), dimPaint)
        canvas.drawRect(0f, t, l, b, dimPaint)
        canvas.drawRect(r, t, width.toFloat(), b, dimPaint)
        canvas.drawRect(l, t, r, b, borderPaint)

        val rad = 18f
        listOf(l to t, r to t, l to b, r to b).forEach { (hx, hy) ->
            canvas.drawCircle(hx, hy, rad, handlePaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val nx = (event.x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
        val ny = (event.y / height.coerceAtLeast(1)).coerceIn(0f, 1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = nx; lastY = ny
                val r = 0.08f
                mode = when {
                    hypot(nx - cropRect.left, ny - cropRect.top) < r -> Mode.TL
                    hypot(nx - cropRect.right, ny - cropRect.top) < r -> Mode.TR
                    hypot(nx - cropRect.left, ny - cropRect.bottom) < r -> Mode.BL
                    hypot(nx - cropRect.right, ny - cropRect.bottom) < r -> Mode.BR
                    cropRect.contains(nx, ny) -> Mode.MOVE
                    else -> Mode.NONE
                }
                return mode != Mode.NONE
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = nx - lastX; val dy = ny - lastY
                val minSize = 0.15f
                when (mode) {
                    Mode.MOVE -> {
                        val w = cropRect.width(); val h = cropRect.height()
                        val nl = (cropRect.left + dx).coerceIn(0f, 1f - w)
                        val nt = (cropRect.top + dy).coerceIn(0f, 1f - h)
                        cropRect.set(nl, nt, nl + w, nt + h)
                    }
                    Mode.TL -> {
                        cropRect.left = nx.coerceIn(0f, cropRect.right - minSize)
                        cropRect.top = ny.coerceIn(0f, cropRect.bottom - minSize)
                    }
                    Mode.TR -> {
                        cropRect.right = nx.coerceIn(cropRect.left + minSize, 1f)
                        cropRect.top = ny.coerceIn(0f, cropRect.bottom - minSize)
                    }
                    Mode.BL -> {
                        cropRect.left = nx.coerceIn(0f, cropRect.right - minSize)
                        cropRect.bottom = ny.coerceIn(cropRect.top + minSize, 1f)
                    }
                    Mode.BR -> {
                        cropRect.right = nx.coerceIn(cropRect.left + minSize, 1f)
                        cropRect.bottom = ny.coerceIn(cropRect.top + minSize, 1f)
                    }
                    Mode.NONE -> Unit
                }
                lastX = nx; lastY = ny
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> mode = Mode.NONE
        }
        return super.onTouchEvent(event)
    }
}
