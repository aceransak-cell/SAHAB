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
        onStatus(
            if (changed) "مستوى سطوع الشاشة الآن $safe%."
            else "تعذر تغيير سطوع الشاشة."
        )
    }
}
