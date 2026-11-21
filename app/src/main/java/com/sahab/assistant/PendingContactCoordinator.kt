package com.sahab.assistant

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * Resolves pending voice-selected contacts and opens a reviewable dialer screen.
 * The Android permission request remains routed through the hosting Activity.
 */
internal class PendingContactCoordinator(
    private val activity: Activity,
    private val requestCode: Int,
    private val onStatus: (String) -> Unit
) {

    fun handlePendingSelection() {
        val prefs = activity.getSharedPreferences(SahabVoiceService.PREFS, Activity.MODE_PRIVATE)
        val name = prefs.getString(SahabVoiceService.KEY_PENDING_CONTACT, null) ?: return
        if (activity.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            onStatus("امنح إذن جهات الاتصال لاختيار الشخص: $name")
            activity.requestPermissions(
                arrayOf(android.Manifest.permission.READ_CONTACTS),
                requestCode
            )
            return
        }

        prefs.edit().remove(SahabVoiceService.KEY_PENDING_CONTACT).apply()
        val matches = try {
            ContactLookup.find(activity, name)
        } catch (_: Exception) {
            emptyList()
        }

        when (matches.size) {
            0 -> onStatus("لم أجد جهة اتصال باسم $name")
            1 -> openDialer(matches.first())
            else -> AlertDialog.Builder(activity)
                .setTitle("أي شخص تقصد؟")
                .setItems(matches.map { "${it.name} — ${it.phone}" }.toTypedArray()) { _, which ->
                    openDialer(matches[which])
                }
                .setNegativeButton("إلغاء", null)
                .show()
        }
    }

    private fun openDialer(contact: SahabContactMatch) {
        PendingContactMemory.clear()
        onStatus("جهزت شاشة الاتصال. راجع الرقم واضغط اتصال.")
        activity.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(contact.phone)))
        )
    }
}
