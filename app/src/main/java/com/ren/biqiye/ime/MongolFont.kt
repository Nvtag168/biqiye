package com.ren.biqiye.ime

import android.content.Context
import android.graphics.Typeface
import android.util.Log

/**
 * 蒙古文字体只在这一个地方定，所有要画蒙古文的地方都从这里取 Typeface：
 *  - 键盘键面（KeyboardView）
 *  - 草稿条 / 候选条（BiqiyeImeService）
 *  - 首页试打框（MainActivity）、全屏书写页（WriteActivity）、自检页（SelfCheckActivity）
 *
 * 为什么必须走同一个入口：以前三处各自 createFromAsset，任何一处失败就静默回落系统字体，
 * 于是同一串字在候选条和输入框里画成两个样子（一个带两点、一个不带）。
 *
 * 为什么需要自造字体：Noto Sans Mongolian 的 γ 收尾形（u182D.medV3 / fin / finV1）不带两点，
 * 「小 ᠪᠠᠭ᠎ᠠ」这类词画不出纸面上的两点。BiqiyeSans 由 Noto 2.001 派生（SIL OFL 1.1），
 * 改法见 tools\make_biqiye_font.py，重建命令：
 *   python tools\make_biqiye_font.py 1 app\src\main\assets\fonts\BiqiyeSans-Regular.ttf -140
 */
object MongolFont {
    const val ASSET = "fonts/BiqiyeSans-Regular.ttf"
    const val ASSET_OLD = "fonts/NotoSansMongolian-Regular.ttf"
    const val OFL_NOTICE = "docs/fonts/OFL.txt"

    private const val TAG = "MongolFont"

    @Volatile
    private var cached: Typeface? = null

    @Volatile
    private var attempted = false

    /** 全局唯一的蒙古文 Typeface；加载失败会记日志并回落到系统字体，不会再静默。 */
    fun typeface(context: Context): Typeface {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            if (!attempted) {
                attempted = true
                cached = runCatching {
                    Typeface.createFromAsset(context.applicationContext.assets, ASSET)
                }.onFailure {
                    Log.e(TAG, "蒙古文字体加载失败，回落到系统字体：$ASSET", it)
                }.getOrNull()
            }
        }
        return cached ?: Typeface.DEFAULT
    }
}