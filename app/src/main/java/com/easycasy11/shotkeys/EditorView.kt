package com.easycasy11.shotkeys

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Shows the screenshot and lets the user annotate it: arrow, box, circle, text,
 * blur (mosaic) and crop. Everything is kept as a list of operations so undo is cheap.
 */
class EditorView(context: Context) : View(context) {

    enum class Tool { ARROW, RECT, CIRCLE, TEXT, BLUR, CROP }

    sealed class Op {
        data class Arrow(val start: PointF, val end: PointF, val color: Int, val width: Float) : Op()
        data class Box(val rect: RectF, val color: Int, val width: Float) : Op()
        data class Circle(val rect: RectF, val color: Int, val width: Float) : Op()
        data class Label(val at: PointF, val text: String, val color: Int, val size: Float) : Op()
        data class Blur(val rect: RectF) : Op()
    }

    var tool: Tool = Tool.ARROW
        set(value) {
            field = value
            if (value != Tool.CROP) cropRect = null
            invalidate()
        }

    var color: Int = 0xFFFF3B30.toInt()
    var strokeWidth: Float = 8f

    var onTextRequested: ((Float, Float) -> Unit)? = null
    var onChange: (() -> Unit)? = null

    private var base: Bitmap? = null
    private var pixelated: Bitmap? = null
    private val ops = ArrayList<Op>()
    private val bitmapHistory = ArrayList<Bitmap>()

    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    private var cropRect: RectF? = null
    private var startPoint = PointF()
    private var currentPoint = PointF()
    private var drawing = false
    private var pendingTextAt: PointF? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    fun setBitmap(bitmap: Bitmap) {
        base = bitmap
        pixelated = null
        ops.clear()
        bitmapHistory.clear()
        requestLayout()
        invalidate()
        onChange?.invoke()
    }

    fun currentBitmap(): Bitmap? = base

    fun undo() {
        if (ops.isNotEmpty()) {
            ops.removeAt(ops.size - 1)
            invalidate()
            onChange?.invoke()
            return
        }
        if (bitmapHistory.isNotEmpty()) {
            base?.recycle()
            base = bitmapHistory.removeAt(bitmapHistory.size - 1)
            pixelated = null
            requestLayout()
            invalidate()
            onChange?.invoke()
        }
    }

    fun addLabel(text: String) {
        val at = pendingTextAt ?: return
        val b = base ?: return
        val size = max(14f, b.width / 22f)
        ops.add(Op.Label(PointF(at.x, at.y), text, color, size))
        pendingTextAt = null
        invalidate()
        onChange?.invoke()
    }

    fun applyCrop(): Boolean {
        val b = base ?: return false
        val r = cropRect?.let { RectF(it) } ?: return false
        if (r.width() < 16 || r.height() < 16) return false
        val rect = Rect(
            r.left.toInt().coerceIn(0, b.width - 1),
            r.top.toInt().coerceIn(0, b.height - 1),
            r.right.toInt().coerceIn(1, b.width),
            r.bottom.toInt().coerceIn(1, b.height)
        )
        if (rect.width() < 8 || rect.height() < 8) return false
        val cropped = Bitmap.createBitmap(b, rect.left, rect.top, rect.width(), rect.height())
        bitmapHistory.add(b)
        base = cropped
        pixelated = null
        ops.clear()
        cropRect = null
        requestLayout()
        invalidate()
        onChange?.invoke()
        return true
    }

    fun hasCropSelection(): Boolean = (cropRect?.width() ?: 0f) > 8f

