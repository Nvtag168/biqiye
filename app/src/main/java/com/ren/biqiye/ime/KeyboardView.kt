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
import com.ren.biqiye.options

enum class KeyAction { CHAR, BACKSPACE, SPACE, ENTER, SETTINGS, COMMA, PERIOD, SWITCH, MVS }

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
    /** 长按空格 = 原样上屏（把草稿按敲出来的样子落定，不带空格）。 */
    var onSpaceLongPress: (() -> Unit)? = null
    var onEnter: (() -> Unit)? = null
    var onSettings: (() -> Unit)? = null
    var onComma: (() -> Unit)? = null
    var onPeriod: (() -> Unit)? = null

    var onClearAll: (() -> Unit)? = null
    /** 「断」键：在组词草稿末尾插一个 MVS（U+180E），让前一个辅音收尾成词尾形。 */
    var onMvs: (() -> Unit)? = null

    /** 长按出补充键：n → ᠩ（ANG，26 键里没有）。 */
    private val longPressMap = mapOf('n' to 'N')

    var language=0
    var passwordMode=false
        set(value){
            if(field!=value){
                resetPress()
                field=value
                invalidate()
            }
        }
    private fun canPreview()=!passwordMode && prefs.getBoolean("preview",true)
    var onBubble:((String?,Float)->Unit)?=null
    private var caps=false
    private var layer=0 // 0 蒙文，1 数字，2 符号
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
    private var spaceLongFired = false
    private var activePointerId = -1
    var onMove: ((Int)->Unit)?=null
    var enterLabel="↵"
    var mvsState=0
        set(value){field=value;invalidate()}
    private var downX=0f
    private var moved=false
    private var cancelled=false
    private var repeats=0
    private val prefs=context.options()
    private val brushKeys by lazy { BrushKeys(context) }
    private val nib=android.graphics.Path()
    private val bounds=android.graphics.Rect()
    private val help=Runnable {
        longPressFired=true
        android.widget.Toast.makeText(context,"组词时轻点插入 MVS 分隔，再点取消，退格可撤回。",android.widget.Toast.LENGTH_SHORT).show()
    }
    fun reveal(){
        animate().cancel()
        alpha=.65f
        translationY=dp(7f)
        animate().alpha(1f).translationY(0f).setDuration(145).start()
    }

    fun configure(start:Boolean=false){
        if(start){layer=0;caps=false}
        resetPress()
        mongolPaint.typeface=MongolFont.typeface(context)
        isSoundEffectsEnabled=prefs.getBoolean("sound",false)
        isHapticFeedbackEnabled=prefs.getBoolean("vibrate",true)
        buildRows()
        boundTable?.let{bindRowChars(it)}
        layoutKeys(width,height)
        invalidate()
    }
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

    /** 按住空格：原样上屏。 */
    private val spaceLongRunnable = Runnable {
        if (pressedKey?.action == KeyAction.SPACE) {
            spaceLongFired = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onSpaceLongPress?.invoke()
        }
    }

    /** 按住退格连续删除：先等一小段，再按固定节奏重复。 */
    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            val key = pressedKey
            if (key?.action != KeyAction.BACKSPACE) return
            repeatFired = true
            onBackspace?.invoke()
            postDelayed(this, (85L-4L*repeats++).coerceAtLeast(34L))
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

    private fun buildRows(){
        rows.clear()
        fullWidthRows.clear()
        fun chars(s:String, alt:String="")=s.mapIndexed { i,c ->
            KeySpec(c.toString(),KeyAction.CHAR,c,if(language==0)longPressMap[c] else null,alt.getOrNull(i))
        }
        val del=KeySpec("⌫",KeyAction.BACKSPACE,weight=1.45f)
        val space=KeySpec("",KeyAction.SPACE,weight=3.5f)
        val enter=KeySpec("↵",KeyAction.ENTER,weight=1.35f,accent=true)
        val abc=KeySpec(if(language==0)"蒙文" else "返回",KeyAction.SWITCH,weight=1.25f)
        val numbers=KeySpec("123",KeyAction.SWITCH,weight=1.25f)
        val symbols=KeySpec("符",KeyAction.SWITCH,weight=1.25f)
        val split=KeySpec("分隔",KeyAction.MVS,weight=1.1f)
        when(layer){
            0 -> {
                rows.add(chars("qwertyuiop","1234567890"))
                rows.add(chars("asdfghjkl","-/:;()@?!"))
                rows.add(listOf(if(language==2)symbols.copy(label="⇧",accent=caps) else symbols)+chars("zxcvbnm",".#!?,…'")+del)
                val mvs=language==0 && prefs.getBoolean("mvs",true)
                rows.add(listOf(numbers,if(language==2)symbols else if(language==1)KeySpec("，",KeyAction.COMMA) else KeySpec("᠂",KeyAction.COMMA))+
                    (if(mvs)listOf(split) else emptyList())+space.copy(label=when(language){1->"拼音";2->"English";else->""})+
                    KeySpec(when(language){1->"。";2->".";else->"᠃"},KeyAction.PERIOD,weight=if(mvs||language!=0)2f else .9f)+enter)
            }
            1 -> {
                rows.add(chars("%+-*")+symbols)
                rows.add(chars("123456789")+abc.copy(label="返回")+chars("0."))
                rows.add(listOf(del,space.copy(label="空格"),enter))
            }
            else -> {
                rows.add(chars("!@#$%^&*()"))
                rows.add(chars("-_=+[]{};:"))
                rows.add(chars("'\"<>/?~,…")+del)
                rows.add(listOf(numbers,abc,space,enter))
            }
        }
        fullWidthRows.addAll(rows.indices)
    }

    fun bindTable(table: TranslitTable) {
        boundTable = table
        bindRowChars(table)
    }

    private fun bindRowChars(table: TranslitTable) {
        rows.forEach { row ->
            row.forEach { key ->
                val entry = if(language!=0)null else key.char?.let { table.entryFor(it.toString()) }
                key.placeholder = language==0 && key.char?.isLetter()==true && entry?.committedText == null
                key.mongol = entry?.committedText
                key.mongolLong = key.longPressChar
                    ?.let { table.entryFor(it.toString())?.committedText }
            }
        }
        invalidate()
    }

    /** 调节面板里改了字号后由输入法服务调用。 */
    fun applyFontScale(scale: Float) {
        fontScale = scale.coerceIn(.75f, 1.6f)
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
        if(layer==1){
            val cell=(width-2*padPx+gapPx)/5
            val line=(height-2*padPx+gapPx)/4
            fun rect(x:Int,y:Float,end:Float)=RectF(padPx+x*cell,padPx+y*line,
                padPx+(x+1)*cell-gapPx,padPx+end*line-gapPx)
            keyRects.add(List(4){rect(0,it*.75f,(it+1)*.75f)}+rect(0,3f,4f))
            keyRects.add(List(12){rect(1+it%3,(it/3).toFloat(),(it/3)+1f)})
            keyRects.add(listOf(rect(4,0f,1f),rect(4,1f,2f),rect(4,2f,4f)))
            return
        }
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
            if(layer==0 && row.any{it.action==KeyAction.SPACE}){
                val k=row.indexOfFirst{it.action==KeyAction.SPACE}
                val shift=width/2f-rects[k].centerX()
                rects[k].offset(shift,0f)
                rects[k-1].right+=shift
                rects[k+1].left+=shift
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
                canvas.save()
                if(key===pressedKey)canvas.scale(.96f,.96f,rect.centerX(),rect.centerY())
                keyPaint.color=context.getColor(R.color.kb_text)
                keyPaint.alpha=26
                canvas.drawRoundRect(rect.left,rect.top+dp(1f),rect.right,rect.bottom+dp(1f),radius,radius,keyPaint)
                keyPaint.color = when {
                    key === pressedKey && pressedRect === rect -> context.getColor(R.color.kb_key_pressed)
                    key.accent || (key.action==KeyAction.MVS && mvsState==2) -> context.getColor(R.color.kb_enter)
                    key.action!=KeyAction.CHAR && key.action!=KeyAction.SPACE -> context.getColor(R.color.kb_tile)
                    else -> context.getColor(R.color.kb_key)
                }
                canvas.drawRoundRect(rect, radius, radius, keyPaint)

                val centerX = rect.centerX()
                val centerY = rect.centerY()
                val letter=when{
                    key.action==KeyAction.ENTER -> enterLabel
                    key.placeholder -> "─"
                    language==2 && caps && key.action==KeyAction.CHAR->key.label.uppercase()
                    else -> key.label
                }
                val hint=key.alt!=null && rect.height()>dp(38f) && (key.alt.isDigit() || prefs.getBoolean("gestures",true))
                if(hint)canvas.drawText(key.alt.toString(),centerX,rect.top+dp(11f),smallPaint)
                if(key.action==KeyAction.ENTER && letter=="↵"){
                    keyPaint.color=context.getColor(R.color.ink)
                    keyPaint.strokeWidth=dp(2f)
                    keyPaint.strokeCap=Paint.Cap.ROUND
                    val d=minOf(dp(9f),rect.height()*.24f)
                    canvas.drawLine(centerX+d,centerY-d,centerX+d,centerY+d*.4f,keyPaint)
                    canvas.drawLine(centerX+d,centerY+d*.4f,centerX-d,centerY+d*.4f,keyPaint)
                    for(sign in listOf(-1,1))canvas.drawLine(centerX-d,centerY+d*.4f,centerX-d*.45f,centerY+d*(.4f+sign*.55f),keyPaint)
                }else if(key.mongol!=null){
                    val mark=when(key.char){
                        'c'->"阳 O";'v'->"阳 U";'o'->"阴 Ö";'u'->"阴 Ü";else->null
                    }
                    if(mark!=null && rect.height()>dp(46f)){
                        smallPaint.textAlign=Paint.Align.CENTER
                        smallPaint.color=context.getColor(if(key.char=='c'||key.char=='v')R.color.ink_soft else R.color.accent)
                        smallPaint.textSize=dp(9f)
                        canvas.drawText(mark,centerX,rect.bottom-dp(4f),smallPaint)
                        smallPaint.textSize=dp(10f)
                        smallPaint.color=context.getColor(R.color.kb_placeholder)
                    }
                    val body=RectF(rect)
                    if(rect.height()>dp(46f)){
                        body.top+=dp(13f)
                        body.bottom-=dp(11f)
                    }
                    drawGlyph(canvas,key.mongol!!,body,0f)
                }else{
                    letterPaint.alpha=if(key.action==KeyAction.MVS && mvsState==0)95 else 255
                    letterPaint.textSize=minOf(sp(22f*fontScale),rect.height()*.68f,
                        rect.width()*.87f/letter.length.coerceAtLeast(1))
                    if(key.action==KeyAction.SWITCH && letter=="123")letterPaint.textSize=minOf(dp(15f),rect.width()*.45f)
                    if(letter.length>1)letterPaint.textSize=minOf(letterPaint.textSize,dp(16f))
                    canvas.drawText(letter,centerX,centerY-(letterPaint.descent()+letterPaint.ascent())/2,letterPaint)
                }
                canvas.restore()
            }
        }
        val key=pressedKey
        val box=pressedRect
        if(key!=null && box!=null && box.top>=dp(58f) && !(swipeUpFired && key.alt?.isDigit()==true) && key.mongol!=null && canPreview()){
            val x=box.centerX().coerceIn(dp(23f),width-dp(23f))
            val y=box.top-dp(58f)
            val pop=RectF(x-dp(22f),y,x+dp(22f),y+dp(56f))
            keyPaint.color=context.getColor(R.color.ice)
            canvas.drawRoundRect(pop,radius,radius,keyPaint)
            if(swipeUpFired){
                letterPaint.alpha=255
                letterPaint.textSize=dp(22f)
                canvas.drawText(key.alt.toString(),x,y+dp(36f),letterPaint)
            }else drawGlyph(canvas,if(longPressFired) key.mongolLong?:key.mongol!! else key.mongol!!,pop,0f)
        }
        if (clearArmed && pressedRect != null) {
            drawClearPopup(canvas, pressedRect!!)
        }
    }

    private fun drawClearPopup(canvas: Canvas, keyRect: RectF) {
        val w = dp(104f)
        val h = dp(40f)
        val cx = keyRect.centerX().coerceAtMost(width-w/2)
        val top = keyRect.top - h - dp(6f)
        val r = RectF(cx - w / 2f, top, cx + w / 2f, top + h)
        canvas.drawRoundRect(r, dp(12f), dp(12f), clearPaint)
        val baseline = r.centerY() - (clearTextPaint.descent() + clearTextPaint.ascent()) / 2f
        canvas.drawText("上滑清空", r.centerX(), baseline, clearTextPaint)
    }

    private fun drawGlyph(canvas:Canvas,text:String,r:RectF,offset:Float){
        val p=mongolPaint
        p.textAlign=Paint.Align.LEFT
        // 借助连接符展示词首形，绘制时不改变实际输入序列。
        val glyph=text+"\u200D"
        p.isSubpixelText=true
        p.textSize=dp(38f)
        p.getTextBounds(glyph,0,glyph.length,bounds)
        val h=bounds.height().coerceAtLeast(1)
        val w=bounds.width().coerceAtLeast(1)
        val ratio=(fontScale-.75f)/.85f
        val target=minOf(dp(29f+ratio*28f),r.height()*(.63f+.36f*ratio)).coerceAtLeast(dp(4f))
        if(prefs.getBoolean("brush",true) && brushKeys.draw(canvas,text,r,target,width/10f-gapPx-dp(3f),p))return
        val across=minOf((r.width()-dp(4f))/h,target*.68f/h,target/(p.textSize*.97f)).coerceAtLeast(.1f)
        val along=minOf(target*.89f/w,across*1.13f)
        canvas.save()
        canvas.translate(r.centerX(),r.centerY()+offset)
        canvas.rotate(90f)
        val end=w*along-target*.5f
        val finish=target*.5f
        val axis=(-p.textSize*.404f-bounds.exactCenterY())*across
        val brush=prefs.getBoolean("brush",true)
        val half=p.textSize*across*(if(brush).052f else .04f)
        val start=end-half*.65f
        val bend=finish-minOf(half*3f,(finish-start)*.8f)
        nib.rewind()
        nib.moveTo(start,axis-half)
        nib.lineTo(bend,axis-half)
        if(brush){
            nib.quadTo(finish-half,axis-half,finish,axis+half*1.26f)
            nib.quadTo(finish-half,axis+half*.68f,bend,axis+half)
        }else nib.lineTo(finish,axis-half)
        if(!brush)nib.lineTo(finish,axis+half)
        nib.lineTo(start,axis+half)
        nib.close()
        canvas.drawPath(nib,p)
        canvas.translate(-target*.5f,0f)
        canvas.scale(along,across)
        canvas.drawText(glyph,-bounds.left.toFloat(),-bounds.exactCenterY(),p)
        canvas.restore()
    }

    override fun onDetachedFromWindow(){resetPress();super.onDetachedFromWindow()}

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if(activePointerId>=0)finishPress()
                val idx=event.actionIndex
                downX=event.getX(idx)
                moved=false;cancelled=false;repeats=0
                activePointerId = event.getPointerId(idx)
                downY = event.getY(idx)
                swipeUpFired = false
                clearArmed = false
                longPressFired = false
                repeatFired = false
                spaceLongFired = false
                val hit = hitTest(downX,downY)
                if (hit != null) {
                    pressedKey = hit.first
                    pressedRect = hit.second
                    val key = hit.first
                    if(key.alt?.isDigit()==true && canPreview())onBubble?.invoke(key.mongol?:key.label,hit.second.centerX())
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    playSoundEffect(android.view.SoundEffectConstants.CLICK)
                    if(key.action==KeyAction.MVS)postDelayed(help,LONG_PRESS_DELAY_MS)
                    if (key.longPressChar != null) postDelayed(longPressRunnable, LONG_PRESS_DELAY_MS)
                    if (key.action == KeyAction.BACKSPACE) postDelayed(backspaceStartRunnable, BACKSPACE_START_MS)
                    if (key.action == KeyAction.SPACE) postDelayed(spaceLongRunnable, LONG_PRESS_DELAY_MS)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx < 0) return true
                if((!prefs.getBoolean("gestures",true) && pressedKey?.alt?.isDigit()!=true)||longPressFired||spaceLongFired)return true
                if(pressedKey?.action==KeyAction.SPACE){
                    val steps=((event.getX(idx)-downX)/dp(14f)).toInt()
                    if(steps!=0){
                        moved=true
                        removeCallbacks(spaceLongRunnable)
                        downX+=steps*dp(14f)
                        onMove?.invoke(steps)
                    }
                    return true
                }
                val y = event.getY(idx)
                val key = pressedKey ?: return true
                if (key.action == KeyAction.BACKSPACE) {
                    if(clearArmed && downY-y<dp(18f)){clearArmed=false;cancelled=true;invalidate()}
                    if (!clearArmed && downY - y > dp(26f)) {
                        cancelled=false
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
                        if(key.alt.isDigit() && canPreview())onBubble?.invoke(key.alt.toString(),pressedRect?.centerX()?:downX)
                        removeCallbacks(longPressRunnable)
                        invalidate()
                    }
                    return true
                }
    }

            MotionEvent.ACTION_CANCEL -> resetPress()
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP ->
                if(event.getPointerId(event.actionIndex)==activePointerId)finishPress()
        }
        return true
    }

    private fun finishPress(){
        val key=pressedKey
        val skip=moved||cancelled||spaceLongFired||repeatFired||longPressFired
        val clear=clearArmed
        val alt=if(swipeUpFired)key?.alt else null
        resetPress()
        when{
            clear -> onClearAll?.invoke()
            skip -> Unit
            alt!=null -> onAltChar?.invoke(alt)
            key!=null -> dispatch(key)
        }
    }

    private fun dispatch(key: KeySpec) {
        when (key.action) {
            KeyAction.CHAR -> key.char?.let { onChar?.invoke(if(language==2 && caps)it.uppercaseChar() else it) }
            KeyAction.BACKSPACE -> onBackspace?.invoke()
            KeyAction.SPACE -> onSpace?.invoke()
            KeyAction.ENTER -> onEnter?.invoke()
            KeyAction.SETTINGS -> onSettings?.invoke()
            KeyAction.COMMA -> onComma?.invoke()
            KeyAction.PERIOD -> onPeriod?.invoke()

            KeyAction.MVS -> onMvs?.invoke()
            KeyAction.SWITCH -> switchLayer(key.label)
        }
    }

    private fun switchLayer(label:String) {
        if(label=="⇧"){caps=!caps;configure();return}
        layer=when(label){"123"->1;"符"->2;else->0}
        reveal()
        buildRows()
        boundTable?.let { bindRowChars(it) }
        layoutKeys(width, height)
        invalidate()
    }

    override fun onWindowVisibilityChanged(visibility:Int){
        super.onWindowVisibilityChanged(visibility)
        if(visibility!=View.VISIBLE && activePointerId>=0)resetPress()
    }

    private fun resetPress() {
        onBubble?.invoke(null,0f)
        removeCallbacks(help)
        removeCallbacks(longPressRunnable)
        removeCallbacks(backspaceStartRunnable)
        removeCallbacks(backspaceRepeatRunnable)
        removeCallbacks(spaceLongRunnable)
        pressedKey = null
        pressedRect = null
        longPressFired = false
        repeatFired = false
        swipeUpFired = false
        clearArmed = false
        spaceLongFired = false
        activePointerId = -1
        invalidate()
    }

    private fun hitTest(x: Float, y: Float): Pair<KeySpec, RectF>? {
        if (keyRects.isEmpty()) layoutKeys(width, height)
        // 将按键命中区扩展到相邻键之间的中线。
        if(width<2*padPx || height<2*padPx)return null
        val slack = gapPx/2f + .01f
        val xx=x.coerceIn(padPx,width-padPx)
        val yy=y.coerceIn(padPx,height-padPx)
        keyRects.forEachIndexed { rowIndex, rects ->
            rects.forEachIndexed { keyIndex, rect ->
                if (xx >= rect.left - slack && xx <= rect.right + slack &&
                    yy >= rect.top - slack && yy <= rect.bottom + slack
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
