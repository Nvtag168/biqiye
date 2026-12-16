package com.ren.biqiye

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

open class ReadingActivity:IceActivity(){
    fun layout(title:String):LinearLayout{
        val list=page(true)
        list.setPadding(px(18),px(12),px(18),px(32))
        list.addView(label("‹    $title",23){finish()}.apply{gravity=Gravity.CENTER_VERTICAL},-1,px(58))
        return list
    }
    fun card(list:LinearLayout)=LinearLayout(this).apply{
        orientation=LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_card)
        elevation=px(1).toFloat()
        setPadding(px(18),px(15),px(18),px(15))
        list.addView(this,LinearLayout.LayoutParams(-1,-2).apply {bottomMargin=px(12)})
    }
    fun line(s:String,heading:Boolean=false)=label(s,if(heading)18 else 15).apply{
        gravity=Gravity.START
        setTextColor(getColor(if(heading)R.color.accent else R.color.ink))
        if(heading)setTypeface(typeface,android.graphics.Typeface.BOLD)
        setLineSpacing(px(4).toFloat(),1f)
    }
}

class ChangelogActivity:ReadingActivity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val list=layout("更新日志")
        RELEASES.forEachIndexed{index,r->
            val block=card(list)
            val head=line(r.version,true)
            block.addView(head)
            block.addView(line(r.date+"   ·   "+r.points.size+" 项更新").apply{textSize=13f;setTextColor(getColor(R.color.ink_soft))})
            val details=line(r.points.joinToString("\n\n")).apply{setPadding(0,px(16),0,0)}
            block.addView(details)
            fun display(open:Boolean){
                head.text=r.version+(if(index==0)"    当前版本" else "")+if(open)"     −" else "     ＋"
                details.visibility=if(open)View.VISIBLE else View.GONE
                if(open){details.alpha=0f;details.animate().alpha(1f).setDuration(160).start()}
            }
            display(index==0)
            block.setOnClickListener{display(details.visibility!=View.VISIBLE)}
        }
    }
}

class LicenseActivity:ReadingActivity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val list=layout("字体与词库许可")
        card(list).addView(line(assets.open("mn-license.txt").bufferedReader().use{it.readText()}))
        card(list).apply{
            addView(line("Biqiye Brush · 墨锋 1.0",true))
            addView(line("基于 Noto Sans Mongolian 3.103 调整笔画粗细与收锋，沿用 SIL OFL 1.1。"))
            addView(line("Noto Sans Mongolian",true))
            addView(line("3.103   ·   SIL Open Font License 1.1"))
        }
        card(list).apply {
            addView(line("中文词库 · jieba 与 pypinyin",true))
            addView(line(assets.open("zh-license.txt").bufferedReader().use{it.readText()}))
        }
        card(list).addView(line(assets.open("OFL.txt").bufferedReader().use{it.readText()}).apply{setTextIsSelectable(true)})
    }
}

class PrivacyActivity:ReadingActivity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val list=layout("隐私政策")
        val sections=assets.open("privacy.txt").bufferedReader().use{it.readText()}.trim().split("\n\n")
        for(section in sections)card(list).apply{
            addView(line(section.substringBefore('\n'),true))
            addView(line(section.substringAfter('\n')))
        }
    }
}
