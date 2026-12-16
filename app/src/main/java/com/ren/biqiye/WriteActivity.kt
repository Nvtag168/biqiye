package com.ren.biqiye

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.widget.FrameLayout

/**
 * 全屏书写页：一整页纸，字大好写。
 *
 * 和首页那张「本机试打」卡片的区别：
 *  - 字 30sp、行距 1.6、无卡片边框，除了顶部一条工具行，全屏都是书写区
 *  - 用 BiqiyeSans 渲染 —— 屏幕上看到的字形就是输入法打包的那套字形
 *    （别的 App 里怎么显示由那个 App 的字体决定，输入法管不了）
 *  - 键盘弹出时按 ime 高度补 padding，光标永远在可见区
 */
class WriteActivity : Activity() {

    private lateinit var input: EditText
    private lateinit var scroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_write)

        input = findViewById(R.id.writeInput)
        scroll = findViewById(R.id.writeScroll)

        runCatching {
            input.typeface = com.ren.biqiye.ime.MongolFont.typeface(this)
        }

        findViewById<TextView>(R.id.btnClear).setOnClickListener {
            if (input.text.isNullOrEmpty()) {
                Toast.makeText(this, "已经是空的了", Toast.LENGTH_SHORT).show()
            } else {
                input.setText("")
            }
        }

        findViewById<TextView>(R.id.btnCopy).setOnClickListener {
            val text = input.text?.toString().orEmpty()
            if (text.isEmpty()) {
                Toast.makeText(this, "还没有字可复制", Toast.LENGTH_SHORT).show()
            } else {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Biqiye", text))
                Toast.makeText(this, "已复制 ${text.length} 个字符", Toast.LENGTH_SHORT).show()
            }
        }

        setupInsets()

        input.requestFocus()
        input.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) scroll.post { scroll.smoothScrollTo(0, input.bottom) }
        }
    }

    /** targetSdk 36 强制 edge-to-edge：按状态栏和输入法实际高度补 padding，字不会被键盘和状态栏压住。 */
    private fun setupInsets() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val root = findViewById<FrameLayout>(R.id.writeRoot)
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            if (ime.bottom > 0) scroll.post { scroll.smoothScrollTo(0, input.bottom) }
            insets
        }
    }
}
