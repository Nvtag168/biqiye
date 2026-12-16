package com.ren.biqiye

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 更新日志页：跟其他几款 App 一样，一版一条，
 * 只展开最新一版，旧的点一下展开（再点收起）。
 */
class ChangelogActivity : Activity() {

    private val accent = Color.rgb(0x8C, 0x3B, 0x2E)
    private val ink = Color.rgb(0x24, 0x1F, 0x1B)
    private val inkSoft = Color.rgb(0x6B, 0x60, 0x55)

    /** 已经展开的版本号；默认只有最新一版。 */
    private val expanded = HashSet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_changelog)

        RELEASES.firstOrNull()?.let { expanded.add(it.version) }

        findViewById<TextView>(R.id.changelogHint).text =
            "当前 $CURRENT_VERSION · 只展开最新一版，旧的点一下展开"

        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }

        render()
    }

    private fun render() {
        val list = findViewById<LinearLayout>(R.id.releaseList)
        list.removeAllViews()
        RELEASES.forEach { release ->
            list.addView(buildReleaseBlock(release))
        }
    }

    private fun buildReleaseBlock(release: Release): LinearLayout {
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(14))
        }

        val head = TextView(this).apply {
            text = "${release.version} · ${release.date}"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accent)
            setPadding(0, dp(4), 0, dp(4))
        }
        head.setOnClickListener {
            if (expanded.contains(release.version)) expanded.remove(release.version)
            else expanded.add(release.version)
            render()
        }
        block.addView(head)

        if (expanded.contains(release.version)) {
            release.points.forEach { point ->
                block.addView(TextView(this).apply {
                    text = "· $point"
                    textSize = 12f
                    setTextColor(inkSoft)
                    setLineSpacing(dp(4).toFloat(), 1f)
                    setPadding(0, dp(2), 0, dp(2))
                })
            }
        } else {
            block.addView(TextView(this).apply {
                text = "· ${release.points.size} 条改动，点这一行展开"
                textSize = 12f
                setTextColor(Color.rgb(0x9A, 0x8F, 0x82))
                setPadding(0, dp(1), 0, dp(1))
            })
        }
        return block
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}