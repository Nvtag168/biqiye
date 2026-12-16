package com.ren.biqiye

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.*
import com.ren.biqiye.ime.*

class MainActivity : IceActivity(){
    private lateinit var count:TextView
    private val prefs get()=options()
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val panel=page(true)
        panel.setPadding(px(20),px(8),px(20),px(24))
        var group=panel
        fun card(){
            group=LinearLayout(this).apply{
                orientation=LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                elevation=px(1).toFloat()
                setPadding(px(14),px(6),px(14),px(6))
            }
            panel.addView(group,-1,-2)
        }
        fun row(name:String, action:()->Unit):TextView {
            val item=label(name,16,action).apply { gravity=Gravity.CENTER_VERTICAL }
            group.addView(item,-1,px(49))
            return item
        }
        fun section(s:String){
            panel.addView(label(s,14).apply {
                gravity=Gravity.CENTER_VERTICAL
                setTextColor(getColor(R.color.accent))
                setTypeface(typeface,android.graphics.Typeface.BOLD)
                setPadding(0,px(10),0,0)
            },-1,px(48))
            card()
        }
        fun toggle(key:String,s:String,default:Boolean=true){
            group.addView(Switch(this).apply {
                text=s
                textSize=16f
                setTextColor(getColor(R.color.ink))
                isChecked=prefs.getBoolean(key,default)
                setOnCheckedChangeListener { _,v->
                    prefs.edit().putBoolean(key,v).apply {
                        if(key=="saveDraft" && !v)remove("draft")
                    }.apply()
                }
            },-1,px(48))
        }
        fun choice(name:String,items:List<String>,index:Int,save:(Int)->Unit){
            val title={ i:Int -> name+"    ·    "+items.getOrNull(i).orEmpty() }
            lateinit var item:TextView
            item=row(title(index)){
                AlertDialog.Builder(this).setTitle(name).setItems(items.toTypedArray()){ _,i->
                    save(i)
                    item.text=title(i)
                }.show()
            }
        }
        row("‹    设置"){ finish() }.textSize=23f
        section("键盘外观")
        choice("主题",listOf("跟随系统","浅冰蓝","深色"),prefs.getInt("theme",0)){
            prefs.edit().putInt("theme",it).apply()
            recreate()
        }
        group.adjustments()
        section("输入习惯")
        toggle("vibrate","按键振动")
        toggle("sound","按键音",false)
        toggle("preview","按键预览")
        toggle("gestures","上滑符号与空格滑动移光标")
        section("蒙古文输入")
        toggle("autoY","按词库分写 Y 后的词尾元音")
        toggle("mvs","显示 MVS 分隔键")
        choice("候选数量",listOf("6","12","24"),prefs.getInt("limit",1)){prefs.edit().putInt("limit",it).apply()}
        toggle("learn","学习个人词频")
        row("清除个人词频"){ confirm("清除个人词频"){WordFreq.clear(this)} }
        section("个人词库")
        count=row("导入 TXT 或 JSON"){
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),81)
        }
        updateCount()
        row("清除个人词库"){ confirm("清除个人词库"){work{Personal.clear(this)}} }
        section("字体与显示")
        toggle("brush","Biqiye 墨锋 · 毛笔字体")
        choice("书写字号",(22..38 step 4).map{"$it sp"},(prefs.getInt("size",30)-22)/4){prefs.edit().putInt("size",22+it*4).apply()}
        row("字形自检"){startActivity(Intent(this,SelfCheckActivity::class.java))}
        section("隐私")
        toggle("saveDraft","自动保存书写草稿")
        row("隐私政策"){startActivity(Intent(this,PrivacyActivity::class.java))}
        section("输入法管理")
        row("启用输入法"){startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))}
        row("切换输入法"){getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()}
        section("关于 Biqiye   $CURRENT_VERSION")
        row("更新日志"){startActivity(Intent(this,ChangelogActivity::class.java))}
        row("字体与词库许可"){startActivity(Intent(this,LicenseActivity::class.java))}
    }
    private fun updateCount(){count.text="导入 TXT 或 JSON    ·    已收录 "+prefs.getStringSet("personal",null).orEmpty().size+" 词"}
    private fun message(s:String){AlertDialog.Builder(this).setMessage(s).setPositiveButton("知道了",null).show()}
    private fun confirm(s:String, action:()->Unit){
        AlertDialog.Builder(this).setMessage("$s？此操作无法撤销。").setNegativeButton("取消",null).setPositiveButton("清除"){_,_->action()}.show()
    }
    private fun work(block:()->String){
        count.isEnabled=false
        count.text="正在处理…"
        Thread {
            val result=runCatching(block).getOrElse{"处理失败，请检查文件格式和 UTF-8 编码。"+it.message.orEmpty().take(60)}
            runOnUiThread {if(!isDestroyed && !isFinishing){count.isEnabled=true; updateCount(); message(result)}}
        }.start()
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data)
        if(request!=81 || result!=RESULT_OK)return
        val uri=data?.data?:return
        work{Personal.read(this,uri)}
    }
}
