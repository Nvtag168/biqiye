package com.ren.biqiye.ime

import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.ren.biqiye.KbPrefs
import com.ren.biqiye.R

/**
 * Biqiye v0.3 的输入法服务。
 *  - 键盘字母先进入组词草稿（setComposingText），顶部候选条按前缀给出整词候选。
 *  - 点候选词即上屏该整词，替换草稿。
 *  - 空格 / 回车 / 标点 / 数字会先把草稿落定再送出对应键。
 *  - 退格先删草稿最后一个字，草稿空了再发 KEYCODE_DEL；退格上滑清空整个草稿。
 */
class BiqiyeImeService : InputMethodService() {

    private var table: TranslitTable? = null
    @Volatile private var lexicon: Lexicon? = null
    private var candidateRow: LinearLayout? = null
    private var keyboardView: KeyboardView? = null
    private var frame: View? = null
    private var settingsPanel: View? = null
    private var tuneValue: TextView? = null

    /** 本词的草稿（组词中的蒙古文字母串）。 */
    private val draft = StringBuilder()
    private var currentCandidates: List<String> = emptyList()

    /** 与 currentCandidates 一一对应的词库原词（频次按它记，不按补全后的串记）。 */
    private var candidateBases: List<String> = emptyList()
    private var candidateViews: MutableList<TextView> = mutableListOf()
    private var fontScale = 1f

    private val mongolTypeface: Typeface get() = MongolFont.typeface(this)

    override fun onCreate() {
        super.onCreate()
        table = runCatching { TranslitTable.load(this) }
            .onFailure { Log.e(TAG, "translit.json 读取失败", it) }
            .getOrNull()
        WordFreq.init(this)
        // 27,609 词的 JSON 别在主线程解析，第一次弹键盘才不会卡
        Thread {
            val lex = runCatching { Lexicon.load(this) }
                .onFailure { Log.e(TAG, "words.json 读取失败", it) }
                .getOrNull()
            lexicon = lex
            android.os.Handler(mainLooper).post { refreshCandidates() }
            Log.i(TAG, "词库加载完成：${lex?.size ?: -1} 词")
        }.start()
        Log.i(TAG, "映射表加载：${table?.size ?: -1} 条")
    }

    override fun onCreateInputView(): View {
        val root = layoutInflater.inflate(R.layout.ime_keyboard, null)
        root.setPadding(0, 0, 0, dpToPx(48))
        root.setOnApplyWindowInsetsListener { v, insets ->
            val nav = if (android.os.Build.VERSION.SDK_INT >= 30) {
                insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
            } else {
                @Suppress("DEPRECATION")
                insets.systemWindowInsetBottom
            }
            val stripH = maxOf(nav + dpToPx(8), dpToPx(48))
            v.setPadding(0, 0, 0, stripH)
            insets
        }
        root.requestApplyInsets()
        candidateRow = root.findViewById(R.id.candidateRow)
        frame = root.findViewById(R.id.keyboardFrame)
        keyboardView = root.findViewById(R.id.keyboardView)
        settingsPanel = root.findViewById(R.id.settingsPanel)
        tuneValue = root.findViewById(R.id.imeTuneValue)

        val keyboard = keyboardView ?: return root
        val tableOrEmpty = table ?: runCatching { TranslitTable.load(this) }.getOrElse { TranslitTable.empty() }

        keyboard.bindTable(tableOrEmpty)
        keyboard.onChar = { c -> handleChar(c) }
        keyboard.onLongPressChar = { c -> handleChar(c) }
        keyboard.onAltChar = { c -> handleAlt(c) }
        keyboard.onBackspace = { handleBackspace() }
        keyboard.onClearAll = { handleClearAll() }
        keyboard.onSpace = { handleSpace() }
        keyboard.onEnter = { handleEnter() }
        keyboard.onSettings = { showSettingsPanel() }
        keyboard.onComma = { handlePunct("\u1802") }
        keyboard.onPeriod = { handlePunct("\u1803") }
        keyboard.onGlobe = { switchToNextInputMethodCompat() }

        setupSettingsPanel(root)
        applyTuning()
        renderCandidates()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        hideSettingsPanel()
        applyTuning()
    }

    // ---- 调节面板 ----

