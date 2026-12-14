package com.easycasy11.shotkeys

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream

/** Full screen editor: annotate, blur, crop, save, share. */
class EditorActivity : Activity() {

    companion object {
        private const val EXTRA_PATH = "path"

        fun intentFor(context: Context, file: File): Intent =
            Intent(context, EditorActivity::class.java).putExtra(EXTRA_PATH, file.absolutePath)
    }

    private lateinit var t: Texts
    private lateinit var file: File
    private var editor: EditorView? = null
    private var savedOnce = false

    private val colors = intArrayOf(
        0xFFFF3B30.toInt(), // red
        0xFFFFC531.toInt(), // yellow
        0xFF34C759.toInt(), // green
        0xFF3B82F6.toInt(), // blue
        0xFFFFFFFF.toInt()  // white
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        t = textsOf(this)
        val path = intent.getStringExtra(EXTRA_PATH)
        val f = path?.let { File(it) }
        if (f == null || !f.exists()) {
            finish()
            return
        }
        file = f
        window.statusBarColor = 0xFF0B0D11.toInt()
        window.navigationBarColor = 0xFF0B0D11.toInt()
        buildUi()
    }

    private fun buildUi() {
        val bitmap = ShotStore.load(file)
        if (bitmap == null) {
            finish()
            return
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = if (t.isArabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        root.setBackgroundColor(0xFF0B0D11.toInt())

        root.addView(topBar())

        val holder = FrameLayout(this)
        val ev = EditorView(this)
        ev.onTextRequested = { _, _ -> askText() }
        holder.addView(ev, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        val holderLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        holder.layoutParams = holderLp
        root.addView(holder)

        root.addView(bottomBar(ev))
        setContentView(root)
        editor = ev
        ev.setBitmap(bitmap)
    }

    private fun topBar(): View {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(0xFF12161C.toInt())
        val pad = Ui.dp(this, 12)
        bar.setPadding(pad, Ui.dp(this, 10), pad, Ui.dp(this, 10))

        val close = iconButton("\u2715", t.close) { finish() }
        bar.addView(close)

        val title = Ui.textView(this, t.editorTitle, 15f, 0xFFF2F5F8.toInt(), true)
        val titleLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        titleLp.marginStart = Ui.dp(this, 10)
        titleLp.marginEnd = Ui.dp(this, 10)
        bar.addView(title, titleLp)

        bar.addView(smallText(t.undo, "undo") { editor?.undo() })
        bar.addView(Ui.spacer(this, 1))
        bar.addView(smallText(t.share, "share") { doShare() })
        bar.addView(Ui.spacer(this, 1))
        bar.addView(smallText(t.save, "save", filled = true) { doSave() })
        return bar
    }

    private fun smallText(label: String, tag: String, filled: Boolean = false, onClick: () -> Unit): TextView {
        val tv = Ui.textView(this, label, 13f, if (filled) Color.WHITE else 0xFFF2F5F8.toInt(), true)
        tv.gravity = Gravity.CENTER
        tv.background = if (filled) Ui.round(this, Ui.accent, 18) else Ui.round(this, 0x22FFFFFF, 18, 0x33FFFFFF, 1)
        tv.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8))
        tv.isClickable = true
        tv.contentDescription = tag
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun iconButton(glyph: String, label: String, onClick: () -> Unit): TextView {
        val tv = Ui.textView(this, glyph, 16f, 0xFFF2F5F8.toInt(), true)
        tv.gravity = Gravity.CENTER
        tv.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4))
        tv.isClickable = true
        tv.contentDescription = label
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun bottomBar(ev: EditorView): View {
        val wrap = LinearLayout(this)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.setBackgroundColor(0xFF12161C.toInt())

        // crop apply row (only visible while cropping)
        val cropRow = LinearLayout(this)
        cropRow.orientation = LinearLayout.HORIZONTAL
        cropRow.gravity = Gravity.CENTER
        cropRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), 0)
        val applyBtn = Ui.pill(this, t.applyCrop, true) {
            if (ev.applyCrop()) {
                Utils.toast(this, t.ok)
            }
        }
        applyBtn.contentDescription = "apply_crop"
        cropRow.addView(applyBtn)
        cropRow.visibility = View.GONE
        wrap.addView(cropRow)

