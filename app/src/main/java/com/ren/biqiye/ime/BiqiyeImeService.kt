package com.ren.biqiye.ime

import android.content.res.Configuration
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
import com.ren.biqiye.options
import com.ren.biqiye.adjustments
import com.ren.biqiye.shortcuts
import com.ren.biqiye.iceContext
import android.widget.GridLayout
import android.content.SharedPreferences

/**
 * Biqiye 输入法服务。
 *
 * 输入链路：按键 → 组词草稿（原样）→ 顶部候选条。
 *  - 候选词一律是**词库原词**，字符不改写；检索可以用折叠（去变体符、ᠨ↔ᠩ），但排序只看字面。
 *  - 候选条末尾永远追加一条「原样」＝你自己敲出来的那串；长按空格等于原样上屏。
 *  - 空格 / 回车 / 标点不再替你选第一候选，只把草稿按原样落定再送出对应键。
 *  - 回车走 sendDefaultEditorAction(true)，搜索框、地址栏这类单行框能触发搜索/发送。
 *  - 退格按「删除单元」走：一次退格删掉这一键写进去的整个码位串（d = U+1833+U+180B）。
 *  - 映射未验证的键只进 pendingLatin 缓冲，不上屏。
 */
class BiqiyeImeService : InputMethodService() {

    private var table: TranslitTable? = null
    @Volatile private var lexicon: Lexicon? = null
    private var candidateRow: LinearLayout? = null
    private var keyboardView: KeyboardView? = null
    private var frame: View? = null
    private var rootView: android.view.ViewGroup? = null
    private var settingsPanel: View? = null
    private var navigation=0

    /** 本词的草稿：用户实际敲出来的蒙古文字母串（原样，不做任何改写）。 */
    private val draft = StringBuilder()

    /** 与 draft 一一对应的「删除单元」：每次按键写进去几个字符。退格一次退一个单元。 */
    private val units = ArrayList<Int>()

    /** 映射项存在但尚未验证的键：只进这里，绝不上屏。 */
    private val pendingLatin = StringBuilder()

    /** 候选：词库原词，一个字符都不改。 */
    private var currentCandidates: List<String> = emptyList()
    private var fontScale = 1f

    private val mongolTypeface: Typeface get() = MongolFont.typeface(this)

