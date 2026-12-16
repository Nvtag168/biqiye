package com.ren.biqiye

import android.app.Instrumentation
import android.os.Bundle
import android.view.MotionEvent
import android.net.Uri
import com.ren.biqiye.ime.*

class Check : Instrumentation(){
    override fun onCreate(arguments:Bundle?){ super.onCreate(arguments);start() }
    override fun onStart(){
        val result=Bundle()
        val c=targetContext
        val pref=c.options()
        val backup=pref.getStringSet("personal",null)?.toSet()
        val tmp=java.io.File(c.cacheDir,"biqiye-sample.txt")
        try {
            for(type in intArrayOf(0x81,0x91,0xe1,0x12)){
                check(InputPrivacy.isPassword(type))
                check(InputPrivacy.blockLearning(true,0))
            }
            check(!InputPrivacy.isPassword(1))
            check(InputPrivacy.blockLearning(false,android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
            check(!InputPrivacy.blockLearning(false,0))
            check(InputPrivacy.directText('a',null)==null)
            check(InputPrivacy.directText('d',"ᠳ᠋")=="ᠳ᠋")
            val map=TranslitTable.load(c)
            check(map.size==27)
            fun encode(keys:String)=keys.map{map.entryFor(it.toString())!!.committedText!!}.joinToString("")
            check(encode("abcdefghijklmnopqrstuvwxyzN").all{it.code in 0x1800..0x18af})
            check(encode("mcNgcl")=="ᠮᠣᠩᠭᠣᠯ")
            check(encode("biqiye")=="ᠪᠢᠴᠢᠶᠡ")
            check(encode("bayan")=="ᠪᠠᠶᠠᠨ")
            check(encode("sain")=="ᠰᠠᠢᠨ")
            result.putString("mapping","27 keys + 4 samples OK")
            val lex=Lexicon.load(c)
            check(encode("da")=="ᠳ᠋ᠠ")
            check(lex.resolveY(encode("beye"))=="ᠪᠡᠶ᠎ᠡ")
            check(lex.resolveY(encode("bayan"))==encode("bayan"))
            result.putString("examples","DA / BEYE / BAYAN OK")
            val all=lex.entries()
            val separated=all.filter{it.endsWith("ᠶ᠎ᠡ")||it.endsWith("ᠶ᠎ᠠ")}
            var ambiguous=0
            for(word in separated){
                val raw=word.removeRange(word.length-2,word.length-1)
                if(raw in all){
                    ambiguous++
                    check(lex.resolveY(raw)==raw)
                    check(word in lex.candidates(raw,24))
                }else check(lex.resolveY(raw)==word){word}
                check(lex.resolveY(word)==word)
            }
            check(separated.size>=141)
            val reference=android.graphics.Typeface.createFromAsset(c.assets,if(pref.getBoolean("brush",true))MongolFont.BRUSH else MongolFont.ASSET)
            fun outline(face:android.graphics.Typeface, word:String):android.graphics.Bitmap {
                val bitmap=android.graphics.Bitmap.createBitmap(1024,160,android.graphics.Bitmap.Config.ALPHA_8)
                val paint=android.graphics.Paint(1).apply { typeface=face; textSize=72f }
                android.graphics.Canvas(bitmap).drawText(word,4f,108f,paint)
                return bitmap
            }
            for(word in separated){
                val expected=outline(reference,word)
                val actual=outline(MongolFont.typeface(c),word)
                check(actual.sameAs(expected)){word}
                actual.recycle()
                expected.recycle()
            }
            result.putString("font","Selected YA font pixels OK")
            val zh=Pinyin(c)
            for((k,w) in mapOf("nihao" to "你好","zhongwenshurufa" to "中文输入法","woxihuanzhongwen" to "我喜欢中文","nihaoshijie" to "你好世界","hanzi" to "汉字","mengguyu" to "蒙古语")){
                check(zh.candidates(k).first()==w){"$k -> ${zh.candidates(k).take(4)}"}
            }
            check("你" in zh.candidates("nihao") && zh.used("你")==2)
            result.putString("ya","${separated.size} YA endings, $ambiguous ambiguous, pinyin OK")
            val mvs=encode("bag")+"\u180e"+encode("a")
            check(lex.candidates(mvs).first()==mvs)
            val synthetic=encode("biqiye").repeat(3)
            val uri=Uri.fromFile(tmp)
            tmp.writeText("$synthetic\n$synthetic\nabc")
            check(Personal.read(c,uri).contains("新增 1 词，重复 1 条，无效 1 条"))
            tmp.writeText("[\"$synthetic\",1,\"abc\"]")
            check(Personal.read(c,uri).contains("重复 1 条，无效 2 条"))
            tmp.writeText("[")
            check(runCatching{Personal.read(c,uri)}.isFailure)
            check(Lexicon.load(c).candidates(synthetic).first()==synthetic)
            result.putString("dictionary","TXT/JSON/invalid/duplicate/MVS OK")
            val typed=StringBuilder()
            runOnMainSync {
                val v=KeyboardView(c)
                v.bindTable(map)
                v.layout(0,0,1080,900)
                v.onChar={typed.append(it)}
                fun send(action:Int,vararg ids:Int){
                    val e=MotionEvent.obtain(1L,2L,action,ids.size,
                        Array(ids.size){ MotionEvent.PointerProperties().apply{id=ids[it]} },
                        Array(ids.size){ i-> MotionEvent.PointerCoords().apply{x=if(ids[i]==0)55f else 160f;y=110f} },
                        0,0,1f,1f,0,0,0,0)
                    v.onTouchEvent(e)
                    e.recycle()
                }
                var bubbles=0
                v.onBubble={label,_->if(label!=null)bubbles++}
                v.passwordMode=true
                send(0,0)
                send(3,0)
                check(bubbles==0)
                v.passwordMode=false
                send(0,0)
                send(3,0)
                check(bubbles==1)
                result.putString("privacy","password flags, preview, learning, mapping OK")
                repeat(50){
                    send(0,0)
                    send(261,0,1)
                    if(it%2==0){send(6,0,1);send(1,1)}else{send(262,0,1);send(1,0)}
                }
            }
            check(typed.toString()=="qw".repeat(50))
            result.putString("touch","100 overlapping keys OK")
        }catch(e:Throwable){result.putString("error",e.stackTraceToString())}
        finally{pref.edit().putStringSet("personal",backup).commit();tmp.delete()}
        finish(if(result.containsKey("error"))0 else -1,result)
    }
}
