package com.easycasy11.shotkeys

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent

/**
 * Scrolling (long) screenshot — experimental.
 *
 * The accessibility service performs the swipe gestures (an app cannot inject
 * swipes into other apps any other way), while CaptureService grabs the frames.
 * Stitcher glues them together by finding the overlapping rows.
 */
class ShotAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: ShotAccessibilityService? = null

        fun swipeUp(): Boolean {
            val svc = instance ?: return false
            val metrics = svc.resources.displayMetrics
            val w = metrics.widthPixels.toFloat()
            val h = metrics.heightPixels.toFloat()
            val path = Path()
            path.moveTo(w / 2f, h * 0.72f)
            path.lineTo(w / 2f, h * 0.28f)
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 260))
                .build()
            return svc.dispatchGesture(gesture, null, null)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }
}

object ScrollingCapture {

    const val MAX_FRAMES = 6

    fun isAccessibilityEnabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 24) return false
        val expected = ComponentName(context, ShotAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            val name = splitter.next()
            if (name.equals(expected.flattenToString(), ignoreCase = true) ||
                name.equals(expected.flattenToShortString(), ignoreCase = true)
            ) {
                return true
            }
        }
        return ShotAccessibilityService.instance != null
    }

    /** Kicks off the scroll capture through the capture service. */
    fun start(context: Context) {
        try {
            val i = CaptureService.intent(context).setAction(CaptureService.ACTION_SCROLL_CAPTURE)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
        } catch (e: Exception) {
            Utils.toast(context, textsOf(context).scrollFailed)
        }
    }

    /**
     * Glues frames taken while the screen scrolled upwards.
     * Returns null when nothing sensible could be stitched.
     */
    fun stitch(frames: List<Bitmap>): Bitmap? {
        if (frames.isEmpty()) return null
        if (frames.size == 1) return frames[0]

        val first = frames[0]
        val width = first.width
        val height = first.height
        var result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(result).drawBitmap(first, 0f, 0f, null)
        var currentHeight = height
        var appended = 0

        for (index in 1 until frames.size) {
            val next = frames[index]
            if (next.width != width || next.height != height) break
            val shift = findShift(result, currentHeight, next, height) ?: break
            if (shift <= 4 || shift >= height - 4) break

            val addHeight = shift
            val newHeight = (currentHeight + addHeight).coerceAtMost(height * MAX_FRAMES)
            val grown = Bitmap.createBitmap(width, newHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(grown)
            canvas.drawBitmap(result, 0f, 0f, null)
            val src = Rect(0, height - shift, width, height)
            val dst = Rect(0, currentHeight, width, currentHeight + addHeight)
            canvas.drawBitmap(next, src, dst, null)
            result.recycle()
            result = grown
            currentHeight = newHeight
            appended++
            if (currentHeight >= height * MAX_FRAMES) break
        }

        return if (appended == 0) null else result
    }

    /**
     * Finds how many pixels the content moved between [previous] (height [prevHeight])
     * and [next]: next[0] should equal previous[shift].
     */
    private fun findShift(previous: Bitmap, prevHeight: Int, next: Bitmap, frameHeight: Int): Int? {
        val sampleRows = 60
        val sampleCols = 24
        val minShift = frameHeight / 20
        val maxShift = frameHeight - frameHeight / 6
        if (maxShift <= minShift) return null

        val prevSig = rowSignature(previous, prevHeight, sampleRows = 0, sampleCols = sampleCols)
        val nextSig = rowSignature(next, frameHeight, sampleRows = sampleRows, sampleCols = sampleCols)

        var bestShift = -1
        var bestScore = Long.MAX_VALUE
        var shift = minShift
        while (shift <= maxShift) {
            var score = 0L
            var y = 0
            while (y < sampleRows) {
                val prevRow = shift + y * (frameHeight / sampleRows)
                if (prevRow >= prevHeight) break
                score += kotlin.math.abs(prevSig[prevRow] - nextSig[y])
                y++
            }
            if (y > sampleRows / 2 && score < bestScore) {
                bestScore = score
                bestShift = shift
            }
            shift += 4
        }
        if (bestShift < 0) return null
        // refine around the coarse hit
        var refined = bestShift
        var refinedScore = bestScore
        var s = (bestShift - 6).coerceAtLeast(minShift)
        while (s <= (bestShift + 6).coerceAtMost(maxShift)) {
            var score = 0L
            var y = 0
            while (y < sampleRows) {
                val prevRow = s + y * (frameHeight / sampleRows)
                if (prevRow >= prevHeight) break
                score += kotlin.math.abs(prevSig[prevRow] - nextSig[y])
                y++
            }
            if (score < refinedScore) {
                refinedScore = score
                refined = s
            }
            s++
        }
        return refined
    }

    private fun rowSignature(bitmap: Bitmap, limit: Int, sampleRows: Int, sampleCols: Int): IntArray {
        val height = minOf(limit, bitmap.height)
        val sig = IntArray(height)
        val stepY = if (sampleRows > 0) maxOf(1, height / sampleRows) else maxOf(1, height / 240)
        val stepX = maxOf(1, bitmap.width / sampleCols)
        var y = 0
        while (y < height) {
            var sum = 0
            var count = 0
            var x = 0
            while (x < bitmap.width) {
                val c = bitmap.getPixel(x, y)
                sum += ((Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000)
                count++
                x += stepX
            }
            sig[y] = if (count > 0) sum / count else 0
            y += stepY
        }
        // fill gaps from the last sampled row so lookups are safe
        var last = 0
        for (i in sig.indices) {
            if (sig[i] != 0) last = sig[i] else sig[i] = last
        }
        return sig
    }
}
