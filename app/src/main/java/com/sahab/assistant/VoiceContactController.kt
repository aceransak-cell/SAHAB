package com.sahab.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * Resolves spoken contact names and prepares a dialer screen for user confirmation.
 * Calls are never placed automatically.
 */
internal class VoiceContactController(
    private val context: Context,
    private val onStatus: (String) -> Unit
) {

    fun call(name: String) {
        val ordinal = when (name.trim().lowercase().replace(" ", "")) {
            "الاول", "اول", "الاولى", "اولى", "الرقمالاول", "رقم1", "1" -> 0
            "الثاني", "الثانية", "ثاني", "ثانيه", "الرقمثاني", "الرقمالثاني", "رقم2", "2" -> 1
            "الثالث", "الثالثة", "ثالث", "الرقمالثالث", "رقم3", "3" -> 2
            "الرابع", "الرابعة", "رابع", "الرقمالرابع", "رقم4", "4" -> 3
            else -> -1
        }
        if (ordinal >= 0) {
            val contact = PendingContactMemory.get(ordinal)
            context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE)
                .edit().remove(SahabVoiceService.KEY_PENDING_CONTACT).apply()
            if (contact == null) {
                onStatus("لا توجد قائمة اختيار حديثة. اطلب الاتصال باسم الشخص أولاً.")
                return
            }
            val opened = SahabAccessibilityService.launchIntent(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(contact.phone)))
            )
            if (opened) PendingContactMemory.clear()
            onStatus(
                if (opened) "أرسلت طلب فتح شاشة الاتصال للرقم المختار. راجع الرقم وأكد الاتصال بنفسك."
                else "تعذر فتح شاشة الاتصال للرقم المختار."
            )
            return
        }

        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            PendingContactMemory.clear()
            context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE)
                .edit().putString(SahabVoiceService.KEY_PENDING_CONTACT, name).apply()
            onStatus("افتح سحاب وامنحه إذن جهات الاتصال لإكمال طلب الاتصال.")
            return
        }

        context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE)
            .edit().remove(SahabVoiceService.KEY_PENDING_CONTACT).apply()
        val matches = try {
            ContactLookup.find(context, name)
        } catch (_: Exception) {
            emptyList()
        }

        when (matches.size) {
            0 -> {
                PendingContactMemory.clear()
                onStatus("لم أجد جهة الاتصال المطلوبة.")
            }
            1 -> {
                PendingContactMemory.clear()
                val contact = matches.first()
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(contact.phone)))
                val opened = SahabAccessibilityService.launchIntent(intent)
                if (opened) {
                    onStatus("أرسلت طلب فتح شاشة الاتصال. راجع الرقم وأكد الاتصال بنفسك.")
                } else {
                    context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE)
                        .edit().putString(SahabVoiceService.KEY_PENDING_CONTACT, name).apply()
                    onStatus("اضغط إشعار سحاب لفتح شاشة الاتصال.")
                }
            }
            else -> {
                PendingContactMemory.store(matches)
                onStatus("وجدت عدة أرقام مطابقة. قل: اتصل بالأول أو اتصل بالثاني لاختيار الرقم.")
            }
        }
    }
}
