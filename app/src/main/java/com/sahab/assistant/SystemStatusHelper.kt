package com.sahab.assistant

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SystemStatusHelper {
    fun batteryStatus(context: Context): String {
        val status: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = status?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level < 0 || scale <= 0) return "تعذر قراءة نسبة البطارية من النظام حالياً."
        val percent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
        val charging = (status?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1) in setOf(
            BatteryManager.BATTERY_STATUS_CHARGING,
            BatteryManager.BATTERY_STATUS_FULL
        )
        val warning = if (percent <= 15) "تحذير: مستوى البطارية منخفض. " else ""
        return warning + "نسبة شحن البطارية الحالية $percent بالمئة" +
            if (charging) "، والجهاز موصول بالشاحن." else "."
    }

    fun currentTime(): String {
        val formatter = SimpleDateFormat("h:mm a", Locale("ar"))
        return "الوقت الحالي ${formatter.format(Date())}."
    }
}
