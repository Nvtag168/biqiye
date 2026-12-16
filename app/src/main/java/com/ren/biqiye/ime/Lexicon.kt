package com.ren.biqiye.ime

import android.content.Context
import org.json.JSONArray
import com.ren.biqiye.options

/**
 * 候选词词库：assets/words.json 里全部是传统蒙古文整词（Unicode U+1800–U+18AF）。
 * 数据来源：https://github.com/sura0111/writtenMongolianKeyboard 的 dictionary.json（MIT），
 * 由传统蒙文词表生成，共 27609 词。
 *
 * 匹配规则：把输入的蒙古文字母做「折叠」后按前缀查词：
 *  - 去掉 FVS、MVS这类只影响字形的变体选择符
 *  - ᠨ U+1828 与 ᠩ U+1829 视为等价（同一音节位置的不同写法，输入法只有 26 键）
 */
class Lexicon private constructor(
    private val folded: Array<String>,
    private val words: Array<String>
) {

    private fun fold(text: String): String = foldStatic(text)

    /** 折叠只用于查找，原始拼写优先。频次与最近使用时间仅用于同档排序。 */
    fun candidates(draft: String, limit: Int = 12, recent:(String)->Long = {0L}, freq: (String) -> Int = { 0 }): List<String> {
        val q = fold(draft)
        if (q.isEmpty()) return emptyList()
        var lo = 0
        var hi = folded.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (folded[mid] < q) lo = mid + 1 else hi = mid
        }
        val plain=stripControls(draft)
        val ranked=ArrayList<Match>(SCAN)
        var i=lo
        while(i<folded.size && folded[i].startsWith(q) && ranked.size<SCAN){
            val word=words[i++]
            val bare=stripControls(word)
            val grade=when {
                word==draft -> 6
                word.startsWith(draft) && draft!=plain -> 5
                bare==plain -> 4
                word.startsWith(draft) -> 3
                bare.startsWith(plain) -> 2
                else -> 0
            }
            val count=freq(word)
            ranked.add(Match(word,grade,count,if(count>0)recent(word) else 0L))
        }
        return ranked.sortedWith(order).take(limit).map{it.word}
    }

    // 只对有词库依据、且没有同形连写词的 Y + A/E 提示分写。
    private fun yKey(s:String)=s.filterNot { it.code in 0x180B..0x180D || it.code==0x180F }
    private val separatedY=words.filter { it.endsWith("ᠶ᠎ᠡ") || it.endsWith("ᠶ᠎ᠠ") }
        .map { yKey(it.removeRange(it.length-2,it.length-1)) }.toMutableSet()
        .apply { words.forEach { remove(yKey(it)) } }
    fun resolveY(input:String):String {
        if(input.length<2 || input.last() !in "ᠠᠡ" || input[input.lastIndex-1]!='ᠶ')return input
        if(yKey(input) !in separatedY)return input
        return input.dropLast(1)+"\u180E"+input.last()
    }

    fun entries() = words.toHashSet()
    val size: Int get() = words.size

    private data class Match(val word:String,val grade:Int,val count:Int,val last:Long)
    companion object {
        private val order=compareByDescending<Match>{it.grade}.thenByDescending{it.count}
            .thenByDescending{it.last}.thenBy{it.word.length}.thenBy{it.word}
        const val ASSET_NAME = "words.json"

        /** 每个前缀最多扫这么多词再排序。 */
        private const val SCAN = 400

        fun empty(): Lexicon = Lexicon(emptyArray(), emptyArray())

        fun load(context: Context): Lexicon {
            val text = context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
            val array = JSONArray(text)
            val n = array.length()
            val list = ArrayList<String>(n)
            for (i in 0 until n) {
                val raw = array.optString(i, "")
                // 词库用 U+180A NIRUGU 给分离元音垫了一根横线（ᠪᠠᠭ᠎ᠠ 会画出一道杠），
                // 纸面标准写法里没有这根线：只留 MVS，NIRUGU 全部去掉。
                val w = raw.replace("\u180A", "")
                if (w.isNotEmpty()) list.add(w)
            }
            list.addAll(context.options().getStringSet("personal",null).orEmpty())
            val sorted = list.distinct().sortedWith(compareBy<String> { foldStatic(it) }.thenBy { it })
            val words = sorted.toTypedArray()
            val folded = sorted.map { foldStatic(it) }.toTypedArray()
            return Lexicon(folded, words)
        }

        private fun foldStatic(text: String): String {
            val sb = StringBuilder(text.length)
            for (ch in text) {
                if (ch.isMongolControl()) continue
                sb.append(if (ch == '\u1828') '\u1829' else ch)
            }
            return sb.toString()
        }
    }
}

/**
 * 去掉只影响字形的控制符，字母一个不动。
 * 与 fold 的区别：这里**不**把 ᠨ(U+1828) 换成 ᠩ(U+1829)，所以可以用来看「字面是否一致」。
 */
private fun stripControls(text: String): String {
    val sb = StringBuilder(text.length)
    for (ch in text) if (!ch.isMongolControl()) sb.append(ch)
    return sb.toString()
}

/**
 * 只影响字形、不影响读音的控制符：NIRUGU U+180A、FVS U+180B–U+180F（含 MVS）。
 * 词库用 `ᠭ + MVS + NIRUGU + ᠠ` 这种写法表示「小 ᠪᠠᠭ᠎ᠠ」这类分离元音，
 * 匹配时必须忽略它们，否则这 1080 个词永远搜不到。
 */
private fun Char.isMongolControl(): Boolean = code in 0x180A..0x180F
