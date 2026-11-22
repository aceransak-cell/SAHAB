package com.sahab.assistant

import android.content.Context
import android.provider.Settings

/**
 * Applies bounded screen-brightness changes through Android's system settings.
 */
internal class VoiceBrightnessController(
    private val context: Context,
    private val onStatus: (String) -> Unit
) {

    fun adjust(delta: Int) {
        if (!Settings.System.canWrite(context)) {
            onStatus("اسمح لسحاب بتعديل إعدادات النظام أولاً")
            return
        }
        val current = Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            128
        )
        val percent = BrightnessPolicy.fromSystemValue(current)
        set(BrightnessPolicy.adjust(percent, delta))
    }

    fun set(percent: Int) {
        if (!Settings.System.canWrite(context)) {
            onStatus("اسمح لسحاب بتعديل إعدادات النظام أولاً")
            return
        }
        val safe = BrightnessPolicy.clampPercent(percent)
        val changed = Settings.System.putInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            BrightnessPolicy.toSystemValue(safe)
        )
        val actual = Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            -1
        )
        val verified = changed && actual == BrightnessPolicy.toSystemValue(safe)
        onStatus(
            if (verified) "تحققت من ضبط سطوع الشاشة إلى $safe%."
            else "طلبت ضبط سطوع الشاشة إلى $safe%، لكن تعذر التحقق من القيمة الفعلية."
        )
    }
}