    private fun setupSettingsPanel(root: View) {
        root.findViewById<TextView>(R.id.btnImeSettings).setOnClickListener { showSettingsPanel() }
        root.findViewById<TextView>(R.id.btnSettingsDone).setOnClickListener { hideSettingsPanel() }

        root.findViewById<TextView>(R.id.btnHeightMinus).setOnClickListener { nudgeHeight(-KbPrefs.HEIGHT_STEP) }
        root.findViewById<TextView>(R.id.btnHeightPlus).setOnClickListener { nudgeHeight(KbPrefs.HEIGHT_STEP) }
        root.findViewById<TextView>(R.id.btnScaleMinus).setOnClickListener { nudgeScale(-KbPrefs.SCALE_STEP) }
        root.findViewById<TextView>(R.id.btnScalePlus).setOnClickListener { nudgeScale(KbPrefs.SCALE_STEP) }
        root.findViewById<TextView>(R.id.btnReset).setOnClickListener {
            KbPrefs.saveHeight(this, KbPrefs.HEIGHT_DEFAULT)
            KbPrefs.saveScale(this, KbPrefs.SCALE_DEFAULT)
            applyTuning()
            updateTuneValue()
        }
    }

    private fun nudgeHeight(delta: Int) {
        KbPrefs.saveHeight(this, KbPrefs.heightDp(this) + delta)
        setFrameHeightPx(dpToPx(KbPrefs.heightDp(this)))
        updateTuneValue()
    }

    private fun nudgeScale(delta: Int) {
        KbPrefs.saveScale(this, KbPrefs.scalePct(this) + delta)
        applyFontScale(KbPrefs.fontScale(this))
        updateTuneValue()
    }

    private fun showSettingsPanel() {
        keyboardView?.visibility = View.GONE
        settingsPanel?.visibility = View.VISIBLE
        updateTuneValue()
    }

    private fun hideSettingsPanel() {
        settingsPanel?.visibility = View.GONE
        keyboardView?.visibility = View.VISIBLE
    }

    private fun updateTuneValue() {
        tuneValue?.text = "${KbPrefs.heightDp(this)} dp · ${KbPrefs.scalePct(this)}%"
    }

    private fun applyTuning() {
        applyFontScale(KbPrefs.fontScale(this))
        setFrameHeightPx(dpToPx(KbPrefs.heightDp(this)))
        updateTuneValue()
        Log.i(TAG, "键盘高度=${KbPrefs.heightDp(this)}dp 字号=${KbPrefs.scalePct(this)}%")
    }

    private fun applyFontScale(scale: Float) {
        fontScale = scale
        keyboardView?.applyFontScale(scale)
        renderCandidates()
    }

    private fun setFrameHeightPx(px: Int) {
        val f = frame ?: return
        val lp = f.layoutParams ?: return
        if (lp.height != px) {
            lp.height = px
            f.layoutParams = lp
        }
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    private fun switchToNextInputMethodCompat() {
        val imm = getSystemService(android.view.inputmethod.InputMethodManager::class.java) ?: return
        val token = window?.window?.decorView?.windowToken ?: return
        runCatching { imm.switchToNextInputMethod(token, false) }
    }

    // ---- 输入与候选 ----

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        if (!restarting) {
            draft.setLength(0)
            currentCandidates = emptyList()
            renderCandidates()
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun handleChar(c: Char) {
        val text = table?.entryFor(c.toString())?.committedText
        if (text == null) {
            // 数字行、符号页：先把组词草稿落定，再原样上屏
            finishComposing()
            currentInputConnection?.commitText(c.toString(), 1)
            return
        }
        draft.append(text)
        currentInputConnection?.setComposingText(draft.toString(), 1)
        refreshCandidates()
        Log.d(TAG, "key $c 草稿长度=${draft.length}")
    }

    private fun handleAlt(c: Char) {
        finishComposing()
        currentInputConnection?.commitText(c.toString(), 1)
    }

    private fun refreshCandidates() {
        val lex = lexicon
        val typed = draft.toString()
        if (lex == null || typed.isEmpty()) {
            currentCandidates = emptyList()
            candidateBases = emptyList()
        } else {
            // 候选显示的就是点下去会上屏的文本：字母用手上敲的，词库里必要的变体符（MVS 等）照带
            val pairs = lex.candidates(typed, 12) { w -> WordFreq.count(w) }
                .map { base -> lex.complete(typed, base) to base }
                .distinctBy { it.first }
            currentCandidates = pairs.map { it.first }
            candidateBases = pairs.map { it.second }
        }
        renderCandidates()
        // 组词区直接显示「点下去会上屏的那串」：否则敲的时候是一种字形，点候选之后 MVS 一进来
        // 字又变成另一种，看起来像“确认之后字变了”。
        val preview = currentCandidates.firstOrNull() ?: draft.toString()
        if (preview.isNotEmpty()) currentInputConnection?.setComposingText(preview, 1)
    }

    private fun renderCandidates() {
        val row = candidateRow ?: return
        row.removeAllViews()
        candidateViews.clear()
        val tf = mongolTypeface
        val textSize = 20f * fontScale

        // 有候选：第一条高亮；没有候选但草稿非空：给一条"就按我敲的原样上屏"
        val chips = if (currentCandidates.isNotEmpty()) {
            currentCandidates
        } else if (draft.isNotEmpty()) {
            listOf(draft.toString())
        } else {
            emptyList()
        }

        chips.forEachIndexed { index, word ->
            val tv = TextView(this).apply {
                text = word
                setTypeface(tf)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, textSize)
                setLineSpacing(0f, 1f)
                // 蒙古文的点画在基线下方，超出字体 descent 的部分会被 View 裁掉，
                // 所以候选条上下留出余量（以前 4dp，两个点常常只剩一半）
                setPadding(dpToPx(14), dpToPx(10), dpToPx(14), dpToPx(10))
                includeFontPadding = true
                setTextColor(if (index == 0) 0xFFFFFFFF.toInt() else 0xFFE8E2DA.toInt())
                if (index == 0) setBackgroundColor(0xFF8C3B2E.toInt())
                gravity = Gravity.CENTER
                setOnClickListener {
                    if (currentCandidates.isEmpty()) finishComposing() else chooseCandidate(index)
                }
            }
            candidateViews.add(tv)
            if (index > 0) {
                val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(dpToPx(6), 1) }
                row.addView(spacer)
            }
            row.addView(tv)
        }

        val scroll = row.parent as? HorizontalScrollView
        scroll?.visibility = if (chips.isEmpty()) View.INVISIBLE else View.VISIBLE
        if (chips.isNotEmpty()) scroll?.scrollTo(0, 0)
    }

