package com.easycasy11.shotkeys

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/**
 * Explains the system capture permission in plain words, then asks Android for it.
 * The result is handed to CaptureService, which does the actual capture.
 */
class CaptureActivity : Activity() {

    companion object {
        private const val REQ_CAPTURE = 501
        const val EXTRA_SCROLL = "scroll"

        fun intentForCapture(context: Context, fromService: Boolean): Intent =
            Intent(context, CaptureActivity::class.java).apply {
                if (!fromService) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
    }

    private lateinit var t: Texts

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        t = textsOf(this)
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = if (t.isArabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        root.setBackgroundColor(0xF20E1116.toInt())
        val pad = Ui.dp(this, 22)
        root.setPadding(pad, pad, pad, pad)
        root.gravity = Gravity.CENTER

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = Ui.round(this, 0xFF171B22.toInt(), 22, 0x26FFFFFF, 1)
        card.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20))

        card.addView(Ui.textView(this, t.permissionTitle, 18f, 0xFFF2F5F8.toInt(), true))
        val body = Ui.textView(this, t.permissionBody, 13.5f, 0xFF97A1B0.toInt())
        val bodyLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        bodyLp.topMargin = Ui.dp(this, 12)
        body.layoutParams = bodyLp
        card.addView(body)

        val go = Ui.pill(this, t.permissionContinue, true) { askSystem() }
        val goLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        goLp.topMargin = Ui.dp(this, 20)
        go.layoutParams = goLp
        card.addView(go)

        val later = Ui.pill(this, t.cancel, false) { finish() }
        val laterLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        laterLp.topMargin = Ui.dp(this, 10)
        later.layoutParams = laterLp
        card.addView(later)

        root.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        setContentView(root)
    }

    private fun askSystem() {
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), REQ_CAPTURE)
        } catch (e: Exception) {
            Utils.toast(this, t.captureFailed)
            finish()
        }
    }

    @Deprecated("Activity result is fine on this minSdk")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_CAPTURE) return
        if (resultCode != Activity.RESULT_OK || data == null) {
            Utils.toast(this, t.captureFailed)
            finish()
            return
        }
        try {
            val scroll = intent?.getBooleanExtra(EXTRA_SCROLL, false) == true
            val i = CaptureService.intent(this)
                .setAction(if (scroll) CaptureService.ACTION_SCROLL_CAPTURE else CaptureService.ACTION_PROJECTION)
                .putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                .putExtra(CaptureService.EXTRA_RESULT_DATA, data)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        } catch (e: Exception) {
            Utils.toast(this, t.captureFailed)
        }
        finish()
    }
}
