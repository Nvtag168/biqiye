package com.ren.biqiye.ime

import android.content.Context
import org.json.JSONArray

/**
 * 候选词词库：assets/words.json 里全部是传统蒙古文整词（Unicode U+1800–U+18AF）。
 * 数据来源：https://github.com/sura0111/writtenMongolianKeyboard 的 dictionary.json（MIT），
 * 由传统蒙文词表生成，共 27609 词。
 *
 * 匹配规则：把输入的蒙古文字母做「折叠」后按前缀查词：
 *  - 去掉 FVS1–4（U+180B–U+180E）这类只影响字形的变体选择符
 *  - ᠨ U+1828 与 ᠩ U+1829 视为等价（同一音节位置的不同写法，输入法只有 26 键）
 */
class Lexicon private constructor(
    private val folded: Array<String>,
    private val words: Array<String>
) {

    private fun fold(text: String): String = foldStatic(text)

    /** 返回以 query 为前缀的候选词，最多 limit 条。
     *  排序：完全等于输入的优先 → 点过的次数多的优先 → 短的优先 → 码位顺序。
     *  先在本前缀下取一批（SCAN）再排序，避免"先截前 12 条再排"把常用词挤掉。 */
    fun candidates(query: String, limit: Int = 12, freq: (String) -> Int = { 0 }): List<String> {
        val q = fold(query)
        if (q.isEmpty()) return emptyList()
        var lo = 0
        var hi = folded.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (folded[mid] < q) lo = mid + 1 else hi = mid
        }
        val pool = ArrayList<String>(SCAN)
        var i = lo
        while (i < folded.size && folded[i].startsWith(q) && pool.size < SCAN) {
            pool.add(words[i])
            i++
        }
        if (pool.isEmpty()) return emptyList()
        return pool.sortedWith(
            compareByDescending<String> {
                when {
                    fold(it) == q -> 2        // 整词就是它（可能只是多了正字法需要的 MVS）
                    it.startsWith(query) -> 1 // 字面前缀一致，后面的字由词库补
                    else -> 0                 // 只靠折叠（去 FVS、ᠨ↔ᠩ）才 match 上的
                }
            }
                .thenByDescending { freq(it) }
                .thenBy { it.length }
                .thenBy { it }
        ).take(limit)
    }

    /**
     * 补全上屏文本：字母**用你手上敲的那串**，但词库里紧跟在这个字母后面的变体符
     * （MVS U+180E 等）要原样带过来 —— 它不是可选装饰，是决定前一个字母收尾形的东西，
     * 丢了就会写成另一个字（例：小 ᠪᠠᠭ᠎ᠠ 丢了 MVS 就变成 ᠪᠠᠭᠠ，ᠭ 的形状是错的）。
     */
    fun complete(query: String, word: String): String {
        val sb = StringBuilder(query.length + 4)
        var i = 0
        var qi = 0
        while (qi < query.length) {
            val qch = query[qi]
            if (qch.isMongolControl()) {
                if (qch != '\u180A') sb.append(qch)
                qi++
                continue
            }
            if (i >= word.length) {
                sb.append(query, qi, query.length)
                return sb.toString()
            }
            while (i < word.length && word[i].isMongolControl()) {
                if (word[i] != '\u180A') sb.append(word[i])
                i++
            }
            if (i >= word.length) {
                sb.append(query, qi, query.length)
                return sb.toString()
            }
            sb.append(qch)
            i++
            qi++
            while (i < word.length && word[i].isMongolControl()) {
                if (word[i] != '\u180A') sb.append(word[i])
                i++
            }
        }
        sb.append(word, i, word.length)
        return sb.toString()
    }

    val size: Int get() = words.size

    companion object {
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
            val sorted = list.sortedWith(compareBy<String> { foldStatic(it) }.thenBy { it })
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
 * 只影响字形、不影响读音的控制符：NIRUGU U+180A、FVS1–4 U+180B–U+180E（含 MVS）。
 * 词库用 `ᠭ + MVS + NIRUGU + ᠠ` 这种写法表示「小 ᠪᠠᠭ᠎ᠠ」这类分离元音，
 * 匹配时必须忽略它们，否则这 1080 个词永远搜不到。
 */
private fun Char.isMongolControl(): Boolean = code in 0x180A..0x180E
