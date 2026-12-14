package com.easycasy11.shotkeys

import android.content.Context

/** All settings live here. No network, no analytics. */
object Prefs {
    private const val FILE = "shotkeys"

    private const val K_LANG = "lang"
    private const val K_DARK = "dark"
    private const val K_FLOAT = "floating"
    private const val K_SHAKE = "shake"
    private const val K_BTN_Y = "btn_y"
    private const val K_BTN_EDGE = "btn_edge"
    private const val K_FIRST_RUN = "first_run_done"

    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun lang(c: Context): String = if (p(c).getString(K_LANG, "ar") == "en") "en" else "ar"

    fun setLang(c: Context, v: String) = p(c).edit().putString(K_LANG, if (v == "en") "en" else "ar").apply()

    fun dark(c: Context): Boolean = p(c).getBoolean(K_DARK, true)

    fun setDark(c: Context, v: Boolean) = p(c).edit().putBoolean(K_DARK, v).apply()

    /** floating capture button on/off */
    fun floating(c: Context): Boolean = p(c).getBoolean(K_FLOAT, false)

    fun setFloating(c: Context, v: Boolean) = p(c).edit().putBoolean(K_FLOAT, v).apply()

    /** shake to capture */
    fun shake(c: Context): Boolean = p(c).getBoolean(K_SHAKE, false)

    fun setShake(c: Context, v: Boolean) = p(c).edit().putBoolean(K_SHAKE, v).apply()

    fun btnPosY(c: Context): Float = p(c).getFloat(K_BTN_Y, 0.72f).coerceIn(0f, 1f)

    fun setBtnPosY(c: Context, v: Float) = p(c).edit().putFloat(K_BTN_Y, v.coerceIn(0f, 1f)).apply()

    fun btnEdge(c: Context): Int = p(c).getInt(K_BTN_EDGE, 1)

    fun setBtnEdge(c: Context, v: Int) = p(c).edit().putInt(K_BTN_EDGE, if (v == 0) 0 else 1).apply()

    /** true while the user wants the background service alive */
    fun serviceWanted(c: Context): Boolean = floating(c) || shake(c)

    fun setServiceWanted(c: Context, v: Boolean) {
        if (!v) {
            setFloating(c, false)
            setShake(c, false)
        }
    }
}