    /** Renders base + annotations at full resolution. */
    fun flatten(): Bitmap? {
        val b = base ?: return null
        val out = b.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val m = Matrix1to1
        for (op in ops) {
            when (op) {
                is Op.Arrow -> drawArrow(canvas, op.start, op.end, op.color, op.width, m)
                is Op.Box -> {
                    paint.color = op.color
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = op.width
                    paint.strokeCap = Paint.Cap.ROUND
                    canvas.drawRect(op.rect, paint)
                }
                is Op.Circle -> {
                    paint.color = op.color
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = op.width
                    canvas.drawOval(op.rect, paint)
                }
                is Op.Label -> {
                    paint.color = op.color
                    paint.style = Paint.Style.FILL
                    paint.textSize = op.size
                    canvas.drawText(op.text, op.at.x, op.at.y, paint)
                }
                is Op.Blur -> {
                    val px = pixelatedOf(b)
                    canvas.save()
                    canvas.clipRect(op.rect)
                    canvas.drawBitmap(px, null, RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), bitmapPaint)
                    canvas.restore()
                }
            }
        }
        return out
    }

    // ---------------------------------------------------------------- drawing

    private fun pixelatedOf(source: Bitmap): Bitmap {
        val cached = pixelated
        if (cached != null) return cached
        val block = max(8, source.width / 90)
        val small = Bitmap.createBitmap(
            max(1, source.width / block),
            max(1, source.height / block),
            Bitmap.Config.ARGB_8888
        )
        val c1 = Canvas(small)
        c1.drawBitmap(source, null, RectF(0f, 0f, small.width.toFloat(), small.height.toFloat()), bitmapPaint)
        val big = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val c2 = Canvas(big)
        c2.drawBitmap(small, null, RectF(0f, 0f, source.width.toFloat(), source.height.toFloat()), bitmapPaint)
        pixelated = big
        return big
    }

    private object Matrix1to1 {
        val scale = 1f
        val dx = 0f
        val dy = 0f
    }

    private fun drawArrow(canvas: Canvas, s: PointF, e: PointF, color: Int, width: Float, m: Any) {
        val scaleFactor = if (m === Matrix1to1) 1f else 1f
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width * scaleFactor
        paint.strokeCap = Paint.Cap.ROUND
        val dx = e.x - s.x
        val dy = e.y - s.y
        val len = hypot(dx, dy)
        if (len < 1f) return
        val headLen = max(width * 3.2f, 14f * scaleFactor)
        val ux = dx / len
        val uy = dy / len
        val baseX = e.x - ux * headLen
        val baseY = e.y - uy * headLen
        canvas.drawLine(s.x, s.y, baseX, baseY, paint)

        paint.style = Paint.Style.FILL
        val angle = atan2(dy.toDouble(), dx.toDouble())
        val head = Path()
        head.moveTo(e.x, e.y)
        val spread = Math.PI / 7
        head.lineTo(
            (baseX + cos(angle + spread) * headLen * 0.55).toFloat(),
            (baseY + sin(angle + spread) * headLen * 0.55).toFloat()
        )
        head.lineTo(
            (baseX + cos(angle - spread) * headLen * 0.55).toFloat(),
            (baseY + sin(angle - spread) * headLen * 0.55).toFloat()
        )
        head.close()
        canvas.drawPath(head, paint)
    }

    private fun toBitmap(p: PointF): PointF = PointF((p.x - offsetX) / scale, (p.y - offsetY) / scale)
    private fun toView(x: Float, y: Float): PointF = PointF(offsetX + x * scale, offsetY + y * scale)

    private fun fit() {
        val b = base ?: return
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0f || vh <= 0f) return
        scale = minOf(vw / b.width, vh / b.height)
        offsetX = (vw - b.width * scale) / 2f
        offsetY = (vh - b.height * scale) / 2f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val b = base ?: return
        fit()
        val dest = RectF(offsetX, offsetY, offsetX + b.width * scale, offsetY + b.height * scale)
        canvas.drawBitmap(b, null, dest, bitmapPaint)

        for (op in ops) {
            when (op) {
                is Op.Arrow -> {
                    val s = toView(op.start.x, op.start.y)
                    val e = toView(op.end.x, op.end.y)
                    drawArrow(canvas, s, e, op.color, op.width * scale, this)
                }
                is Op.Box -> {
                    paint.color = op.color
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = op.width * scale
                    paint.strokeCap = Paint.Cap.ROUND
                    canvas.drawRect(viewRect(op.rect), paint)
                }
                is Op.Circle -> {
                    paint.color = op.color
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = op.width * scale
                    canvas.drawOval(viewRect(op.rect), paint)
                }
                is Op.Label -> {
                    paint.color = op.color
                    paint.style = Paint.Style.FILL
                    paint.textSize = op.size * scale
                    val at = toView(op.at.x, op.at.y)
                    canvas.drawText(op.text, at.x, at.y, paint)
                }
                is Op.Blur -> {
                    val px = pixelatedOf(b)
                    canvas.save()
                    canvas.clipRect(viewRect(op.rect))
                    canvas.drawBitmap(px, null, dest, bitmapPaint)
                    canvas.restore()
                }
            }
        }

        if (drawing && tool != Tool.CROP) drawInProgress(canvas)

        cropRect?.let { r ->
            val vr = viewRect(r)
            paint.color = 0xCC000000.toInt()
            paint.style = Paint.Style.FILL
            canvas.drawRect(0f, 0f, width.toFloat(), vr.top, paint)
            canvas.drawRect(0f, vr.bottom, width.toFloat(), height.toFloat(), paint)
            canvas.drawRect(0f, vr.top, vr.left, vr.bottom, paint)
            canvas.drawRect(vr.right, vr.top, width.toFloat(), vr.bottom, paint)
            paint.color = Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = Ui.dp(context, 2).toFloat()
            canvas.drawRect(vr, paint)
        }
    }

    private fun viewRect(r: RectF): RectF {
        val a = toView(r.left, r.top)
        val b = toView(r.right, r.bottom)
        return RectF(a.x, a.y, b.x, b.y)
    }

    private fun drawInProgress(canvas: Canvas) {
        val s = toView(startPoint.x, startPoint.y)
        val e = toView(currentPoint.x, currentPoint.y)
        when (tool) {
            Tool.ARROW -> drawArrow(canvas, s, e, color, strokeWidth * scale, this)
            Tool.RECT -> {
                paint.color = color
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeWidth * scale
                canvas.drawRect(RectF(minOf(s.x, e.x), minOf(s.y, e.y), maxOf(s.x, e.x), maxOf(s.y, e.y)), paint)
            }
            Tool.CIRCLE -> {
                paint.color = color
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeWidth * scale
                canvas.drawOval(RectF(minOf(s.x, e.x), minOf(s.y, e.y), maxOf(s.x, e.x), maxOf(s.y, e.y)), paint)
            }
            Tool.BLUR -> {
                val b = base ?: return
                val px = pixelatedOf(b)
                val dest = RectF(offsetX, offsetY, offsetX + b.width * scale, offsetY + b.height * scale)
                canvas.save()
                canvas.clipRect(RectF(minOf(s.x, e.x), minOf(s.y, e.y), maxOf(s.x, e.x), maxOf(s.y, e.y)))
                canvas.drawBitmap(px, null, dest, bitmapPaint)
                canvas.restore()
            }
            else -> {}
        }
    }

    // ---------------------------------------------------------------- touch

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val p = toBitmap(PointF(event.x, event.y))
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startPoint = p
                currentPoint = p
                drawing = true
                if (tool == Tool.CROP) cropRect = RectF(p.x, p.y, p.x, p.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                currentPoint = p
                if (tool == Tool.CROP) {
                    cropRect = RectF(
                        minOf(startPoint.x, p.x), minOf(startPoint.y, p.y),
                        maxOf(startPoint.x, p.x), maxOf(startPoint.y, p.y)
                    )
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                drawing = false
                finishGesture(p)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun finishGesture(end: PointF) {
        val dx = end.x - startPoint.x
        val dy = end.y - startPoint.y
        val distance = hypot(dx, dy)
        when (tool) {
            Tool.ARROW -> if (distance > 12f) {
                ops.add(Op.Arrow(PointF(startPoint.x, startPoint.y), PointF(end.x, end.y), color, strokeWidth))
                onChange?.invoke()
            }
            Tool.RECT -> if (distance > 12f) {
                ops.add(
                    Op.Box(
                        RectF(
                            minOf(startPoint.x, end.x), minOf(startPoint.y, end.y),
                            maxOf(startPoint.x, end.x), maxOf(startPoint.y, end.y)
                        ), color, strokeWidth
                    )
                )
                onChange?.invoke()
            }
            Tool.CIRCLE -> if (distance > 12f) {
                ops.add(
                    Op.Circle(
                        RectF(
                            minOf(startPoint.x, end.x), minOf(startPoint.y, end.y),
                            maxOf(startPoint.x, end.x), maxOf(startPoint.y, end.y)
                        ), color, strokeWidth
                    )
                )
                onChange?.invoke()
            }
            Tool.BLUR -> if (distance > 12f) {
                ops.add(
                    Op.Blur(
                        RectF(
                            minOf(startPoint.x, end.x), minOf(startPoint.y, end.y),
                            maxOf(startPoint.x, end.x), maxOf(startPoint.y, end.y)
                        )
                    )
                )
                onChange?.invoke()
            }
            Tool.TEXT -> {
                pendingTextAt = PointF(end.x, end.y)
                onTextRequested?.invoke(end.x, end.y)
            }
            Tool.CROP -> Unit
        }
    }
}