    private var language=0
    private val pinyin by lazy { Pinyin(this) }
    private var overlay:ResizeOverlay?=null
    private var themeMode=-1
    private var generation=0
    private var sensitive=false
    private var password=false
    private var expected=-1
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
        if(key=="personal") reload()
    }
    override fun onDestroy(){
        options().unregisterOnSharedPreferenceChangeListener(listener)
        generation++
        super.onDestroy()
    }
    override fun onCreate() {
        super.onCreate()
        table = runCatching { TranslitTable.load(this) }
            .onFailure { Log.e(TAG, "translit.json 读取失败", it) }
            .getOrNull()
        WordFreq.init(this)
        options().registerOnSharedPreferenceChangeListener(listener)
        Thread { pinyin }.start()
        reload()
    }

    private fun reload(){
        val ticket=++generation
        Thread {
            val lex = runCatching { Lexicon.load(this) }
                .onFailure { Log.e(TAG, "words.json 读取失败", it) }
                .getOrNull()
            android.os.Handler(mainLooper).post { if(ticket==generation){lexicon=lex;refreshCandidates()} }
            Log.i(TAG, "词库加载完成：${lex?.size ?: -1} 词")
        }.start()
        Log.i(TAG, "映射表加载：${table?.size ?: -1} 条")
    }

    override fun onCreateInputView(): View {
        themeMode=options().getInt("theme",0)
        val root = layoutInflater.cloneInContext(android.view.ContextThemeWrapper(iceContext(),R.style.AppTheme)).inflate(R.layout.ime_keyboard, null)
        overlay=null
        sizeBar=null
        rootView = root as android.view.ViewGroup
        root.setPadding(0, 0, 0, dpToPx(8))
        root.setOnApplyWindowInsetsListener { v, insets ->
            val nav = if (android.os.Build.VERSION.SDK_INT >= 30) {
                insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
            } else {
                @Suppress("DEPRECATION")
                insets.systemWindowInsetBottom
            }
            navigation=nav
            val stripH = bottomSpace()
            v.setPadding(0, 0, 0, stripH)
            // 底部让位变了，可用高度跟着变，重新夹紧高度
            v.post { applyTuning() }
            insets
        }
        root.requestApplyInsets()
        candidateRow = root.findViewById(R.id.candidateRow)
        frame = root.findViewById(R.id.keyboardFrame)
        keyboardView = root.findViewById(R.id.keyboardView)
        settingsPanel = root.findViewById(R.id.settingsPanel)


        val keyboard = keyboardView ?: return root
        val tableOrEmpty = table ?: runCatching { TranslitTable.load(this) }.getOrElse { TranslitTable.empty() }

        table=tableOrEmpty
        keyboard.passwordMode=password
        keyboard.language=language
        keyboard.bindTable(tableOrEmpty)
        val preview=TextView(root.context).apply {
            gravity=Gravity.CENTER
            typeface=mongolTypeface
            textSize=24f
            setTextColor(context.getColor(R.color.ink))
            background=android.graphics.drawable.GradientDrawable().apply {
                setColor(root.context.getColor(R.color.kb_key))
                cornerRadius=dpToPx(14).toFloat()
            }
        }
        keyboard.onBubble={ label,x ->
            root.overlay.remove(preview)
            if(label!=null && !password){
                val size=dpToPx(50)
                val left=(x+keyboard.left+(frame?.left?:0)-size/2).toInt().coerceIn(0,(root.width-size).coerceAtLeast(0))
                preview.text=label
                val exact=View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY)
                preview.measure(exact,exact)
                preview.layout(left,dpToPx(4),left+size,dpToPx(4)+size)
                root.overlay.add(preview)
            }
        }
        keyboard.onMove={ n ->
            commitRaw()
            repeat(kotlin.math.abs(n)){sendKey(if(n<0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)}
        }
        root.findViewById<View>(R.id.expand).setOnClickListener {
            if(closeSize())return@setOnClickListener
            if(overlay!=null){closeResize();return@setOnClickListener}
            if(root.findViewById<View>(R.id.more).visibility==View.VISIBLE)collapse()
            else if(draft.isNotEmpty())expand()
            else requestHideSelf(0)
        }
        candidateRow?.parent?.let { (it as View).addOnLayoutChangeListener { _,l,_,r,_,ol,_,or,_-> if(sizeBar==null && r-l!=or-ol)renderCandidates() } }
        keyboard.onChar = { c -> handleChar(c) }
        keyboard.onLongPressChar = { c -> handleChar(c) }
        keyboard.onAltChar = { c -> handleAlt(c) }
        keyboard.onBackspace = { handleBackspace() }
        keyboard.onClearAll = { handleClearAll() }
        keyboard.onSpace = { handleSpace() }
        keyboard.onSpaceLongPress = { commitRaw(true) }
        keyboard.onEnter = { handleEnter() }
        keyboard.onSettings = { showSettingsPanel() }
        keyboard.onComma = { handlePunct(if(language==1)"，" else "᠂") }
        keyboard.onPeriod = { handlePunct(when(language){1->"。";2->".";else->"᠃"}) }

        keyboard.onMvs = { handleMvs() }

        setupSettingsPanel(root)
        root.post { applyTuning() }
        // 视图被重建（横竖屏切换等）时草稿可能还在，候选要按草稿重新算，不能沿用旧列表
        if (draft.isNotEmpty()) refreshCandidates() else renderCandidates()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if(themeMode!=options().getInt("theme",0))setInputView(onCreateInputView())
        collapse()
        closeResize()
        hideSettingsPanel()
        keyboardView?.apply {
            enterLabel=when((info?.imeOptions?:0) and (EditorInfo.IME_MASK_ACTION or EditorInfo.IME_FLAG_NO_ENTER_ACTION)){
                EditorInfo.IME_ACTION_SEND -> "发送"
                EditorInfo.IME_ACTION_NEXT -> "下一项"
                EditorInfo.IME_ACTION_SEARCH -> "搜索"
                EditorInfo.IME_ACTION_GO -> "前往"
                EditorInfo.IME_ACTION_DONE -> "完成"
                else -> "↵"
            }
            configure(start=!restarting)
        }
        applyTuning()
        // restarting：新的 input connection 已经接上，草稿还在，就把它重新推进组词区，
        // 而不是留一段界面外看不见、又会在下次按键时被追加的旧 draft
        if (draft.isNotEmpty()) {
            if(restarting && expected>=priorLength && priorLength>0){
                currentInputConnection?.setComposingRegion(expected-priorLength,expected)
            }
            setComposing()
            refreshCandidates()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 横屏 / 矮屏：可用高度变了，重新夹紧总高（部分机型不会重建 input view，这里兜底）
        rootView?.post { applyTuning() }
    }

    // ---- 调节面板 ----

    private fun setupSettingsPanel(root: View) {
        root.findViewById<View>(R.id.btnImeSettings).setOnClickListener { closeSize(); if(overlay!=null)closeResize() else if(settingsPanel?.visibility==View.VISIBLE)hideSettingsPanel() else {collapse();showSettingsPanel()} }
    }

    private var sizeBar:LinearLayout?=null
    private fun closeSize():Boolean{
        val bar=sizeBar?:return false
        (bar.parent as? LinearLayout)?.removeView(bar)
        (candidateRow?.parent as? View)?.visibility=View.VISIBLE
        rootView?.findViewById<TextView>(R.id.expand)?.text="⌄"
        sizeBar=null
        applyFontScale(KbPrefs.fontScale(this))
        return true
    }

    private fun showSize(){
        hideSettingsPanel()
        val scroll=candidateRow?.parent as? View?:return
        val top=scroll.parent as LinearLayout
        val bar=LinearLayout(top.context).apply{gravity=Gravity.CENTER_VERTICAL}
        val pct=TextView(top.context).apply{
            textSize=15f
            setTextColor(context.getColor(R.color.accent))
            text="${KbPrefs.scalePct(context)}%"
            gravity=Gravity.CENTER
        }
        val slider=android.widget.SeekBar(top.context).apply{
            contentDescription="字母大小"
            max=KbPrefs.SCALE_MAX-KbPrefs.SCALE_MIN
            progress=KbPrefs.scalePct(context)-KbPrefs.SCALE_MIN
            setOnSeekBarChangeListener(object:android.widget.SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(b:android.widget.SeekBar,n:Int,user:Boolean){
                    val value=n+KbPrefs.SCALE_MIN
                    pct.text="$value%"
                    KbPrefs.saveScale(context,value)
                    keyboardView?.applyFontScale(value/100f)
                }
                override fun onStartTrackingTouch(b:android.widget.SeekBar){}
                override fun onStopTrackingTouch(b:android.widget.SeekBar){}
            })
        }
        bar.addView(pct,dpToPx(58),-1)
        bar.addView(slider,LinearLayout.LayoutParams(0,-1,1f))
        sizeBar=bar
        scroll.visibility=View.GONE
        top.addView(bar,1,LinearLayout.LayoutParams(0,-1,1f))
        rootView?.findViewById<TextView>(R.id.expand)?.text="✓"
    }

    private fun bottomSpace()=navigation+dpToPx(options().getInt("lift",18))
    private fun showSettingsPanel(tune:Boolean=false){
        val panel=settingsPanel?:return
        val body=panel.findViewById<LinearLayout>(R.id.quick)
        body.removeAllViews()
        keyboardView?.visibility=View.GONE
        panel.visibility=View.VISIBLE
        panel.scrollTo(0,0)
        if(tune){
            hideSettingsPanel()
            val container=frame as? android.widget.FrameLayout?:return
            val mask=ResizeOverlay(container.context,::geometry,::closeResize)
            overlay=mask
            container.addView(mask,-1,-1)
            return
        }else{
            body.shortcuts(language,{mode->
                commitRaw()
                language=mode
                keyboardView?.let{it.language=mode;it.configure(true)}
                hideSettingsPanel()
                renderCandidates()
            },{ keyboardView?.configure();showSettingsPanel() },{showSize()},{showSettingsPanel(true)},{
                getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.showInputMethodPicker()
            })
        }
        body.alpha=.55f
        body.translationY=dpToPx(8).toFloat()
        body.animate().alpha(1f).translationY(0f).setDuration(165).start()
    }

    private fun hideSettingsPanel(){
        if(settingsPanel?.visibility==View.VISIBLE)keyboardView?.reveal()
        settingsPanel?.visibility=View.GONE
        keyboardView?.visibility=View.VISIBLE
    }

    private fun closeResize(){
        overlay?.let{(it.parent as? android.view.ViewGroup)?.removeView(it)}
        overlay=null
        applyTuning()
    }

    private fun geometry(height:Int,lift:Int,left:Int,right:Int){
        val root=rootView?:return
        val max=(root.width-dpToPx(265)).coerceAtLeast(0)
        val start=dpToPx(left).coerceAtMost(max)
        root.setPadding(start,0,dpToPx(right).coerceAtMost(max-start),navigation+dpToPx(lift))
        setFrameHeightPx(dpToPx(height))
    }
    private fun applyTuning() {
        if(overlay!=null)return
        val pref=options()
        geometry(KbPrefs.heightDp(this),pref.getInt("lift",18),pref.getInt("left",0),pref.getInt("right",0))
        applyFontScale(KbPrefs.fontScale(this))

        Log.i(TAG, "键盘高度=${KbPrefs.heightDp(this)}dp 字号=${KbPrefs.scalePct(this)}%")
    }

    private fun applyFontScale(scale: Float) {
        fontScale = scale.coerceIn(.9f,1.22f)
        keyboardView?.applyFontScale(scale)
        renderCandidates()
    }

    private fun setFrameHeightPx(px: Int) {
        val f = frame ?: return
        val lp = f.layoutParams ?: return
        val target = clampFrameHeightPx(px)
        if (lp.height != target) {
            lp.height = target
            f.layoutParams = lp
        }
    }

    private fun stripHeightPx(): Int {
        val root = rootView ?: return dpToPx(56)
        if (root.childCount == 0) return dpToPx(56)
        val h = root.getChildAt(0).height
        return if (h > 0) h else dpToPx(56)
    }

    /** 键盘总高（候选条 + 键区 + 底部让位）不超过屏幕高度的 55%。 */
    private fun clampFrameHeightPx(px: Int): Int {
        val available=minOf(resources.displayMetrics.heightPixels,dpToPx(resources.configuration.screenHeightDp).takeIf{it>0}?:Int.MAX_VALUE)
        val cap = (available * MAX_HEIGHT_RATIO).toInt() -
            stripHeightPx() - (rootView?.paddingBottom ?: 0)
        return px.coerceAtMost(cap.coerceAtLeast(1))
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    // ---- 输入与候选 ----

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        val priorPassword=password
        password=InputPrivacy.isPassword(attribute?.inputType?:0)
        sensitive=InputPrivacy.blockLearning(password,attribute?.imeOptions?:0)
        keyboardView?.passwordMode=password
        expected=attribute?.initialSelEnd?:-1
        if (password || priorPassword || !restarting || (draft.isNotEmpty() && currentInputConnection?.getTextBeforeCursor(priorLength,0)?.toString()?.let { it!=visibleDraft() }==true)) {
            clearDraft()
        }
    }

    override fun onFinishInput() {
        if(overlay!=null)closeResize()
        // 先把组词区收掉，草稿里的字留在输入框里，不留在「组词中」状态
        currentInputConnection?.finishComposingText()
        clearDraft()
        super.onFinishInput()
    }

    /**
     * 用户自己把光标移走（点别处、点已上屏的字）时，组词区已经不成片段，
     * 草稿必须丢掉，否则下一次按键会接着往旧 draft 后面追加。
     */
    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if(draft.isNotEmpty() && newSelStart>=0 && (newSelStart!=newSelEnd ||
            (candidatesEnd>=0 && newSelEnd!=candidatesEnd && newSelEnd!=expected) ||
            (candidatesEnd<0 && expected>=0 && newSelEnd!=expected &&
                currentInputConnection?.getTextBeforeCursor(priorLength,0)?.toString()!=visibleDraft()))){
            currentInputConnection?.finishComposingText()
            clearDraft()
        }
        if(draft.isEmpty() || (candidatesEnd==newSelEnd && candidatesEnd-candidatesStart==priorLength))expected=newSelEnd
    }

    override fun onShowInputRequested(flags:Int,configChange:Boolean):Boolean {
        if(currentInputEditorInfo?.packageName==packageName)return true
        return super.onShowInputRequested(flags,configChange)
    }

    override fun onEvaluateInputViewShown():Boolean =
        currentInputEditorInfo?.packageName==packageName || super.onEvaluateInputViewShown()

    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun handleChar(c: Char) {
        if(language!=0 && c.isLetter()){
            if(language==2 || password){handleAlt(c);return}
            if(draft.length>=64)return
            draft.append(c)
            units.add(1)
            setComposing()
            refreshCandidates()
            return
        }
        val entry = table?.entryFor(c.toString())
        if(password){
            val mapped=InputPrivacy.directText(c,entry?.committedText)
            if(mapped!=null)currentInputConnection?.commitText(mapped,1)
            return
        }
        if (entry == null) {
            if(c.isLetter()){pendingLatin.append(c);renderCandidates();return}
            // 不是蒙古文字母键（数字行、符号页）：先把本词落定，再按字面上屏
            commitRaw()
            currentInputConnection?.commitText(c.toString(), 1)
            return
        }
        val text = entry.committedText
        if (text == null || text.any{it.code !in 0x1800..0x18AF}) {
            // 有映射项但未验证：只进缓冲，不上屏（也绝不把拉丁字母 commit 进去）
            pendingLatin.append(c)
            renderCandidates()

            return
        }
        draft.append(text)
        units.add(text.length)
        setComposing()
        refreshCandidates()

    }

    private fun handleAlt(c: Char) {
        commitRaw()
        currentInputConnection?.commitText(c.toString(), 1)
    }

    /**
     * 「断」键：在草稿末尾插一个 MVS（U+180E）。
     * MVS 是零宽控制符，作用是让前一个辅音收尾成词尾形、不跟后面的元音连写。
     * 例：敲 b a g → 点「断」→ 敲 a，得到 ᠪᠠᠭ᠎ᠠ（小），γ 走 u182D.G.fina；
     * 不点就是 ᠪᠠᠭᠠ，γ 走 u182D.G.medi，是另一个形状。
     * 词库里有的词不用点，选候选时会自带 MVS。
     */
    private fun handleMvs() {
        if (draft.isEmpty()) return
        val last = draft[draft.length - 1]
        if(last.code==0x180E){handleBackspace();return}
        draft.append('\u180E')
        units.add(1)
        setComposing()
        refreshCandidates()
    }

    // 末尾 MVS 暂存在草稿中，避免渲染器将不完整的分隔序列画成缺字框。
    private fun rawDraft()=draft.toString().removeSuffix("\u180E")
    private fun visibleDraft():String {
        val raw=rawDraft()
        return if(language==0 && !sensitive && options().getBoolean("autoY",true))lexicon?.resolveY(raw)?:raw else raw
    }
    private var priorLength=0
    private fun setComposing() {
        val visible=visibleDraft()
        if(expected>=0)expected+=visible.length-priorLength
        priorLength=visible.length
        currentInputConnection?.setComposingText(visible, 1)
    }

    private fun refreshCandidates() {
        val lex = lexicon
        val typed = if(draft.endsWith("\u180E"))draft.toString() else visibleDraft()
        currentCandidates = if(language==1)pinyin.candidates(typed) else if (lex == null || typed.isEmpty()) {
            emptyList()
        } else {
            val learn=learning()
            lex.candidates(typed, intArrayOf(6,12,24)[options().getInt("limit",1)],
                { if(learn) WordFreq.recent(it) else 0L }) { if(learn) WordFreq.count(it) else 0 }
        }
        renderCandidates()
    }

    private fun learning()=language==0 && !sensitive && options().getBoolean("learn",true)
    private fun collapse(){
        val root=rootView?:return
        root.findViewById<View>(R.id.more).visibility=View.GONE
        root.findViewById<TextView>(R.id.expand).text="⌄"
        if(settingsPanel?.visibility!=View.VISIBLE)keyboardView?.visibility=View.VISIBLE
    }

    private fun expand(){
        val root=rootView?:return
        hideSettingsPanel()
        keyboardView?.visibility=View.GONE
        root.findViewById<View>(R.id.more).apply{visibility=View.VISIBLE;alpha=.5f;animate().alpha(1f).setDuration(150).start()}
        root.findViewById<TextView>(R.id.expand).text="⌃"
        val grid=root.findViewById<GridLayout>(R.id.grid)
        grid.removeAllViews()
        val row=candidateRow?:return
        if(language==1){
            for(word in currentCandidates){
                grid.addView(TextView(root.context).apply{
                    text=word
                    textSize=21f
                    setTextColor(context.getColor(R.color.ink))
                    gravity=Gravity.CENTER
                    minimumHeight=dpToPx(50)
                    setOnClickListener{chooseCandidate(word)}
                },GridLayout.LayoutParams().apply{width=(frame?.width?:root.width)/3;height=GridLayout.LayoutParams.WRAP_CONTENT})
            }
            return
        }
        for(i in 0 until row.childCount){
            val source=row.getChildAt(i) as TextView
            grid.addView(TextView(root.context).apply {
                text=source.text
                typeface=source.typeface
                setTextColor(source.currentTextColor)
                gravity=Gravity.CENTER
                minimumHeight=dpToPx(52)
                textSize=23f*fontScale
                setPadding(6,8,6,8)
                setOnClickListener{source.performClick()}
            },GridLayout.LayoutParams().apply{width=(frame?.width?:root.width)/3;height=GridLayout.LayoutParams.WRAP_CONTENT})
        }
    }

    private fun renderCandidates() {
        val row=candidateRow?:return
        closeSize()
        collapse()
        keyboardView?.mvsState=when{
            draft.isEmpty()->0
            draft.last().code==0x180E->2
            else->1
        }
        val scroll=row.parent as HorizontalScrollView
        if(password){
            row.removeAllViews()
            row.addView(TextView(row.context).apply{
                text="密码输入 · 已关闭预览"
                setTextColor(context.getColor(R.color.ink_soft))
                gravity=Gravity.CENTER
            },scroll.width,dpToPx(46))
            rootView?.findViewById<GridLayout>(R.id.grid)?.removeAllViews()
            return
        }
        val chips=currentCandidates.take(if(language==1)16 else 32).map{Chip(it,ChipKind.WORD)}.toMutableList()
        if(pendingLatin.isNotEmpty())chips.add(0,Chip("映射不可用",ChipKind.PENDING))
        if(draft.isNotEmpty())chips.add(Chip(rawDraft(),ChipKind.RAW))
        if(chips.isEmpty())chips.add(Chip(when(language){1->"中文 · 拼音";2->"English";else->"Biqiye"},ChipKind.PENDING))
        while(row.childCount>chips.size)row.removeViewAt(row.childCount-1)
        chips.forEachIndexed { i,chip ->
            val tv=(row.getChildAt(i) as? TextView)?:TextView(row.context).also{row.addView(it)}
            tv.apply {
                text=if(chip.kind==ChipKind.RAW)chip.text+"  原样" else chip.text
                typeface=if(language!=0 || chip.kind==ChipKind.PENDING)Typeface.DEFAULT else mongolTypeface
                gravity=Gravity.CENTER
                setSingleLine()
                setPadding(dpToPx(4),0,dpToPx(4),0)
                textSize=if(chip.kind==ChipKind.PENDING)15f else 21f*fontScale
                val target=if(chips.size==1)scroll.width else scroll.width/3
                val w=maxOf(target,dpToPx(62),paint.measureText(text.toString()).toInt()+dpToPx(14))
                layoutParams=LinearLayout.LayoutParams(w,dpToPx(46))
                setAutoSizeTextTypeUniformWithConfiguration(10,if(chip.kind==ChipKind.PENDING)15 else (22*fontScale).toInt(),1,android.util.TypedValue.COMPLEX_UNIT_SP)
                setTextColor(context.getColor(when{
                    chip.kind==ChipKind.PENDING->R.color.ink_soft
                    i==0 || chip.kind==ChipKind.RAW ->R.color.accent
                    else->R.color.ink
                }))
                background=if(i==0 && chip.kind==ChipKind.WORD)android.graphics.drawable.GradientDrawable().apply{
                    cornerRadius=dpToPx(12).toFloat()
                    setColor(row.context.getColor(R.color.ice))
                }else null
                setOnClickListener{onChipClicked(chip)}
            }
        }
        scroll.scrollTo(0,0)
    }

    private fun onChipClicked(chip: Chip) {
        when (chip.kind) {
            ChipKind.WORD -> chooseCandidate(chip.text)
            ChipKind.RAW -> commitRaw(true)
            ChipKind.PENDING -> Unit
        }
    }

    private fun chooseCandidate(word: String) {
        if(password)return
        val ic = currentInputConnection ?: return
        // commitText 会替换当前组词区，直接把整个候选词（词库原词）落定
        ic.commitText(word, 1)
        if(language==1){
            val n=pinyin.used(word)
            if(n in 1 until draft.length){
                draft.delete(0,n)
                units.subList(0,n).clear()
                if(expected>=0)expected+=word.length-priorLength
                priorLength=0
                setComposing()
                refreshCandidates()
                return
            }
        }
        if(learning())WordFreq.bump(word)
        clearDraft()

    }

    /** 原样落定：把草稿按敲出来的样子上屏，不选候选、不改写字符。 */
    private fun commitRaw(literal:Boolean=false) {
        val text = if(literal)rawDraft() else if(language==1){
            val best=currentCandidates.firstOrNull()
            if(best!=null && pinyin.used(best)==draft.length)best else rawDraft()
        }else visibleDraft()
        if (text.isNotEmpty()) {
            currentInputConnection?.commitText(text, 1)
            // 自己一个字一个字敲出来的词也记一次，下次打同一个前缀它会更靠前
            if(learning() && text.length<=128)WordFreq.bump(text)

        }
        clearDraft()
    }

    private fun clearDraft() {
        priorLength=0
        draft.setLength(0)
        units.clear()
        pendingLatin.setLength(0)
        currentCandidates = emptyList()
        renderCandidates()
    }

    private fun handleBackspace() {
        if(pendingLatin.isNotEmpty()){pendingLatin.deleteCharAt(pendingLatin.lastIndex);renderCandidates();return}
        if (draft.isEmpty()) {
            sendKey(KeyEvent.KEYCODE_DEL)
            return
        }
        // 一次退格退掉「上一键写进去的整个码位串」：d 写进去的是 U+1833+U+180B，一次退干净
        val unit = if (units.isEmpty()) 1 else units.removeAt(units.size - 1)
        draft.setLength((draft.length - unit).coerceAtLeast(0))
        setComposing()
        refreshCandidates()
    }

    private fun handleClearAll() {
        if (draft.isNotEmpty()) {
            currentInputConnection?.commitText("", 1)
            clearDraft()
        }
        // 草稿已空：不发退格，清空的是"一键清掉本词"，不碰输入框前面已有的内容
    }

    private fun handleSpace() {
        if(language==1 && currentCandidates.isNotEmpty()){chooseCandidate(currentCandidates.first());return}
        commitRaw()
        sendKey(KeyEvent.KEYCODE_SPACE)
    }

    private fun handleEnter() {
        if(language==1 && draft.isNotEmpty()){handleSpace();return}
        commitRaw()
        // 单行框（微信搜索、地址栏）：按 imeOptions 触发搜索/发送/前往
        if (!sendDefaultEditorAction(true)) {
            sendKey(KeyEvent.KEYCODE_ENTER)
        }
    }

    private fun handlePunct(text: String) {
        commitRaw()
        currentInputConnection?.commitText(text, 1)
    }

    private fun sendKey(keyCode: Int) {
        val ic = currentInputConnection ?: return
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private enum class ChipKind { WORD, RAW, PENDING }

    private data class Chip(val text: String, val kind: ChipKind)

    private companion object {
        const val TAG = "BiqiyeIme"

        /** 键盘总高上限：屏幕高度的 55%。 */
        const val MAX_HEIGHT_RATIO = 0.55f
    }
}
