package com.ren.biqiye.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.ren.biqiye.R

enum class KeyAction { CHAR, BACKSPACE, SPACE, ENTER, SETTINGS, COMMA, PERIOD, GLOBE, SWITCH }

data class KeySpec(
    val label: String,
    val action: KeyAction,
    val char: Char? = null,
    val longPressChar: Char? = null,
    val alt: Char? = null,
    val weight: Float = 1f,
    val accent: Boolean = false,
    var placeholder: Boolean = false,
    var mongol: String? = null,
    var mongolLong: String? = null
)

/**
 * 蒙古文键盘，全部自绘。键盘是 InputMethodService 里的一个 View，不是 Activity。
 *
 * 布局（v0.3.0 起，照微信输入法：数字作为顶行小标，不再单独占一行）：
 *   q w e r t y u i o p   （上方 1-0 小标，上滑出数字）
 *   a s d f g h j k l ⇄   （上方符号小标，上滑出符号）
 *   ⇧ z x c v b n m ⌫
 *   123 ᠂ 🌐 空格 ᠃ ⏎
 * 退格上滑 → 清空（红条「上滑清空」），长按 → 连续删除。
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onChar: ((Char) -> Unit)? = null
    var onLongPressChar: ((Char) -> Unit)? = null
    var onAltChar: ((Char) -> Unit)? = null
    var onBackspace: (() -> Unit)? = null
    var onSpace: (() -> Unit)? = null
    var onEnter: (() -> Unit)? = null
    var onSettings: (() -> Unit)? = null
    var onComma: (() -> Unit)? = null
    var onPeriod: (() -> Unit)? = null
    var onGlobe: (() -> Unit)? = null
    var onClearAll: (() -> Unit)? = null

    /** 长按出补充键：n → ᠩ（ANG，26 键里没有）。 */
    private val longPressMap = mapOf('n' to 'N')

    private var symbolMode = false
    private var boundTable: TranslitTable? = null

    private val rows = ArrayList<List<KeySpec>>()
    private val keyRects = ArrayList<List<RectF>>()
    private val fullWidthRows = HashSet<Int>()

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mongolPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mongolTinyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val spacePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clearTextPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var pressedKey: KeySpec? = null
    private var pressedRect: RectF? = null
    private var longPressFired = false
    private var repeatFired = false
    private var swipeUpFired = false
    private var clearArmed = false
    private var activePointerId = -1
    private var downY = 0f

    /** 用户在设置里调的字号倍率，1.00 ~ 1.60。 */
    private var fontScale = 1f

    private val longPressRunnable = Runnable {
        val key = pressedKey
        val long = key?.longPressChar
        if (long != null) {
            longPressFired = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLongPressChar?.invoke(long)
        }
    }

    /** 按住退格连续删除：先等一小段，再按固定节奏重复。 */
    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            val key = pressedKey
            if (key?.action != KeyAction.BACKSPACE) return
            repeatFired = true
            onBackspace?.invoke()
            postDelayed(this, BACKSPACE_REPEAT_MS)
        }
    }
    private val backspaceStartRunnable = Runnable {
        val key = pressedKey
        if (key?.action == KeyAction.BACKSPACE && !clearArmed) {
            onBackspace?.invoke()
            repeatFired = true
            postDelayed(backspaceRepeatRunnable, BACKSPACE_REPEAT_MS)
        }
    }

    private val padPx get() = dp(4f)
    private val gapPx get() = dp(5f)
    private val cornerPx get() = dp(9f)

    init {
        buildRows()

        bgPaint.color = context.getColor(R.color.kb_bg)
        keyPaint.color = context.getColor(R.color.kb_key)
        letterPaint.color = context.getColor(R.color.kb_text)
        letterPaint.textAlign = Paint.Align.CENTER
        letterPaint.textSize = sp(19f)
        smallPaint.color = context.getColor(R.color.kb_placeholder)
        smallPaint.textAlign = Paint.Align.CENTER
        smallPaint.textSize = sp(10f)
        mongolPaint.color = context.getColor(R.color.kb_text)
        mongolPaint.textAlign = Paint.Align.CENTER
        mongolPaint.textSize = sp(19f)
        val tf = MongolFont.typeface(context)
        mongolPaint.typeface = tf
        mongolTinyPaint.typeface = tf
        mongolTinyPaint.color = context.getColor(R.color.kb_placeholder)
        mongolTinyPaint.textAlign = Paint.Align.RIGHT
        mongolTinyPaint.textSize = sp(10f)
        spacePaint.color = context.getColor(R.color.kb_text)
        spacePaint.textAlign = Paint.Align.CENTER
        spacePaint.textSize = sp(13f)
        clearPaint.color = 0xFFE5484D.toInt()
        clearTextPaint.color = 0xFFFFFFFF.toInt()
        clearTextPaint.textAlign = Paint.Align.CENTER
        clearTextPaint.textSize = sp(14f)
    }

    private fun buildRows() {
        rows.clear()
        fullWidthRows.clear()
        if (!symbolMode) {
            val topAlt = "1234567890"
            rows.add("qwertyuiop".mapIndexed { i, c ->
                KeySpec(
                    label = c.toString(),
                    action = KeyAction.CHAR,
                    char = c,
                    alt = topAlt[i],
                    longPressChar = longPressMap[c]
                )
            })

            val midAlt = "-/:;()@?\""
            val middle = "asdfghjkl".mapIndexed { i, c ->
                KeySpec(
                    label = c.toString(),
                    action = KeyAction.CHAR,
                    char = c,
                    alt = midAlt[i],
                    longPressChar = longPressMap[c]
                )
            }.toMutableList()
            middle.add(KeySpec(label = "⇄", action = KeyAction.SWITCH))
            rows.add(middle)

            val botAlt = ".#!?,…"
            val bottomLetters = ArrayList<KeySpec>()
            bottomLetters.add(KeySpec(label = "⇧", action = KeyAction.SWITCH, weight = 1.2f))
            "zxcvbnm".forEachIndexed { i, c ->
                bottomLetters.add(
                    KeySpec(
                        label = c.toString(),
                        action = KeyAction.CHAR,
                        char = c,
                        alt = botAlt.getOrNull(i),
                        longPressChar = longPressMap[c]
                    )
                )
            }
            bottomLetters.add(KeySpec(label = "⌫", action = KeyAction.BACKSPACE, weight = 1.4f))
            rows.add(bottomLetters)
            fullWidthRows.add(2)

            rows.add(
                listOf(
                    KeySpec(label = "123", action = KeyAction.SWITCH, weight = 1.2f),
                    KeySpec(label = "᠂", action = KeyAction.COMMA, weight = 1f),
                    KeySpec(label = "🌐", action = KeyAction.GLOBE, weight = 1f),
                    KeySpec(label = "空格", action = KeyAction.SPACE, weight = 3.6f),
                    KeySpec(label = "᠃", action = KeyAction.PERIOD, weight = 1f),
                    KeySpec(label = "⏎", action = KeyAction.ENTER, weight = 1.4f, accent = true)
                )
            )
            fullWidthRows.add(3)
        } else {
            rows.add("1234567890".map {
                KeySpec(label = it.toString(), action = KeyAction.CHAR, char = it)
            })
            rows.add("!@#$%^&*()".map {
                KeySpec(label = it.toString(), action = KeyAction.CHAR, char = it)
            })
            val middle = "-_=+[]{};".map {
                KeySpec(label = it.toString(), action = KeyAction.CHAR, char = it)
            }.toMutableList()
            middle.add(KeySpec(label = "⇄", action = KeyAction.SWITCH))
            rows.add(middle)
            val bottomSymbols = ArrayList<KeySpec>()
            bottomSymbols.add(KeySpec(label = "ABC", action = KeyAction.SWITCH, weight = 1.2f))
            "'\"<>/?~".forEach { c ->
                bottomSymbols.add(KeySpec(label = c.toString(), action = KeyAction.CHAR, char = c))
            }
            bottomSymbols.add(KeySpec(label = "⌫", action = KeyAction.BACKSPACE, weight = 1.4f))
            rows.add(bottomSymbols)
            fullWidthRows.add(2)
            rows.add(
                listOf(
                    KeySpec(label = "123", action = KeyAction.SWITCH, weight = 1.2f),
                    KeySpec(label = "᠂", action = KeyAction.COMMA, weight = 1f),
                    KeySpec(label = "🌐", action = KeyAction.GLOBE, weight = 1f),
                    KeySpec(label = "空格", action = KeyAction.SPACE, weight = 3.6f),
                    KeySpec(label = "᠃", action = KeyAction.PERIOD, weight = 1f),
                    KeySpec(label = "⏎", action = KeyAction.ENTER, weight = 1.4f, accent = true)
                )
            )
            fullWidthRows.add(3)
        }
    }

    fun bindTable(table: TranslitTable) {
        boundTable = table
        bindRowChars(table)
    }

    private fun bindRowChars(table: TranslitTable) {
        rows.forEach { row ->
            row.forEach { key ->
                val entry = key.char?.let { table.entryFor(it.toString()) }
                key.placeholder = entry != null && entry.committedText == null
                key.mongol = entry?.committedText
                key.mongolLong = key.longPressChar
                    ?.let { table.entryFor(it.toString())?.committedText }
            }
        }
        invalidate()
    }

    /** 调节面板里改了字号后由输入法服务调用。 */
    fun applyFontScale(scale: Float) {
        fontScale = scale.coerceIn(1f, 1.6f)
        letterPaint.textSize = sp(19f * fontScale)
        mongolPaint.textSize = sp(19f * fontScale)
        mongolTinyPaint.textSize = sp(9f * fontScale)
        spacePaint.textSize = sp(14f * fontScale)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutKeys(w, h)
    }

    /** 十列网格排版：普通行按网格居中，功能行拉满宽度。 */
    private fun layoutKeys(width: Int, height: Int) {
        keyRects.clear()
        if (width <= 0 || height <= 0) return
        val rowCount = rows.size
        val rowHeight = (height - padPx * 2 - gapPx * (rowCount - 1)) / rowCount
        val gridUnit = (width - padPx * 2 - gapPx * 9) / 10f

        rows.forEachIndexed { rowIndex, row ->
            val top = padPx + rowIndex * (rowHeight + gapPx)
            val bottom = top + rowHeight
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            val isFull = fullWidthRows.contains(rowIndex)
            val unit = if (isFull) {
                (width - padPx * 2 - gapPx * (row.size - 1)) / totalWeight
            } else {
                gridUnit
            }
            val rowWidth = unit * totalWeight + gapPx * (row.size - 1)
            var x = if (isFull) padPx.toFloat() else (width - rowWidth) / 2f

            val rects = ArrayList<RectF>(row.size)
            row.forEach { key ->
                val w = unit * key.weight
                rects.add(RectF(x, top, x + w, bottom))
                x += w + gapPx
            }
            keyRects.add(rects)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (keyRects.isEmpty()) layoutKeys(width, height)
        canvas.drawColor(bgPaint.color)

        val radius = cornerPx
        keyRects.forEachIndexed { rowIndex, rects ->
            val row = rows[rowIndex]
            rects.forEachIndexed { keyIndex, rect ->
                val key = row[keyIndex]
                keyPaint.color = when {
                    key === pressedKey && pressedRect === rect -> context.getColor(R.color.kb_key_pressed)
                    key.accent -> context.getColor(R.color.kb_enter)
                    else -> context.getColor(R.color.kb_key)
                }
                canvas.drawRoundRect(rect, radius, radius, keyPaint)

                val centerX = rect.centerX()
                val centerY = rect.centerY()
                val letter = key.label
                val mongol = key.mongol
                // 顶行数字小标、第二行符号小标
                if (key.alt != null && key.action == KeyAction.CHAR && !key.placeholder) {
                    canvas.drawText(key.alt.toString(), centerX, rect.top + dp(12f), smallPaint)
                }
                if (key.placeholder) {
                    canvas.drawText(letter, centerX, centerY - dp(2f), letterPaint)
                } else if (mongol != null && key.action == KeyAction.CHAR) {
                    // 键面上只有蒙古文字母，不叠拉丁小字；整字顺时针转 90° 竖着排
                    drawVerticalMongol(canvas, mongol, centerX, centerY, mongolPaint)
                    key.mongolLong?.let {
                        canvas.save()
                        canvas.translate(rect.right - dp(13f), rect.top + dp(15f * fontScale))
                        canvas.rotate(90f)
                        canvas.drawText(it, 0f, -(mongolTinyPaint.descent() + mongolTinyPaint.ascent()) / 2f, mongolTinyPaint)
                        canvas.restore()
                    }
                } else if (swipeUpFired && key === pressedKey && key.alt != null) {
                    // 上滑时键面预览备选字符
                    canvas.drawText(key.alt.toString(), centerX, centerY + dp(5f), letterPaint)
                } else {
                    drawLabel(canvas, letter, centerX, centerY, key.action)
                }
            }
        }

        if (clearArmed && pressedRect != null) {
            drawClearPopup(canvas, pressedRect!!)
        }
    }

    private fun drawClearPopup(canvas: Canvas, keyRect: RectF) {
        val w = dp(104f)
        val h = dp(40f)
        val cx = keyRect.centerX()
        val top = keyRect.top - h - dp(6f)
        val r = RectF(cx - w / 2f, top, cx + w / 2f, top + h)
        canvas.drawRoundRect(r, dp(12f), dp(12f), clearPaint)
        val baseline = r.centerY() - (clearTextPaint.descent() + clearTextPaint.ascent()) / 2f
        canvas.drawText("上滑清空", r.centerX(), baseline, clearTextPaint)
    }

    private fun drawLabel(canvas: Canvas, label: String, cx: Float, cy: Float, action: KeyAction) {
        val paint = when (action) {
            KeyAction.SPACE, KeyAction.ENTER, KeyAction.SETTINGS -> spacePaint
            else -> letterPaint
        }
        val baseline = cy - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(label, cx, baseline, paint)
    }

    /** 把蒙古文单字顺时针转 90°，像截图里那样竖着显示。 */
    private fun drawVerticalMongol(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(90f)
        val baseline = -(paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, 0f, baseline, paint)
        canvas.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                downY = event.y
                swipeUpFired = false
                clearArmed = false
                longPressFired = false
                repeatFired = false
                val hit = hitTest(event.x, event.y)
                if (hit != null) {
                    pressedKey = hit.first
                    pressedRect = hit.second
                    val key = hit.first
                    if (key.longPressChar != null) postDelayed(longPressRunnable, LONG_PRESS_DELAY_MS)
                    if (key.action == KeyAction.BACKSPACE) postDelayed(backspaceStartRunnable, BACKSPACE_START_MS)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx < 0) return true
                val y = event.getY(idx)
                val key = pressedKey ?: return true
                if (key.action == KeyAction.BACKSPACE) {
                    if (!clearArmed && downY - y > dp(26f)) {
                        clearArmed = true
                        removeCallbacks(backspaceStartRunnable)
                        removeCallbacks(backspaceRepeatRunnable)
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        invalidate()
                    }
                    return true
                }
                if (key.action == KeyAction.CHAR) {
                    if (!swipeUpFired && key.alt != null && downY - y > dp(24f)) {
                        swipeUpFired = true
                        removeCallbacks(longPressRunnable)
                        invalidate()
                    }
                    return true
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (event.getPointerId(event.actionIndex) != activePointerId) return true
                val key = pressedKey
                val wasSwipe = swipeUpFired
                val wasClear = clearArmed
                val wasLong = longPressFired
                val wasRepeat = repeatFired
                resetPress()
                if (key != null) {
                    when {
                        wasClear -> onClearAll?.invoke()
                        wasLong -> { /* 长按已在计时器里触发 */ }
                        wasRepeat -> { /* 连续删除已触发 */ }
                        wasSwipe && key.alt != null -> onAltChar?.invoke(key.alt)
                        key.action == KeyAction.CHAR -> key.char?.let { onChar?.invoke(it) }
                        else -> dispatch(key)
                    }
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                resetPress()
                return true
            }
        }
        return true
    }

    private fun dispatch(key: KeySpec) {
        when (key.action) {
            KeyAction.CHAR -> key.char?.let { onChar?.invoke(it) }
            KeyAction.BACKSPACE -> onBackspace?.invoke()
            KeyAction.SPACE -> onSpace?.invoke()
            KeyAction.ENTER -> onEnter?.invoke()
            KeyAction.SETTINGS -> onSettings?.invoke()
            KeyAction.COMMA -> onComma?.invoke()
            KeyAction.PERIOD -> onPeriod?.invoke()
            KeyAction.GLOBE -> onGlobe?.invoke()
            KeyAction.SWITCH -> switchLayer()
        }
    }

    private fun switchLayer() {
        symbolMode = !symbolMode
        buildRows()
        boundTable?.let { bindRowChars(it) }
        layoutKeys(width, height)
        invalidate()
    }

    private fun resetPress() {
        removeCallbacks(longPressRunnable)
        removeCallbacks(backspaceStartRunnable)
        removeCallbacks(backspaceRepeatRunnable)
        pressedKey = null
        pressedRect = null
        longPressFired = false
        repeatFired = false
        swipeUpFired = false
        clearArmed = false
        activePointerId = -1
        invalidate()
    }

    private fun hitTest(x: Float, y: Float): Pair<KeySpec, RectF>? {
        if (keyRects.isEmpty()) layoutKeys(width, height)
        // 命中区向外扩 2dp，正好吃掉键与键之间的缝，手指偏一点也能按上
        val slack = dp(2f)
        keyRects.forEachIndexed { rowIndex, rects ->
            rects.forEachIndexed { keyIndex, rect ->
                if (x >= rect.left - slack && x <= rect.right + slack &&
                    y >= rect.top - slack && y <= rect.bottom + slack
                ) return rows[rowIndex][keyIndex] to rect
            }
        }
        return null
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
    private fun sp(value: Float): Float = value * resources.displayMetrics.scaledDensity

    private companion object {
        const val LONG_PRESS_DELAY_MS = 460L
        const val BACKSPACE_START_MS = 350L
        const val BACKSPACE_REPEAT_MS = 55L
    }
}

