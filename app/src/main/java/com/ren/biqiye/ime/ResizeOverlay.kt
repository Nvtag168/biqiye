package com.ren.biqiye.ime

import android.content.Context
import android.graphics.*
import android.view.*
import com.ren.biqiye.KbPrefs
import com.ren.biqiye.options

class ResizeOverlay(c:Context,private val preview:(Int,Int,Int,Int)->Unit,private val finish:()->Unit):View(c){
    private val density=resources.displayMetrics.density
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;color=Color.WHITE}
    private val prefs=c.options()
    private var values=intArrayOf(KbPrefs.heightDp(c),prefs.getInt("lift",18),prefs.getInt("left",0),prefs.getInt("right",0))
    private var base=values.copyOf()
    private var operation=0
    private var x=0f
    private var y=0f
    private fun refresh(){preview(values[0],values[1],values[2],values[3]);invalidate()}
    override fun onDraw(canvas:Canvas){
        canvas.drawColor(0xC60C2131.toInt())
        val cx=width/2f
        val cy=height/2f
        val d=minOf(density,height/133f,width/260f)
        pen.color=0xFF9DDAFA.toInt()
        canvas.drawCircle(cx,cy-10*d,27*d,pen)
        pen.strokeWidth=3*d
        pen.strokeCap=Paint.Cap.ROUND
        for(a in listOf(8*d,height-8*d))canvas.drawLine(cx-22*d,a,cx+22*d,a,pen)
        for(a in listOf(8*d,width-8*d))canvas.drawLine(a,cy-20*d,a,cy+20*d,pen)
        for(i in 0..2){
            val col=width*(i+1)/4f
            pen.color=if(i==1)0xFF153D54.toInt() else Color.WHITE
            pen.textSize=31*d
            canvas.drawText(listOf("↶","✥","✓")[i],col,cy,pen)
            pen.textSize=14*d
            pen.color=Color.WHITE
            canvas.drawText(listOf("重置","移动","确认")[i],col,cy+38*d,pen)
        }
        if(height>190*density){
            pen.textSize=13*d
            canvas.drawText("拖动四边调整大小",cx,40*d,pen)
            canvas.drawText("高度 ${height.toInt().div(density).toInt()}   ·   宽度 ${(width/density).toInt()} dp",cx,height-28*d,pen)
        }
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{
                x=e.rawX;y=e.rawY;base=values.copyOf()
                operation=when{
                    e.y<height*.2f -> 1
                    e.y>height*.8f -> 2
                    e.x<width*.14f -> 3
                    e.x>width*.86f -> 4
                    e.x<width*.375f -> 5
                    e.x>width*.625f -> 6
                    else -> 7
                }
            }
            MotionEvent.ACTION_MOVE->{
                val dx=((e.rawX-x)/density).toInt()
                val dy=((e.rawY-y)/density).toInt()
                val max=((parent as View).width/density+values[2]+values[3]-265).toInt().coerceAtLeast(0)
                when(operation){
                    1->values[0]=(base[0]-dy).coerceIn(260,460)
                    2->{
                        val move=dy.coerceIn(maxOf(base[1]-64,260-base[0]),minOf(base[1],460-base[0]))
                        values[0]=base[0]+move;values[1]=base[1]-move
                    }
                    3->values[2]=(base[2]+dx).coerceIn(0,(max-base[3]).coerceAtLeast(0))
                    4->values[3]=(base[3]-dx).coerceIn(0,(max-base[2]).coerceAtLeast(0))
                    7->{
                        val move=dx.coerceIn(-base[2],base[3])
                        values[2]=base[2]+move;values[3]=base[3]-move
                        values[1]=(base[1]-dy).coerceIn(0,64)
                    }
                }
                refresh()
            }
            MotionEvent.ACTION_UP->when(operation){
                5->{values=intArrayOf(340,18,0,0);refresh()}
                6->{
                    KbPrefs.saveHeight(context,values[0])
                    prefs.edit().putInt("lift",values[1]).putInt("left",values[2]).putInt("right",values[3]).apply()
                    finish()
                }
            }
            MotionEvent.ACTION_CANCEL->{values=base;refresh()}
        }
        return true
    }
}