        val scroll = HorizontalScrollView(this)
        val tools = LinearLayout(this)
        tools.orientation = LinearLayout.HORIZONTAL
        tools.gravity = Gravity.CENTER_VERTICAL
        tools.layoutDirection = if (t.isArabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        tools.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10))

        fun toolButton(label: String, tag: String, tool: EditorView.Tool) {
            val tv = Ui.textView(this, label, 13f, 0xFFF2F5F8.toInt(), true)
            tv.gravity = Gravity.CENTER
            tv.setPadding(Ui.dp(this, 14), Ui.dp(this, 9), Ui.dp(this, 14), Ui.dp(this, 9))
            tv.isClickable = true
            tv.contentDescription = tag
            val normal = Ui.round(this, 0x1AFFFFFF, 16, 0x22FFFFFF, 1)
            val active = Ui.round(this, Ui.accent, 16)
            tv.background = normal
            tv.setOnClickListener {
                ev.tool = tool
                for (i in 0 until tools.childCount) {
                    val child = tools.getChildAt(i)
                    if (child is TextView) child.background = normal
                }
                tv.background = active
                cropRow.visibility = if (tool == EditorView.Tool.CROP) View.VISIBLE else View.GONE
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = Ui.dp(this, 8)
            lp.marginStart = Ui.dp(this, 8)
            tools.addView(tv, lp)
        }

        toolButton(t.toolArrow, "tool_arrow", EditorView.Tool.ARROW)
        toolButton(t.toolRect, "tool_rect", EditorView.Tool.RECT)
        toolButton(t.toolCircle, "tool_circle", EditorView.Tool.CIRCLE)
        toolButton(t.toolText, "tool_text", EditorView.Tool.TEXT)
        toolButton(t.toolBlur, "tool_blur", EditorView.Tool.BLUR)
        toolButton(t.toolCrop, "tool_crop", EditorView.Tool.CROP)

        // colour swatches
        for (c in colors) {
            val dot = View(this)
            val bg = GradientDrawable()
            bg.shape = GradientDrawable.OVAL
            bg.setColor(c)
            bg.setStroke(Ui.dp(this, 2), if (c == Color.WHITE) 0x66FFFFFF else 0x33FFFFFF)
            dot.background = bg
            dot.isClickable = true
            dot.contentDescription = "color"
            val size = Ui.dp(this, 28)
            val lp = LinearLayout.LayoutParams(size, size)
            lp.marginEnd = Ui.dp(this, 8)
            lp.marginStart = Ui.dp(this, 8)
            dot.setOnClickListener { ev.color = c }
            tools.addView(dot, lp)
        }

        scroll.addView(tools)
        wrap.addView(scroll)
        return wrap
    }

    private fun askText() {
        val input = EditText(this)
        input.hint = t.textHint
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.setTextColor(0xFFF2F5F8.toInt())
        input.setHintTextColor(0xFF7A8494.toInt())
        val pad = Ui.dp(this, 16)
        input.setPadding(pad, pad, pad, pad)

        AlertDialog.Builder(this)
            .setTitle(t.toolText)
            .setView(input)
            .setPositiveButton(t.ok) { _, _ ->
                val value = input.text?.toString()?.trim().orEmpty()
                if (value.isNotEmpty()) editor?.addLabel(value)
            }
            .setNegativeButton(t.cancel, null)
            .show()
    }

    private fun doSave() {
        val ev = editor ?: return
        val flat = ev.flatten() ?: return
        try {
            FileOutputStream(file).use { out -> flat.compress(Bitmap.CompressFormat.PNG, 100, out) }
            val toDevice = ShotStore.saveToDeviceGallery(this, flat, file.name)
            savedOnce = true
            Utils.toast(this, if (toDevice) t.saved + " · " + t.savedToDevice else t.saved)
        } catch (e: Exception) {
            Utils.toast(this, t.saveFailed)
        }
    }

    private fun doShare() {
        val ev = editor ?: return
        val flat = ev.flatten() ?: return
        try {
            FileOutputStream(file).use { out -> flat.compress(Bitmap.CompressFormat.PNG, 100, out) }
            ShotStore.saveToDeviceGallery(this, flat, file.name)
            Utils.shareImage(this, file, t.shareTitle)
        } catch (e: Exception) {
            Utils.toast(this, t.saveFailed)
        }
    }

    override fun onBackPressed() {
        super.onBackPressed()
        finish()
    }
}
