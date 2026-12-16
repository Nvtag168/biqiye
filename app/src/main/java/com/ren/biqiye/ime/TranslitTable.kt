package com.ren.biqiye.ime

import android.content.Context
import org.json.JSONArray

/**
 * translit.json 里的一条映射。codepoints 形如 ["U+1820"]。
 *
 * v0.2 起语义变了：latin 只是"物理键位编号"，codepoints 是这个键对应的蒙古文字母本体，
 * tail 是辅音键自带的默认元音（桌面 IME 敲 b 会先出 ᠪᠠ，后面的元音会把这个 ᠠ 顶掉）。
 */
data class TranslitEntry(
    val latin: String,
    val kind: String,
    val codepoints: List<Int>,
    val tail: List<Int>,
    val glyph: String,
    val verified: Boolean
) {
    /** 只有 verified 且 codepoints 非空时才允许上屏，其余一律只进缓冲。 */
    val committedText: String? = if (verified && codepoints.isNotEmpty()) {
        buildString { codepoints.forEach { appendCodePoint(it) } }
    } else {
        null
    }

    /** 辅音键的默认元音，例如 b → ᠠ、k → ᠢ、f → ᠦ᠋。 */
    val tailText: String = buildString { tail.forEach { appendCodePoint(it) } }

    /** 元音键：按下后直接替换掉上一个辅音键的默认元音。 */
    val isVowel: Boolean =
        kind == "vowel" || (codepoints.size == 1 && codepoints[0] in 0x1820..0x1827)
}

/**
 * 映射表。唯一数据来源是 assets/translit.json，代码里没有任何内置的蒙古文。
 * 表可以是空的或全为未验证项，此时所有按键只进步 buffer，不上屏。
 */
class TranslitTable private constructor(private val entries: Map<String, TranslitEntry>) {

    fun entryFor(latin: String): TranslitEntry? = entries[latin]

    /** 在缓冲里找最长的、可以直接上屏的后缀（支持将来出现多字母组合）。 */
    fun longestCommittedSuffix(buffer: CharSequence, maxLen: Int = 4): TranslitEntry? {
        var len = minOf(maxLen, buffer.length)
        while (len >= 1) {
            val suffix = buffer.subSequence(buffer.length - len, buffer.length).toString()
            val entry = entries[suffix]
            if (entry?.committedText != null) return entry
            len--
        }
        return null
    }

    /** 该键是否有映射项但尚未验证 —— 有则在键面上显示 ─ 占位。 */
    fun needsPlaceholder(latin: Char): Boolean {
        val entry = entries[latin.toString()] ?: return false
        return entry.committedText == null
    }

    val size: Int get() = entries.size

    companion object {
        const val ASSET_NAME = "translit.json"

        fun empty(): TranslitTable = TranslitTable(emptyMap())

        fun load(context: Context): TranslitTable {
            val text = context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
            val array = JSONArray(text)
            val map = LinkedHashMap<String, TranslitEntry>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val latin = obj.optString("latin", "")
                if (latin.isEmpty()) continue
                val codesArray = obj.optJSONArray("codepoints") ?: continue
                val codes = ArrayList<Int>(codesArray.length())
                for (j in 0 until codesArray.length()) {
                    val raw = codesArray.optString(j, "")
                    parseCodePoint(raw)?.let { codes.add(it) }
                }
                val tailArray = obj.optJSONArray("tail")
                val tails = ArrayList<Int>()
                if (tailArray != null) {
                    for (j in 0 until tailArray.length()) {
                        parseCodePoint(tailArray.optString(j, ""))?.let { tails.add(it) }
                    }
                }
                map[latin] = TranslitEntry(
                    latin = latin,
                    kind = obj.optString("kind", ""),
                    codepoints = codes,
                    tail = tails,
                    glyph = obj.optString("glyph", ""),
                    verified = obj.optBoolean("verified", false)
                )
            }
            return TranslitTable(map)
        }

        /** "U+1820" / "1820" / "0x1820" 都可以。 */
        fun parseCodePoint(raw: String): Int? {
            val s = raw.trim()
            if (s.isEmpty()) return null
            val hex = when {
                s.startsWith("U+", true) -> s.substring(2)
                s.startsWith("0x", true) -> s.substring(2)
                else -> s
            }
            return try {
                hex.toInt(16).takeIf { it in 0x0..0x10FFFF }
            } catch (e: NumberFormatException) {
                null
            }
        }

        fun describeCodePoint(value: Int): String =
            "U+" + value.toString(16).uppercase().padStart(4, '0')

        /** 码位是否落在蒙古文区 U+1800–U+18AF。 */
        fun isMongolian(value: Int): Boolean = value in 0x1800..0x18AF
    }
}
