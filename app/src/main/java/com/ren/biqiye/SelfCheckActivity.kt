package com.ren.biqiye

import android.app.Activity
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 自检页：只用内置字体渲染一段蒙古文，并报告字体是否加载成功。
 * 样例字符串的码位取自交接文档的验收条款（mongol → ᠮᠣᠩᠭᠣᠯ），
 * 这里只做字形渲染检查，不参与输入映射。
 */
class SelfCheckActivity : IceActivity() {

    private val sampleCodePoints = intArrayOf(0x182E, 0x1823, 0x1829, 0x182D, 0x1823, 0x182F)

    /** 整词样例：只放已经用键序自检验证过的四个词，孤立单字不显示（会变形，看着像乱码）。
     *  标签是**蒙科立键序**（按物理键写），不是拉丁转写：mongol = m c N g c l、biqiye = b i q i y e。 */
    private val wordSamples: List<Pair<String, String>> = listOf(
        "m c N g c l" to codePoints(0x182E, 0x1823, 0x1829, 0x182D, 0x1823, 0x182F),
        "b i q i y e" to codePoints(0x182A, 0x1822, 0x1834, 0x1822, 0x1836, 0x1821),
        "b a y a n" to codePoints(0x182A, 0x1820, 0x1836, 0x1820, 0x1828),
        "s a i n" to codePoints(0x1830, 0x1820, 0x1822, 0x1828)
    )

    private fun codePoints(vararg cps: Int): String = buildString {
        cps.forEach { appendCodePoint(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_self_check)
        findViewById<android.view.ViewGroup>(android.R.id.content).fitsSystemWindows=true

        val brush=options().getBoolean("brush",true)
        val fontAsset=if(brush)com.ren.biqiye.ime.MongolFont.BRUSH else com.ren.biqiye.ime.MongolFont.ASSET
        val sample = buildString { sampleCodePoints.forEach { appendCodePoint(it) } }

        var typeface: Typeface? = null
        var error: String? = null
        try {
            typeface = com.ren.biqiye.ime.MongolFont.typeface(this)
        } catch (e: Exception) {
            error = e.message
        }
        val tf = typeface

        findViewById<TextView>(R.id.fontName).text =
            (if(brush)"Biqiye Brush 1.0" else "Noto Sans Mongolian 3.103")+" · SIL OFL 1.1\n" +
                "资产：$fontAsset\n" +
                "轻点「分隔」即可手动插入 MVS。"

        val fontState = findViewById<TextView>(R.id.fontState)
        val sampleText = findViewById<TextView>(R.id.sampleText)
        sampleText.text = sample

        if (tf != null) {
            fontState.text = "加载：成功 · 已用内置字体渲染下方样例（未使用系统字体）"
            fontState.setTextColor(getColor(R.color.ink))
            sampleText.typeface = tf
        } else {
            fontState.text = "加载：失败 → ${error ?: "未知错误"}"
            fontState.setTextColor(getColor(R.color.ink))
        }

        val size = runCatching { assets.openFd(fontAsset).use { it.length } }.getOrNull()
        findViewById<TextView>(R.id.fontFile).text =
            "路径：assets/$fontAsset" + (size?.let { " · $it 字节" } ?: "")

        val row = findViewById<LinearLayout>(R.id.wordList)
        row.removeAllViews()
        row.addView(label("Y 分写",14))
        row.addView(label("ᠪᠡᠶ᠎ᠡ    ᠠᠶ᠎ᠠ    ᠠᠪᠢᠶ᠎ᠠ",31).apply{
            this.typeface=tf
            setPadding(0,dp(6),0,dp(14))
        })
        wordSamples.forEach { (keys, word) ->
            row.addView(buildWordRow(keys, word, tf))
        }

        findViewById<TextView>(R.id.systemHint).text = systemHintText(sample)

        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }
    }

    private fun buildWordRow(keys: String, word: String, typeface: Typeface?): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        row.addView(TextView(this).apply {
            text = word
            textSize = 30f
            this.typeface = typeface
            setTextColor(getColor(R.color.ink))
        })
        val hasGlyph = word.filter{it.code>=0x1820}.all{paintFor(typeface).hasGlyph(it.toString())}
        row.addView(TextView(this).apply {
            text = "  键序 $keys · " + (if (hasGlyph) "有字形" else "缺字形")
            textSize = 11f
            setTextColor(if (hasGlyph) getColor(R.color.ink) else getColor(R.color.ink))
        })
        return row
    }

    private fun systemHintText(sample: String): String {
        val systemHasGlyph = sample.filter{it.code>=0x1820}.all{paintFor(null).hasGlyph(it.toString())}
        val head = if (systemHasGlyph) {
            "系统字体：含蒙古文字形，上屏后应能连写显示。"
        } else {
            "系统字体：缺蒙古文字形，上屏后在其他 App 里可能显示方框 —— 这取决于系统/接收方字体，不由本输入法控制。"
        }
        return "$head\n该检查只看字形覆盖；连写形态由系统文本渲染（OpenType 蒙古文 shaping）决定。"
    }

    private fun paintFor(typeface: Typeface?): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = 48f
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
