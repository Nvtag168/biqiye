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
class SelfCheckActivity : Activity() {

    private val sampleCodePoints = intArrayOf(0x182E, 0x1823, 0x1829, 0x182D, 0x1823, 0x182F)

    /** 整词样例：只放已经用键序自检验证过的四个词，孤立单字不显示（会变形，看着像乱码）。 */
    private val wordSamples: List<Pair<String, String>> = listOf(
        "mongol" to codePoints(0x182E, 0x1823, 0x1829, 0x182D, 0x1823, 0x182F),
        "biqiye" to codePoints(0x182A, 0x1822, 0x1834, 0x1822, 0x1836, 0x1821),
        "bayan" to codePoints(0x182A, 0x1820, 0x1836, 0x1820, 0x1828),
        "sain" to codePoints(0x1830, 0x1820, 0x1822, 0x1828)
    )

    private fun codePoints(vararg cps: Int): String = buildString {
        cps.forEach { appendCodePoint(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_self_check)

        val fontAsset = com.ren.biqiye.ime.MongolFont.ASSET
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
            "字体：Biqiye Sans Regular（由 Noto Sans Mongolian 派生，SIL OFL 1.1）"

        val fontState = findViewById<TextView>(R.id.fontState)
        val sampleText = findViewById<TextView>(R.id.sampleText)
        sampleText.text = sample

        if (tf != null) {
            fontState.text = "加载：成功 · 已用内置字体渲染下方样例（未使用系统字体）"
            fontState.setTextColor(Color.rgb(0x2E, 0x6B, 0x3A))
            sampleText.typeface = tf
        } else {
            fontState.text = "加载：失败 → ${error ?: "未知错误"}"
            fontState.setTextColor(Color.rgb(0xB0, 0x2A, 0x1E))
        }

        val size = runCatching { assets.openFd(fontAsset).use { it.length } }.getOrNull()
        findViewById<TextView>(R.id.fontFile).text =
            "路径：assets/$fontAsset" + (size?.let { " · $it 字节" } ?: "")

        val row = findViewById<LinearLayout>(R.id.wordList)
        row.removeAllViews()
        wordSamples.forEach { (latin, word) ->
            row.addView(buildWordRow(latin, word, tf))
        }

        findViewById<TextView>(R.id.systemHint).text = systemHintText(sample)

        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }
    }

    private fun buildWordRow(latin: String, word: String, typeface: Typeface?): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        row.addView(TextView(this).apply {
            text = word
            textSize = 30f
            this.typeface = typeface
            setTextColor(Color.rgb(0x24, 0x1F, 0x1B))
        })
        val hasGlyph = paintFor(typeface).hasGlyph(word)
        row.addView(TextView(this).apply {
            text = "  $latin · " + (if (hasGlyph) "有字形" else "缺字形")
            textSize = 11f
            setTextColor(if (hasGlyph) Color.rgb(0x2E, 0x6B, 0x3A) else Color.rgb(0xB0, 0x2A, 0x1E))
        })
        return row
    }

    private fun systemHintText(sample: String): String {
        val systemHasGlyph = paintFor(null).hasGlyph(sample)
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

