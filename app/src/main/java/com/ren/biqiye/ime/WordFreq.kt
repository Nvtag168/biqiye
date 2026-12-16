package com.ren.biqiye.ime

import android.content.Context
import android.content.SharedPreferences

/**
 * 选词频次：同一次安装内记住你点过哪些候选，点得多的排前面。
 *
 * 只存"这个词被点过几次"，不存任何原文句子；一个词一条，最多几十 KB。
 */
object WordFreq {

    private const val FILE = "biqiye_words"
    private const val PREFIX = "w_"

    private var prefs: SharedPreferences? = null
    private val cache = HashMap<String, Int>()

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    fun count(word: String): Int {
        cache[word]?.let { return it }
        val v = prefs?.getInt(PREFIX + word, 0) ?: 0
        cache[word] = v
        return v
    }

    fun recent(word:String) = prefs?.getLong("t_"+word,0L) ?: 0L

    fun clear(c:Context) {
        cache.clear()
        c.getSharedPreferences(FILE,0).edit().clear().apply()
    }

    fun bump(word: String) {
        val next = count(word) + 1
        cache[word] = next
        prefs?.edit()?.putInt(PREFIX + word, next)?.putLong("t_"+word,System.currentTimeMillis())?.apply()
    }
}
