package com.ren.biqiye

import android.content.Context

/**
 * 键盘的可调节项，存在 SharedPreferences 里，键盘服务每次弹出时读取。
 * 只放"改了就影响手感"的两个量：键盘高度、整体字号。
 */
object KbPrefs {

    private const val FILE = "biqiye_prefs"
    private const val KEY_HEIGHT = "kb_height_dp"
    private const val KEY_SCALE = "font_scale_pct"

    const val HEIGHT_MIN = 260
    const val HEIGHT_MAX = 460
    const val HEIGHT_STEP = 20
    const val HEIGHT_DEFAULT = 340

    const val SCALE_MIN = 100
    const val SCALE_MAX = 160
    const val SCALE_STEP = 5
    const val SCALE_DEFAULT = 115

    fun heightDp(context: Context): Int =
        prefs(context).getInt(KEY_HEIGHT, HEIGHT_DEFAULT).coerceIn(HEIGHT_MIN, HEIGHT_MAX)

    fun scalePct(context: Context): Int =
        prefs(context).getInt(KEY_SCALE, SCALE_DEFAULT).coerceIn(SCALE_MIN, SCALE_MAX)

    /** 1.00 ~ 1.60 */
    fun fontScale(context: Context): Float = scalePct(context) / 100f

    fun saveHeight(context: Context, dp: Int) {
        prefs(context).edit().putInt(KEY_HEIGHT, dp.coerceIn(HEIGHT_MIN, HEIGHT_MAX)).apply()
    }

    fun saveScale(context: Context, pct: Int) {
        prefs(context).edit().putInt(KEY_SCALE, pct.coerceIn(SCALE_MIN, SCALE_MAX)).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}