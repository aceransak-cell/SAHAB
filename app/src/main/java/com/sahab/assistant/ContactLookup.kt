package com.sahab.assistant

import android.content.Context
import android.provider.ContactsContract

data class SahabContactMatch(val name: String, val phone: String)

object ContactLookup {
    fun find(context: Context, spokenName: String): List<SahabContactMatch> {
        val results = mutableListOf<SahabContactMatch>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%${spokenName.trim()}%")
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            args,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val phoneIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex).orEmpty()
                val phone = cursor.getString(phoneIndex).orEmpty()
                if (phone.isNotBlank()) results.add(SahabContactMatch(name, phone))
            }
        }
        return results.distinctBy { it.phone }
    }
}
