package com.ren.biqiye.ime

import android.content.Context
import android.graphics.*
import org.json.JSONObject

/** 27 pre-shaped initial forms. The same transform is used for all ten columns. */
class BrushKeys(context:Context){
    private val shapes=mutableMapOf<String,Path>()
    init {
        val src=JSONObject(context.assets.open("legends.json").bufferedReader().use{it.readText()})
        for(key in src.keys()){
            val data=src.getJSONArray(key)
            var i=0
            fun next()=data.getInt(i++).toFloat()
            val cx=next()
            val top=next()
            val path=Path()
            while(i<data.length())when(next().toInt()){
                0->path.moveTo(next(),next())
                1->path.lineTo(next(),next())
                2->path.quadTo(next(),next(),next(),next())
                3->path.close()
            }
            path.offset(-cx,-top)
            shapes[key]=path
        }
    }
    // Software rasterization keeps small diagonal edges smooth on low-end GLES drivers.
    private val cache=mutableMapOf<Pair<String,Float>,Bitmap>()
    private var stamp=Triple(0f,0f,0)
    private val ink=Paint(Paint.ANTI_ALIAS_FLAG)
    private val filter=Paint(Paint.FILTER_BITMAP_FLAG)
    private val dest=RectF()
    fun draw(c:Canvas,text:String,area:RectF,height:Float,cell:Float,p:Paint):Boolean{
        val path=shapes[text]?:return false
        if(height<=0 || cell<=0)return false
        val size=Triple(cell,0f,p.color)
        if(stamp!=size || cache.size>60){cache.clear();stamp=size}
        val image=cache.getOrPut(text to height){
            val scale=height/1110f
            val w=kotlin.math.ceil(cell).toInt()+4
            val h=kotlin.math.ceil(height).toInt()+6
            val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val canvas=Canvas(bitmap)
            canvas.translate(w*.5f,3f)
            canvas.scale(minOf(scale,cell/785f),scale)
            ink.color=p.color
            canvas.drawPath(path,ink)
            bitmap
        }
        val left=kotlin.math.round(area.centerX()-image.width*.5f)
        val top=kotlin.math.round(area.centerY()-height*.5f)-3
        dest.set(left,top,left+image.width,top+image.height)
        c.drawBitmap(image,null,dest,filter)
        return true
    }
}
