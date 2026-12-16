package com.ren.biqiye.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo

object InputPrivacy {
    fun isPassword(type:Int):Boolean {
        val variation=type and InputType.TYPE_MASK_VARIATION
        return when(type and InputType.TYPE_MASK_CLASS){
            InputType.TYPE_CLASS_TEXT -> when(variation){
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> true
                else -> false
            }
            InputType.TYPE_CLASS_NUMBER -> variation==InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }
    fun blockLearning(password:Boolean,flags:Int)=
        password || flags and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0

    fun directText(key:Char,mapped:String?):String? =
        if(!key.isLetter())key.toString()
        else mapped?.takeIf{it.isNotEmpty() && it.all{c->c.code in 0x1800..0x18af}}
}
