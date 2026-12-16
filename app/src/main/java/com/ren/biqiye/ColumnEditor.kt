package com.ren.biqiye

import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.EditText
import android.text.*
import android.text.style.ReplacementSpan
import android.graphics.Paint
import android.view.inputmethod.InputMethodManager

/** Counter-rotate individual Han glyphs only. Keep Mongolian joining runs intact. */
private class Upright:ReplacementSpan(){
    override fun getSize(p:Paint,t:CharSequence,start:Int,end:Int,fm:Paint.FontMetricsInt?):Int {
        if(fm!=null)p.getFontMetricsInt(fm)
        return kotlin.math.ceil(p.textSize.toDouble()).toInt()
    }
    override fun draw(c:Canvas,t:CharSequence,start:Int,end:Int,x:Float,top:Int,y:Int,bottom:Int,p:Paint){
        val center=(p.ascent()+p.descent())*.5f
        c.save()
        c.translate(x+p.textSize*.5f,y+center)
        c.rotate(-90f)
        c.drawText(t,start,end,-p.measureText(t,start,end)*.5f,-center,p)
        c.restore()
    }
}

/** Keep native editing coordinates along each line. The parent turns the writing direction,
 * and the editor orders the visible lines from left to right without reversing any text. */
class ColumnPage(c:Context,val editor:ColumnEditor):ViewGroup(c){
    init { addView(editor) }
    override fun onMeasure(w:Int,h:Int){
        val width=MeasureSpec.getSize(w)
        val height=MeasureSpec.getSize(h)
        setMeasuredDimension(width,height)
        editor.measure(MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY))
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        editor.pivotX=0f
        editor.pivotY=0f
        editor.rotation=90f
        editor.translationX=width.toFloat()
        editor.layout(0,0,height,width)
    }
}

class ColumnEditor(c:Context):EditText(c){
    init {
        isVerticalScrollBarEnabled=false
        addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun afterTextChanged(s:Editable?){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){
                if(s !is Spannable || count==0)return
                val end=start+count
                s.getSpans(start,end,Upright::class.java).forEach{s.removeSpan(it)}
                for(i in start until end)if(s[i].code in 0x3400..0x9fff || s[i] in "，。！？"){
                    s.setSpan(Upright(),i,i+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        })
        paint.isAntiAlias=true
        paint.isSubpixelText=true
        paint.hinting=android.graphics.Paint.HINTING_OFF
        textScaleX=1.06f
        if(android.os.Build.VERSION.SDK_INT>=29) breakStrategy=android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE
        hyphenationFrequency=android.text.Layout.HYPHENATION_FREQUENCY_NONE
    }
    override fun onDraw(canvas:Canvas){
        val lines=layout?:return
        val start=lines.getLineForVertical(scrollY)
        val end=lines.getLineForVertical(scrollY+height)
        for(i in start..end){
            val top=totalPaddingTop+lines.getLineTop(i)
            val bottom=totalPaddingTop+lines.getLineBottom(i)
            canvas.save()
            canvas.translate(0f,(height+2*scrollY-top-bottom).toFloat())
            canvas.clipRect(scrollX,top,scrollX+width,bottom)
            super.onDraw(canvas)
            canvas.restore()
        }
    }
    private var anchorX=0f
    private var anchorY=0f
    private var dragging=false
    private val slop=android.view.ViewConfiguration.get(c).scaledTouchSlop
    override fun onTouchEvent(event:MotionEvent):Boolean{
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{anchorX=event.x;anchorY=event.y;dragging=false}
            MotionEvent.ACTION_MOVE->if(kotlin.math.abs(event.x-anchorX)>slop || kotlin.math.abs(event.y-anchorY)>slop)dragging=true
            MotionEvent.ACTION_UP->if(!dragging && event.eventTime-event.downTime<android.view.ViewConfiguration.getLongPressTimeout()){
                val cancel=MotionEvent.obtain(event)
                cancel.action=MotionEvent.ACTION_CANCEL
                super.onTouchEvent(cancel)
                cancel.recycle()
                requestFocusFromTouch()
                val imm=context.getSystemService(InputMethodManager::class.java)
                if(layout!=null)setSelection(getOffsetForPosition(event.x,height-event.y).coerceIn(0,length()))
                imm?.showSoftInput(this,0)
                performClick()
                return true
            }
        }
        val e=MotionEvent.obtain(event)
        e.setLocation(event.x,height-event.y)
        return try{super.onTouchEvent(e)}finally{e.recycle()}
    }
}
