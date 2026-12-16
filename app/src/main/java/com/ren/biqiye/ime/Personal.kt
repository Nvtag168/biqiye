package com.ren.biqiye.ime

import android.content.Context
import android.net.Uri
import com.ren.biqiye.options
import org.json.JSONArray
import java.nio.ByteBuffer

object Personal {
    @Synchronized fun clear(c:Context):String {
        check(c.options().edit().remove("personal").commit())
        return "已清除个人词库，内置词库保留。"
    }
    @Synchronized fun read(c:Context,uri:Uri):String {
        val bytes=java.io.ByteArrayOutputStream()
        requireNotNull(c.contentResolver.openInputStream(uri)).use { stream ->
            val buffer=ByteArray(8192)
            while(true){
                val n=stream.read(buffer)
                if(n<0)break
                require(bytes.size()+n<=4*1024*1024){"文件最大 4 MB"}
                bytes.write(buffer,0,n)
            }
        }
        val src=Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString().removePrefix("\uFEFF").trim()
        require(src.isNotEmpty()){"文件为空"}
        val words=c.options().getStringSet("personal",null).orEmpty().toMutableSet()
        val known=Lexicon.load(c).entries()
        var added=0
        var invalid=0
        var duplicate=0
        fun accept(raw:String?){
            val w=raw.orEmpty().trim()
            when{
                w.length !in 1..128 || w.first().code !in 0x1820..0x18AA ||
                    w.any { it.code !in 0x1820..0x1878 && it.code !in 0x1880..0x18AA && it.code !in 0x180A..0x180F } ||
                    w.endsWith('\u180E') || "\u180E\u180E" in w -> invalid++
                w in known || !words.add(w) -> duplicate++
                else -> added++
            }
            require(words.size<=50000){"个人词库最多 5 万词"}
        }
        if(src.startsWith("[")){
            android.util.JsonReader(src.reader()).use { reader ->
                reader.beginArray()
                while(reader.hasNext()){
                    if(reader.peek()==android.util.JsonToken.STRING) accept(reader.nextString())
                    else {reader.skipValue();invalid++}
                }
                reader.endArray()
                require(reader.peek()==android.util.JsonToken.END_DOCUMENT)
            }
        }else src.lineSequence().filter {it.isNotBlank()}.forEach(::accept)
        if(added>0)check(c.options().edit().putStringSet("personal",words).commit())
        return "新增 $added 词，重复 $duplicate 条，无效 $invalid 条。"
    }
}
