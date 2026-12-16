package com.ren.biqiye

import android.app.Activity
import android.content.*
import android.content.res.Configuration
import android.os.Bundle
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import com.ren.biqiye.ime.MongolFont

fun Context.options() = getSharedPreferences("biqiye_prefs", Context.MODE_PRIVATE)
fun Context.iceContext(): Context {
    val mode = options().getInt("theme",0)
    if (mode == 0) return this
    val c = Configuration(resources.configuration)
    c.uiMode = (c.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        (if (mode == 1) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_YES)
    return createConfigurationContext(c)
}

open class IceActivity : Activity() {
    private var mode = 0
    override fun attachBaseContext(base: Context) {
        mode = base.options().getInt("theme",0)
        super.attachBaseContext(base.iceContext())
    }
    override fun onResume() {
        super.onResume()
        if (mode != options().getInt("theme",0)) recreate()
    }
    fun px(n:Int) = (n*resources.displayMetrics.density).toInt()
    fun label(s:String, size:Int=16, click:(()->Unit)?=null) = TextView(this).apply {
        text=s
        textSize=size.toFloat()
        gravity=Gravity.CENTER
        setTextColor(getColor(R.color.ink))
        if(click!=null) {
            val a=obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
            background=a.getDrawable(0)
            a.recycle()
            setOnClickListener { click() }
        }
    }
    fun page(scroll:Boolean=false):LinearLayout {
        val panel=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.paper))
        }
        val root=if(scroll) ScrollView(this).apply { addView(panel) } else panel
        root.setOnApplyWindowInsetsListener { v,i ->
            if(android.os.Build.VERSION.SDK_INT>=30) {
                val b=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                v.setPadding(b.left,b.top,b.right,b.bottom)
            }
            i
        }
        if(android.os.Build.VERSION.SDK_INT>=30) window.setDecorFitsSystemWindows(false)
        setContentView(root)
        return panel
    }
}

class WriteActivity : IceActivity() {
    private lateinit var input:EditText
    private lateinit var guide:TextView
    private var openKeyboard=true
    private val imm get()=getSystemService(InputMethodManager::class.java)!!
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val panel=page()
        val top=LinearLayout(this)
        top.setPadding(px(18),0,px(6),0)
        top.addView(label("Biqiye",25).apply { gravity=Gravity.CENTER_VERTICAL; setTypeface(typeface,android.graphics.Typeface.BOLD) },LinearLayout.LayoutParams(0,-1,1f))
        top.addView(ImageButton(this).apply {
            setImageResource(R.drawable.gear)
            contentDescription="设置"
            setBackgroundColor(0)
            setOnClickListener { startActivity(Intent(context,MainActivity::class.java)) }
        },px(52),-1)
        panel.addView(top,-1,px(54))
        guide=label("启用 Biqiye 蒙古文输入法",15) {
            if(imm.enabledInputMethodList.any{it.packageName==packageName})imm.showInputMethodPicker()
            else startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))
        }.apply { setBackgroundColor(getColor(R.color.ice)) }
        panel.addView(guide,-1,px(44))
        val editor=ColumnEditor(this).apply {
            id=R.id.writeInput
            background=null
            gravity=Gravity.TOP or Gravity.START
            setPadding(px(18),px(14),px(18),px(12))
            setTextColor(getColor(R.color.ink))
            typeface=MongolFont.typeface(context)
            setLineSpacing(0f,1.08f)
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            isSaveEnabled=false
            importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
            if(options().getBoolean("saveDraft",true))setText(options().getString("draft",""))
            setSelection(length())
        }
        input=editor
        panel.addView(ColumnPage(this,editor),LinearLayout.LayoutParams(-1,0,1f))
        panel.addView(View(this).apply { setBackgroundColor(getColor(R.color.kb_bg)) },-1,px(1))
        val bar=LinearLayout(this)
        fun tool(s:String, block:()->Unit) {
            bar.addView(label(s,15,block).apply {setTextColor(getColor(R.color.accent))},LinearLayout.LayoutParams(0,-1,1f))
        }
        tool("Aa") {
            val size=options().getInt("size",30)
            options().edit().putInt("size",if(size>=38) 22 else size+4).apply()
            applySize()
        }
        tool("撤销"){ input.onTextContextMenuItem(android.R.id.undo) }
        tool("重做"){ input.onTextContextMenuItem(android.R.id.redo) }
        tool("复制"){
            if(input.length()>0) {
                getSystemService(ClipboardManager::class.java)!!.setPrimaryClip(ClipData.newPlainText("Biqiye",input.text.toString()))
                Toast.makeText(this,"已复制",Toast.LENGTH_SHORT).show()
            }
        }
        tool("清空"){
            input.beginBatchEdit()
            try {
                android.view.inputmethod.BaseInputConnection.removeComposingSpans(input.text)
                input.text.clear()
                options().edit().remove("draft").apply()
            } finally { input.endBatchEdit() }
            imm.restartInput(input)
        }
        panel.addView(bar,-1,px(48))
        input.requestFocus()
    }
    private fun applySize(){ input.textSize=options().getInt("size",30).toFloat() }
    override fun onResume(){
        super.onResume()
        input.typeface=MongolFont.typeface(this)
        applySize()
        updateGuide()
        openKeyboard=true
    }
    private fun updateGuide(){
        val selected=android.provider.Settings.Secure.getString(contentResolver,android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
        val enabled=imm.enabledInputMethodList.any{it.packageName==packageName}
        guide.text=if(enabled)"切换到 Biqiye 键盘" else "启用 Biqiye 蒙古文输入法"
        guide.visibility=if(selected?.startsWith("$packageName/")==true)View.GONE else View.VISIBLE
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus && ::guide.isInitialized){
            val switching=guide.visibility==View.VISIBLE
            updateGuide()
            if(switching && guide.visibility==View.GONE)openKeyboard=true
        }
        if(hasFocus && openKeyboard && ::input.isInitialized){
            openKeyboard=false
            input.requestFocusFromTouch()
            fun show(){
                if(!hasWindowFocus() || !input.hasFocus())return
                imm.showSoftInput(input,0)
                if(android.os.Build.VERSION.SDK_INT>=30)input.windowInsetsController?.show(WindowInsets.Type.ime())
            }
            input.post { show() }
            input.postDelayed({
                if(android.os.Build.VERSION.SDK_INT<30 || input.rootWindowInsets?.isVisible(WindowInsets.Type.ime())!=true)show()
            },420)
        }
    }
    override fun onPause(){
        if(options().getBoolean("saveDraft",true))options().edit().putString("draft",input.text.toString()).apply()
        super.onPause()
    }
}
