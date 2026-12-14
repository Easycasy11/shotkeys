package com.easycasy11.shotkeys

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

/** Simple grid of saved screenshots. Tap opens the viewer. */
class GalleryActivity : Activity() {

    private lateinit var t: Texts
    private var shots: List<File> = emptyList()
    private var adapter: ShotAdapter? = null
    private lateinit var emptyView: TextView
    private lateinit var grid: GridView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        t = textsOf(this)
        build()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun build() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = if (t.isArabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        root.setBackgroundColor(Ui.bg(this))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        val pad = Ui.dp(this, 14)
        bar.setPadding(pad, Ui.dp(this, 14), pad, Ui.dp(this, 8))

        val back = Ui.textView(this, "\u2190", 20f, Ui.text(this), true)
        back.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 12), 0)
        back.isClickable = true
        back.setOnClickListener { finish() }
        bar.addView(back)

        bar.addView(Ui.textView(this, t.gallery, 20f, Ui.text(this), true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(bar)

        emptyView = Ui.textView(this, t.galleryEmpty, 14f, Ui.muted(this))
        emptyView.gravity = Gravity.CENTER
        emptyView.setPadding(Ui.dp(this, 28), Ui.dp(this, 60), Ui.dp(this, 28), 0)
        root.addView(emptyView)

        grid = GridView(this)
        grid.numColumns = 3
        grid.horizontalSpacing = Ui.dp(this, 4)
        grid.verticalSpacing = Ui.dp(this, 4)
        grid.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8))
        grid.setBackgroundColor(Ui.bg(this))
        adapter = ShotAdapter()
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, position, _ ->
            val f = shots.getOrNull(position) ?: return@setOnItemClickListener
            startActivity(ViewerActivity.intentFor(this, f))
        }
        grid.setOnItemLongClickListener { _, _, position, _ ->
            askDelete(shots.getOrNull(position) ?: return@setOnItemLongClickListener true)
            true
        }
        root.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
    }

    private fun reload() {
        shots = ShotStore.list(this)
        adapter?.notifyDataSetChanged()
        emptyView.visibility = if (shots.isEmpty()) View.VISIBLE else View.GONE
        grid.visibility = if (shots.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun askDelete(file: File) {
        AlertDialog.Builder(this)
            .setMessage(t.deleteAsk)
            .setPositiveButton(t.delete) { _, _ ->
                ShotStore.delete(file)
                Utils.toast(this, t.deleted)
                reload()
            }
            .setNegativeButton(t.cancel, null)
            .show()
    }

    private inner class ShotAdapter : BaseAdapter() {
        override fun getCount(): Int = shots.size
        override fun getItem(position: Int): Any = shots[position]
        override fun getItemId(position: Int): Long = shots[position].name.hashCode().toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val size = parent!!.width / 3
            val image = ImageView(this@GalleryActivity)
            image.layoutParams = ViewGroup.LayoutParams(size, size)
            image.scaleType = ImageView.ScaleType.CENTER_CROP
            image.setBackgroundColor(0xFF1B2028.toInt())
            val bitmap: Bitmap? = ShotStore.load(shots[position])
            if (bitmap != null) image.setImageBitmap(bitmap)
            return image
        }
    }
}

/** Full screen view of one screenshot with share, edit and delete. */
class ViewerActivity : Activity() {

    companion object {
        private const val EXTRA_PATH = "path"
        fun intentFor(context: Context, file: File): Intent =
            Intent(context, ViewerActivity::class.java).putExtra(EXTRA_PATH, file.absolutePath)
    }

    private lateinit var t: Texts
    private lateinit var file: File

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
        build()
    }

    private fun build() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = if (t.isArabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        root.setBackgroundColor(0xFF000000.toInt())

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        val pad = Ui.dp(this, 12)
        bar.setPadding(pad, Ui.dp(this, 12), pad, Ui.dp(this, 12))

        val back = Ui.textView(this, "\u2190", 20f, Color.WHITE, true)
        back.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 12), 0)
        back.isClickable = true
        back.setOnClickListener { finish() }
        bar.addView(back)
        bar.addView(Ui.spacer(this, 1), LinearLayout.LayoutParams(0, 1, 1f))

        fun action(label: String, tag: String, onClick: () -> Unit) {
            val tv = Ui.textView(this, label, 13f, Color.WHITE, true)
            tv.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8))
            tv.background = Ui.round(this, 0x33FFFFFF, 16)
            tv.isClickable = true
            tv.contentDescription = tag
            tv.setOnClickListener { onClick() }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = Ui.dp(this, 8)
            bar.addView(tv, lp)
        }

        action(t.toolText.let { t.editorTitle }, "edit") {
            startActivity(EditorActivity.intentFor(this, file))
        }
        action(t.share, "share") { Utils.shareImage(this, file, t.shareTitle) }
        action(t.delete, "delete") {
            AlertDialog.Builder(this)
                .setMessage(t.deleteAsk)
                .setPositiveButton(t.delete) { _, _ ->
                    ShotStore.delete(file)
                    finish()
                }
                .setNegativeButton(t.cancel, null)
                .show()
        }
        root.addView(bar)

        val image = ImageView(this)
        image.scaleType = ImageView.ScaleType.FIT_CENTER
        val bitmap = ShotStore.load(file)
        if (bitmap != null) image.setImageBitmap(bitmap)
        root.addView(image, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }
}
