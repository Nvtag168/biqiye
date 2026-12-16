package com.ren.biqiye

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.*

fun LinearLayout.adjustments(change:()->Unit={}){
    val c=context
    fun dp(n:Int)=(resources.displayMetrics.density*n).toInt()
    fun slider(title:String,unit:String,low:Int,high:Int,value:Int,save:(Int)->Unit){
        val caption=TextView(c).apply {
            setTextColor(c.getColor(R.color.ink))
            textSize=15f
            setPadding(dp(6),dp(8),dp(6),0)
            text="$title     $value$unit"
        }
        addView(caption)
        addView(SeekBar(c).apply {
            contentDescription=title
            max=high-low
            progress=value-low
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(bar:SeekBar,n:Int,user:Boolean){
                    if(!user)return
                    caption.text="$title     ${n+low}$unit"
                    save(n+low)
                    change()
                }
                override fun onStartTrackingTouch(bar:SeekBar){}
                override fun onStopTrackingTouch(bar:SeekBar){}
            })
        },-1,dp(38))
    }
    slider("键盘高度"," dp",KbPrefs.HEIGHT_MIN,KbPrefs.HEIGHT_MAX,KbPrefs.heightDp(c)){KbPrefs.saveHeight(c,it)}
    slider("字母大小","%",KbPrefs.SCALE_MIN,KbPrefs.SCALE_MAX,KbPrefs.scalePct(c)){KbPrefs.saveScale(c,it)}
    slider("底部留白"," dp",0,64,c.options().getInt("lift",18)){c.options().edit().putInt("lift",it).apply()}
}

fun LinearLayout.shortcuts(language:Int,select:(Int)->Unit,onRefresh:()->Unit,onSize:()->Unit,onTune:()->Unit,onPicker:()->Unit){
    val c=context
    fun dp(n:Int)=(resources.displayMetrics.density*n).toInt()
    var row=LinearLayout(c)
    var index=0
    fun tile(icon:String,name:String,active:Boolean=false,click:()->Unit){
        if(index++%4==0){
            row=LinearLayout(c)
            addView(row,-1,dp(92))
        }
        val card=LinearLayout(c).apply {
            orientation=LinearLayout.VERTICAL
            gravity=Gravity.CENTER
            background=GradientDrawable().apply{
                cornerRadius=dp(17).toFloat()
                setColor(c.getColor(if(active)R.color.ice else R.color.kb_key))
            }
            val a=c.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
            foreground=a.getDrawable(0)
            a.recycle()
            fun line(s:String,size:Float){
                addView(TextView(c).apply{
                    text=s
                    textSize=size
                    setTextColor(c.getColor(if(active)R.color.accent else R.color.ink))
                    gravity=Gravity.CENTER
                })
            }
            line(icon,24f)
            line(name,12f)
            setOnClickListener{ click() }
        }
        row.addView(card,LinearLayout.LayoutParams(0,-1,1f).apply{setMargins(dp(4),dp(5),dp(4),dp(5))})
    }
    fun toggle(icon:String,name:String,key:String){
        val flag=c.options().getBoolean(key,key!="sound")
        tile(icon,name,flag){
            c.options().edit().putBoolean(key,!flag).apply()
            onRefresh()
        }
    }
    tile("ᠮ","蒙古文",language==0){select(0)}
    tile("中","中文拼音",language==1){select(1)}
    tile("En","英文",language==2){select(2)}
    tile("⤢","键盘调节",click=onTune)
    tile("Aa","字母大小",click=onSize)
    toggle("♪","按键音","sound")
    toggle("≋","振动","vibrate")
    toggle("▣","按键预览","preview")
    toggle("↑","上滑符号","gestures")
    toggle("⁞","分隔键","mvs")
    toggle("Y","Y 分写","autoY")
    tile("⇄","切换输入法",click=onPicker)
}
