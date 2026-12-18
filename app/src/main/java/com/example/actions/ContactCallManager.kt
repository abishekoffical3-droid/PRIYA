package com.example.actions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class ContactEntry(
    val name: String,
    val phoneNumber: String
)

class ContactCallManager(private val context: Context) {

    fun hasContactPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCallPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Finds contacts matching a query string.
     */
    fun searchContacts(query: String): List<ContactEntry> {
        if (!hasContactPermission()) return emptyList()
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) return emptyList()

        val results = mutableListOf<ContactEntry>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$trimmedQuery%")

        try {
            val cursor: Cursor? = context.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )

            cursor?.use {
                val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (it.moveToNext()) {
                    val name = it.getString(nameIndex) ?: ""
                    val number = it.getString(numberIndex) ?: ""
                    if (name.isNotEmpty() && number.isNotEmpty()) {
                        results.add(ContactEntry(name, number))
                    }
                }
            }

            // Fallback: scan full phone list for multi-token or punctuation variations
            if (results.isEmpty()) {
                val queryTokens = trimmedQuery.lowercase()
                    .split(Regex("\\s+"))
                    .filter { it.length >= 2 }
                val allCursor: Cursor? = context.contentResolver.query(
                    uri,
                    projection,
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )
                allCursor?.use {
                    val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (it.moveToNext()) {
                        val name = it.getString(nameIndex) ?: ""
                        val number = it.getString(numberIndex) ?: ""
                        if (name.isNotEmpty() && number.isNotEmpty()) {
                            val lowerName = name.lowercase()
                            val normName = lowerName.replace(Regex("[^a-z0-9\\p{L}]"), "")
                            val normQuery = trimmedQuery.lowercase().replace(Regex("[^a-z0-9\\p{L}]"), "")
                            val tokenHit = queryTokens.isNotEmpty() && queryTokens.all { tok -> lowerName.contains(tok) }
                            val normHit = normQuery.length >= 2 && normName.contains(normQuery)
                            if (tokenHit || normHit) {
                                results.add(ContactEntry(name, number))
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val distinct = results.distinctBy { it.phoneNumber.replace(" ", "").replace("-", "") }
        val lowerQ = trimmedQuery.lowercase()
        return distinct.sortedWith(
            compareByDescending<ContactEntry> { it.name.equals(trimmedQuery, ignoreCase = true) }
                .thenByDescending { it.name.lowercase().startsWith(lowerQ) }
                .thenBy { it.name.lowercase() }
        )
    }

    /**
     * Helper to retrieve phone number for a given contact name.
     */
    fun getPhoneNumberForContact(name: String): String? {
        val clean = name.trim()
        if (clean.replace("+", "").replace("-", "").replace(" ", "").all { it.isDigit() }) {
            return clean
        }
        val contacts = searchContacts(clean)
        return contacts.firstOrNull()?.phoneNumber
    }

    /**
     * Initiates a phone call to a phone number or contact name.
     * Uses ACTION_CALL if permission is granted, otherwise falls back to ACTION_DIAL.
     */
    fun makePhoneCall(target: String): Pair<Boolean, String> {
        val cleanQuery = target.trim()
        val isNumeric = cleanQuery.replace("+", "").replace("-", "").replace(" ", "").all { it.isDigit() }

        var phoneNumberToCall = ""
        var displayName = cleanQuery

        if (isNumeric && cleanQuery.length >= 3) {
            phoneNumberToCall = cleanQuery
        } else {
            // Search contact
            val foundContacts = searchContacts(cleanQuery)
            if (foundContacts.isNotEmpty()) {
                val matched = foundContacts.first()
                phoneNumberToCall = matched.phoneNumber
                displayName = matched.name
            } else if (!hasContactPermission()) {
                return Pair(false, "Contact permission is required to search '$cleanQuery'. Please grant Contact Access.")
            } else {
                return Pair(false, "No contact found matching '$cleanQuery' in phonebook.")
            }
        }

        val cleanNumber = phoneNumberToCall.replace(" ", "").replace("-", "")
        return try {
            val intentAction = if (hasCallPermission()) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val intent = Intent(intentAction, Uri.parse("tel:$cleanNumber")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Pair(true, "Calling $displayName ($phoneNumberToCall)...")
        } catch (e: Exception) {
            Pair(false, "Unable to initiate call: ${e.localizedMessage}")
        }
    }
}
