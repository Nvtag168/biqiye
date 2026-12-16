package com.ren.biqiye.ime

import android.content.Context

class Pinyin(c:Context){
    private val entries=c.assets.open("zh.txt").bufferedReader().useLines{lines->
        lines.associate{it.substringBefore(' ') to it.substringAfter(' ')}
    }
    private val common=mapOf("ni" to "你尼呢", "hao" to "好号浩", "wo" to "我握窝", "shi" to "是时事市使十",
        "de" to "的得地", "ma" to "吗妈马嘛", "zai" to "在再", "zhong" to "中种重", "guo" to "国过果",
        "meng" to "蒙梦萌", "gu" to "古故谷", "wen" to "文问闻", "xie" to "写谢些","ren" to "人任认",
        "ai" to "爱哎", "le" to "了乐", "yi" to "一以已意", "you" to "有又友", "bu" to "不部布",
        "nv" to "女", "lv" to "绿旅律吕", "na" to "那哪拿", "a" to "啊阿", "en" to "嗯恩")
    private val phrases=mapOf("nihao" to "你好","zhongguo" to "中国","menggu" to "蒙古","mengguwen" to "蒙古文",
        "neimenggu" to "内蒙古","shurufa" to "输入法","xiexie" to "谢谢","zaijian" to "再见",
        "zhongwen" to "中文","yingwen" to "英文","woaini" to "我爱你","haode" to "好的","keyi" to "可以",
        "nihaoma" to "你好吗","hanzi" to "汉字","ceshi" to "测试","jianpan" to "键盘","dajiahao" to "大家好",
        "wo" to "我","de" to "的","shi" to "是","le" to "了","dazi" to "打字","pinyin" to "拼音",
        "jintian" to "今天","tianqi" to "天气","shouji" to "手机","xianzai" to "现在","keyile" to "可以了",
        "da" to "打","zi" to "字","bu" to "不","chu" to "出","hai" to "还","ma" to "吗","yao" to "要",
        "wozai" to "我在","shuru" to "输入","shijie" to "世界","huhehaote" to "呼和浩特","mengguyu" to "蒙古语")
    // A chip can consume just the first syllable, leaving the rest editable.
    private val consumed=mutableMapOf<String,Int>()
    fun used(word:String)=consumed[word]?:0
    private data class Path(val text:String,val cost:Double)
    fun candidates(keys:String):List<String>{
        consumed.clear()
        if(keys.isEmpty())return emptyList()
        val paths=arrayOfNulls<Path>(keys.length+1)
        paths[0]=Path("",0.0)
        val heads=mutableListOf<String>()
        for(start in keys.indices){
            val prev=paths[start]?:continue
            for(end in start+1..minOf(keys.length,start+32)){
                val k=keys.substring(start,end)
                val data=entries[k]
                val preferred=phrases[k]?:common[k]?.take(1)
                if(data==null && preferred==null)continue
                if(start==0)heads.add(k)
                val word=preferred?:data!!.substringBefore(':')
                val frequency=data?.substringBefore(' ')?.substringAfter(':')?.toDoubleOrNull()?:1.0
                val cost=prev.cost+when{
                    preferred!=null && word.length>1 -> 1.0
                    preferred!=null -> 6.0
                    else -> 17.0-kotlin.math.ln(frequency)
                }
                if(cost<(paths[end]?.cost?:Double.MAX_VALUE))paths[end]=Path(prev.text+word,cost)
            }
        }
        fun add(w:String,n:Int){if(w.isNotEmpty())consumed.putIfAbsent(w,n)}
        paths.last()?.let{add(it.text,keys.length)}
        for(k in heads.asReversed()){
            phrases[k]?.let{add(it,k.length)}
            common[k]?.forEach{add(it.toString(),k.length)}
            val items=entries[k]?.split(' ').orEmpty()
            items.take(14).forEach{add(it.substringBefore(':'),k.length)}
        }
        for(k in heads.asReversed())entries[k]?.split(' ')?.forEach{add(it.substringBefore(':'),k.length)}
        return consumed.keys.toList()
    }
}
