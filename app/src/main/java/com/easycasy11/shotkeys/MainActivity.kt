package com.easycasy11.shotkeys

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView

/** Home screen: capture, gallery, the three capture triggers, language and theme. */
class MainActivity : Activity() {

    private lateinit var t: Texts

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        t = textsOf(this)
        build()
        if (intent?.getBooleanExtra(EXTRA_SCROLL_TEST, false) == true) {
            try {
                startActivity(
                    CaptureActivity.intentForCapture(this, fromService = false)
                        .putExtra(CaptureActivity.EXTRA_SCROLL, true)
                )
            } catch (e: Exception) {
                Utils.toast(this, t.scrollFailed)
            }
        }
    }

    companion object {
        const val EXTRA_SCROLL_TEST = "scrolltest"
    }

    override fun onResume() {
        super.onResume()
        t = textsOf(this)
        build()
    }

    private fun build() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = if (t.isArabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        root.setBackgroundColor(Ui.bg(this))
        val side = Ui.dp(this, 16)
        root.setPadding(side, Ui.dp(this, 26), side, Ui.dp(this, 32))

        root.addView(header())
        root.addView(captureCard())
        root.addView(triggersCard())
        root.addView(permissionsCard())
        root.addView(languageCard())
        root.addView(themeCard())
        root.addView(scrollCard())
        root.addView(aboutCard())

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Ui.bg(this))
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun header(): View {
        val row = Ui.row(this)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = Ui.dp(this, 18)
        row.layoutParams = lp

        val icon = ImageView(this)
        icon.setImageResource(R.mipmap.ic_launcher)
        val size = Ui.dp(this, 52)
        val iconLp = LinearLayout.LayoutParams(size, size)
        iconLp.marginEnd = Ui.dp(this, 14)
        row.addView(icon, iconLp)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(Ui.textView(this, t.appName, 21f, Ui.text(this), true))
        col.addView(Ui.textView(this, t.tagline, 12.5f, Ui.muted(this)))
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun captureCard(): View {
        val card = Ui.cardBox(this)
        val big = Ui.textView(this, "\u25C9  " + t.capture, 17f, 0xFFFFFFFF.toInt(), true)
        big.gravity = Gravity.CENTER
        big.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18))
        big.background = Ui.round(this, Ui.accent, 20)
        big.isClickable = true
        big.contentDescription = "capture"
        big.setOnClickListener { startCapture() }
        card.addView(big, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        card.addView(Ui.body(this, t.captureHint))

        val gallery = Ui.pill(this, t.gallery, false) {
            startActivity(Intent(this, GalleryActivity::class.java))
        }
        val gLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        gLp.topMargin = Ui.dp(this, 12)
        gallery.layoutParams = gLp
        gallery.contentDescription = "gallery"
        card.addView(gallery)
        return card
    }

    private fun triggersCard(): View {
        val card = Ui.cardBox(this)
        card.addView(Ui.title(this, t.settingsTitle))

        val floatingRow = Ui.row(this)
        val fCol = LinearLayout(this)
        fCol.orientation = LinearLayout.VERTICAL
        fCol.addView(Ui.title(this, t.floatingTitle))
        fCol.addView(Ui.body(this, t.floatingDesc))
        val fLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        fLp.marginEnd = Ui.dp(this, 12)
        floatingRow.addView(fCol, fLp)
        floatingRow.addView(Ui.toggle(this, Prefs.floating(this)) { on ->
            if (on && !Settings.canDrawOverlays(this)) {
                Prefs.setFloating(this, false)
                Utils.toast(this, t.needOverlay)
                openOverlaySettings()
            } else {
                Prefs.setFloating(this, on)
                syncService()
            }
            refreshLater()
        })
        card.addView(floatingRow)

        val shakeRow = Ui.row(this)
        val sCol = LinearLayout(this)
        sCol.orientation = LinearLayout.VERTICAL
        sCol.addView(Ui.title(this, t.shakeTitle))
        sCol.addView(Ui.body(this, t.shakeDesc))
        val sLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        sLp.marginEnd = Ui.dp(this, 12)
        shakeRow.addView(sCol, sLp)
        shakeRow.addView(Ui.toggle(this, Prefs.shake(this)) { on ->
            Prefs.setShake(this, on)
            syncService()
            refreshLater()
        })
        val shLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        shLp.topMargin = Ui.dp(this, 16)
        shakeRow.layoutParams = shLp
        card.addView(shakeRow)

        val notifInfo = Ui.body(this, t.notifTitle + ": " + t.notifDesc)
        val nLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        nLp.topMargin = Ui.dp(this, 16)
        notifInfo.layoutParams = nLp
        card.addView(notifInfo)
        return card
    }

    private fun permissionsCard(): View {
        val card = Ui.cardBox(this)
        card.addView(Ui.title(this, t.overlayPermTitle))
        card.addView(Ui.body(this, t.overlayPermDesc))
        val granted = Settings.canDrawOverlays(this)
        card.addView(Ui.statusLine(this, if (granted) t.overlayGranted else t.overlayMissing, granted))
        if (!granted) {
            val btn = Ui.pill(this, t.grant, true) { openOverlaySettings() }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = Ui.dp(this, 14)
            btn.layoutParams = lp
            card.addView(btn)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            card.addView(Ui.statusLine(this, t.notifPermMissing, false))
            val btn = Ui.pill(this, t.notifPermButton, false) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = Ui.dp(this, 10)
            btn.layoutParams = lp
            card.addView(btn)
        }
        return card
    }

    private fun languageCard(): View {
        val card = Ui.cardBox(this)
        card.addView(Ui.title(this, t.langTitle))
        val row = Ui.row(this)
        row.layoutDirection = if (t.isArabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = Ui.dp(this, 14)
        row.layoutParams = lp
        val current = Prefs.lang(this)
        val arLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        arLp.marginEnd = Ui.dp(this, 8)
        row.addView(Ui.pill(this, t.arabic, current == "ar") {
            Prefs.setLang(this, "ar")
            refreshLater()
        }, arLp)
        val enLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        enLp.marginStart = Ui.dp(this, 8)
        row.addView(Ui.pill(this, t.english, current == "en") {
            Prefs.setLang(this, "en")
            refreshLater()
        }, enLp)
        card.addView(row)
        return card
    }

    private fun themeCard(): View {
        val card = Ui.cardBox(this)
        val row = Ui.row(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(Ui.title(this, t.themeTitle))
        col.addView(Ui.body(this, t.themeDesc))
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lp.marginEnd = Ui.dp(this, 12)
        row.addView(col, lp)
        row.addView(Ui.toggle(this, Prefs.dark(this)) { on ->
            Prefs.setDark(this, on)
            refreshLater()
        })
        card.addView(row)
        return card
    }

    private fun scrollCard(): View {
        val card = Ui.cardBox(this)
        card.addView(Ui.title(this, t.scrollTitle))
        card.addView(Ui.body(this, t.scrollDesc))
        val ready = ScrollingCapture.isAccessibilityEnabled(this)
        card.addView(Ui.statusLine(this, if (ready) t.scrollReady else t.scrollNotReady, ready))

        val enable = Ui.pill(this, t.scrollEnable, false) { openAccessibilitySettings() }
        val eLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        eLp.topMargin = Ui.dp(this, 12)
        enable.layoutParams = eLp
        enable.contentDescription = "scroll_enable"
        card.addView(enable)

        if (ready) {
            val start = Ui.pill(this, t.scrollStart, true) {
                ScrollingCapture.start(this)
                Utils.toast(this, t.scrollExplain)
                finish()
            }
            val sLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            sLp.topMargin = Ui.dp(this, 10)
            start.layoutParams = sLp
            start.contentDescription = "scroll_start"
            card.addView(start)
        }
        return card
    }

    private fun aboutCard(): View {
        val card = Ui.cardBox(this)
        card.addView(Ui.title(this, t.aboutTitle))
        card.addView(Ui.body(this, t.aboutDesc))
        val tg = Ui.row(this)
        val tgLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        tgLp.topMargin = Ui.dp(this, 16)
        tg.layoutParams = tgLp
        tg.background = Ui.round(this, if (Ui.isDark(this)) 0x1AFFFFFF else 0x11000000, 16, Ui.edge(this), 1)
        val tgPad = Ui.dp(this, 14)
        tg.setPadding(tgPad, tgPad, tgPad, tgPad)
        tg.isClickable = true
        tg.contentDescription = "telegram"
        val tgCol = LinearLayout(this)
        tgCol.orientation = LinearLayout.VERTICAL
        tgCol.addView(Ui.textView(this, t.telegramRow, 14f, Ui.text(this), true))
        tgCol.addView(Ui.textView(this, Links.TELEGRAM_LABEL, 12.5f, 0xFF7FB0FF.toInt()))
        tg.addView(tgCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tg.addView(Ui.textView(this, "\u2197", 18f, Ui.accent, true))
        tg.setOnClickListener { openTelegram() }
        card.addView(tg)

        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        val v = Ui.textView(this, "${t.versionLabel} $version", 12f, Ui.muted(this))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = Ui.dp(this, 12)
        v.layoutParams = lp
        card.addView(v)
        return card
    }

    // ---------------------------------------------------------------- actions

    private fun startCapture() {
        if (Prefs.serviceWanted(this) || Settings.canDrawOverlays(this)) {
            ensureService()
        }
        startActivity(CaptureActivity.intentForCapture(this, fromService = false))
    }

    private fun ensureService() {
        try {
            val i = CaptureService.intent(this).setAction(CaptureService.ACTION_START)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun syncService() {
        if (Prefs.serviceWanted(this)) {
            ensureService()
        } else {
            try {
                stopService(CaptureService.intent(this))
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    private fun refreshLater() {
        window.decorView.post { build() }
    }

    private fun openOverlaySettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } catch (e2: Exception) {
                Utils.toast(this, t.needOverlay)
            }
        }
    }

    private fun openTelegram() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Links.TELEGRAM_URL)))
        } catch (e: Exception) {
            Utils.toast(this, Links.TELEGRAM_URL)
        }
    }

    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (e: Exception) {
            Utils.toast(this, t.scrollEnable)
        }
    }
}
