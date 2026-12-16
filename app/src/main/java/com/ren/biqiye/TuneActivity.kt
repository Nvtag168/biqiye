package com.ren.biqiye

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView

/** 布局和显示调节页：键盘高度、整体字号，跟键盘内「调节」共用同一份 KbPrefs。 */
class TuneActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tune)

        val heightBar = findViewById<SeekBar>(R.id.seekHeight)
        val heightValue = findViewById<TextView>(R.id.seekHeightValue)
        val scaleBar = findViewById<SeekBar>(R.id.seekScale)
        val scaleValue = findViewById<TextView>(R.id.seekScaleValue)

        heightBar.max = (KbPrefs.HEIGHT_MAX - KbPrefs.HEIGHT_MIN) / KbPrefs.HEIGHT_STEP
        heightBar.progress = (KbPrefs.heightDp(this) - KbPrefs.HEIGHT_MIN) / KbPrefs.HEIGHT_STEP
        heightValue.text = "${KbPrefs.heightDp(this)} dp"

        scaleBar.max = (KbPrefs.SCALE_MAX - KbPrefs.SCALE_MIN) / KbPrefs.SCALE_STEP
        scaleBar.progress = (KbPrefs.scalePct(this) - KbPrefs.SCALE_MIN) / KbPrefs.SCALE_STEP
        scaleValue.text = "${KbPrefs.scalePct(this)}%"

        heightBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = KbPrefs.HEIGHT_MIN + progress * KbPrefs.HEIGHT_STEP
                heightValue.text = "$value dp"
                if (fromUser) KbPrefs.saveHeight(this@TuneActivity, value)
            }

            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })

        scaleBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = KbPrefs.SCALE_MIN + progress * KbPrefs.SCALE_STEP
                scaleValue.text = "$value%"
                if (fromUser) KbPrefs.saveScale(this@TuneActivity, value)
            }

            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })

        findViewById<Button>(R.id.btnTuneDone).setOnClickListener { finish() }
    }
}