    private fun chooseCandidate(index: Int) {
        val ic = currentInputConnection ?: return
        val text = currentCandidates.getOrNull(index) ?: return
        val base = candidateBases.getOrNull(index) ?: text
        // commitText 会替换当前组词区，直接把整个候选词落定
        ic.commitText(text, 1)
        WordFreq.bump(base)
        draft.setLength(0)
        currentCandidates = emptyList()
        candidateBases = emptyList()
        renderCandidates()
        Log.d(TAG, "pick candidate → $text (base $base)")
    }

    /** 把组词草稿落定（结束组词），位置仍在词尾。 */
    private fun finishComposing() {
        val ic = currentInputConnection ?: return
        // 有候选就按第一候选落定，和组词区里预览的那串一致（MVS 才不会在最后一步丢掉）
        val text = currentCandidates.firstOrNull()
        val base = candidateBases.firstOrNull()
        if (text != null) {
            ic.commitText(text, 1)
            WordFreq.bump(base ?: text)
        } else if (draft.isNotEmpty()) {
            ic.commitText(draft.toString(), 1)
            // 自己一个字一个字敲出来的词也记一次，下次打同一个前缀它会更靠前
            WordFreq.bump(draft.toString())
        }
        draft.setLength(0)
        currentCandidates = emptyList()
        candidateBases = emptyList()
        renderCandidates()
    }

    private fun handleBackspace() {
        if (draft.isNotEmpty()) {
            // 删掉草稿最后一个字符（按码位回退，避免裁断代理对）
            val cut = draft.offsetByCodePoints(draft.length, -1)
            draft.setLength(cut)
            currentInputConnection?.setComposingText(draft.toString(), 1)
            refreshCandidates()
        } else {
            sendKey(KeyEvent.KEYCODE_DEL)
        }
    }

    private fun handleClearAll() {
        if (draft.isNotEmpty()) {
            val ic = currentInputConnection
            draft.setLength(0)
            currentCandidates = emptyList()
            ic?.setComposingText("", 1)
            renderCandidates()
        }
        // 草稿已空：不发退格，清空的是"一键清掉本词"，不碰输入框前面已有的内容
    }

    private fun handleSpace() {
        if (draft.isNotEmpty()) {
            finishComposing()
            sendKey(KeyEvent.KEYCODE_SPACE)
        } else {
            sendKey(KeyEvent.KEYCODE_SPACE)
        }
    }

    private fun handleEnter() {
        finishComposing()
        sendKey(KeyEvent.KEYCODE_ENTER)
    }

    private fun handlePunct(text: String) {
        finishComposing()
        currentInputConnection?.commitText(text, 1)
    }

    private fun sendKey(keyCode: Int) {
        val ic = currentInputConnection ?: return
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    override fun onFinishInput() {
        super.onFinishInput()
        draft.setLength(0)
        currentCandidates = emptyList()
    }

    private companion object {
        const val TAG = "BiqiyeIme"
    }
}

