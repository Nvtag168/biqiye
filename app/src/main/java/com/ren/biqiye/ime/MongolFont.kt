package com.ren.biqiye.ime

import android.content.Context
import com.ren.biqiye.options

import android.graphics.Typeface
import android.util.Log

object MongolFont {
    /** 与 assets/fonts/NotoSansMongolian-Regular.ttf 对应，文件为上游 3.103（fontc 2.0.1 构建） */
    const val ASSET = "fonts/NotoSansMongolian-Regular.ttf"
    const val OFL_NOTICE = "OFL.txt"

    private const val TAG = "MongolFont"

    @Volatile
    private var cached: Typeface? = null

    @Volatile
    private var attempted = false

    /** 全局唯一的蒙古文 Typeface；加载失败会记日志并回落到系统字体，不会再静默。 */
    const val BRUSH="fonts/BiqiyeBrush.ttf"
    private var brush:Typeface?=null
    fun typeface(context: Context): Typeface {
        if(context.options().getBoolean("brush",true)){
            brush?.let{return it}
            runCatching{Typeface.createFromAsset(context.assets,BRUSH)}.getOrNull()?.let{brush=it;return it}
        }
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
