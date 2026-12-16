package com.ren.biqiye

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * 设置页：照微信输入法 / 豆包输入法的首页样式做成卡片式。
 * 功能四宫格：布局和显示（进调节页）、按键效果（说明）、字体自检、更新日志。
 * 不是键盘本体。
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<TextView>(R.id.versionLine).text =
            "蒙古文输入法 · " + versionName()

        findViewById<Button>(R.id.btnImeSettings).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, "系统没有输入法设置页，请手动进：设置 → 系统 → 语言与输入法", Toast.LENGTH_LONG).show()
            }
        }

        findViewById<Button>(R.id.btnSwitchIme).setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        findViewById<LinearLayout>(R.id.cardLayout).setOnClickListener {
            startActivity(Intent(this, TuneActivity::class.java))
        }

        findViewById<LinearLayout>(R.id.cardKeys).setOnClickListener {
            Toast.makeText(this, "26 键一键一字母；长按 n 出 ANG 那个字母（ᠩ）", Toast.LENGTH_LONG).show()
        }

        findViewById<LinearLayout>(R.id.cardSelfCheck).setOnClickListener {
            startActivity(Intent(this, SelfCheckActivity::class.java))
        }

        findViewById<LinearLayout>(R.id.cardChangelog).setOnClickListener {
            startActivity(Intent(this, ChangelogActivity::class.java))
        }

        findViewById<TextView>(R.id.btnWriteFull).setOnClickListener {
            startActivity(Intent(this, WriteActivity::class.java))
        }

        setupInsets()
        setupProbe()
    }

    /**
     * targetSdk 36 强制 edge-to-edge，页面会画到状态栏和输入法底下。
     * 这里按系统栏 + 输入法实际占的高度给 ScrollView 补 padding，输入框就不会被键盘盖住。
     */
    private fun setupInsets() {
        val scroll = findViewById<ScrollView>(R.id.rootScroll)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return // 老系统靠 adjustResize

        scroll.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            val probe = findViewById<EditText>(R.id.inputProbe)
            if (probe.hasFocus()) {
                scroll.post { scroll.smoothScrollTo(0, probe.bottom) }
            }
            insets
        }
    }

    /** 点进试打框时，把它滚到可见区域；同时把字体换成包里那套，试打框的字才和候选条一致。 */
    private fun setupProbe() {
        val scroll = findViewById<ScrollView>(R.id.rootScroll)
        val probe = findViewById<EditText>(R.id.inputProbe)
        runCatching {
            probe.typeface = com.ren.biqiye.ime.MongolFont.typeface(this)
        }
        probe.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) scroll.post { scroll.smoothScrollTo(0, probe.bottom) }
        }
    }

    private fun versionName(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    }.getOrDefault("")
}

