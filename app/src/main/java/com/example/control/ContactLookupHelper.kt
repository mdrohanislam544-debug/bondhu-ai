package com.example.control

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat

private const val TAG = "ContactLookupHelper"

internal data class ContactMatch(
    val displayName: String,
    val rawPhone: String,
    val whatsappDigits: String,
    val score: Int
)

internal class ContactLookupHelper(private val context: Context) {

    fun hasReadContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    fun findBestContact(friendQuery: String): ContactMatch? {
        val query = friendQuery.trim()
        if (query.isEmpty() || !hasReadContactsPermission()) return null

        var bestMatch: ContactMatch? = null
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIdx < 0 || numIdx < 0) return null

                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val rawNumber = cursor.getString(numIdx)?.trim().orEmpty()
                    if (name.isEmpty() || rawNumber.isEmpty()) continue

                    val score = FriendNameMatcher.scoreMatch(name, query)
                    if (score >= 58) {
                        val waDigits = normalizeWhatsAppDigits(rawNumber)
                        if (waDigits.length >= 8 && (bestMatch == null || score > bestMatch!!.score)) {
                            bestMatch = ContactMatch(
                                displayName = name,
                                rawPhone = rawNumber,
                                whatsappDigits = waDigits,
                                score = score
                            )
                        }
                    }
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to query contacts", e)
        }

        return bestMatch
    }

    companion object {
        fun normalizeWhatsAppDigits(rawPhone: String): String {
            val cleaned = rawPhone.trim()
            val digitsOnly = cleaned.filter { it.isDigit() }
            if (digitsOnly.isEmpty()) return ""
            return when {
                cleaned.startsWith("+") -> digitsOnly
                digitsOnly.startsWith("00") && digitsOnly.length > 8 -> digitsOnly.drop(2)
                // Bangladesh local mobile numbers (e.g. 017XXXXXXXX -> 88017XXXXXXXX)
                digitsOnly.length == 11 && digitsOnly.startsWith("01") -> "88$digitsOnly"
                else -> digitsOnly
            }
        }
    }
}
