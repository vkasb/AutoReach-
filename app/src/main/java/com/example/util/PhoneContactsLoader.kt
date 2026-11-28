package com.example.util

import android.content.Context
import android.provider.ContactsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DevicePhoneContact(
    val id: String,
    val name: String,
    val rawPhone: String,
    val normalizedPhone: String,
    val alreadyInDb: Boolean
)

object PhoneContactsLoader {
    suspend fun loadDeviceContacts(
        context: Context,
        existingPhones: Set<String>
    ): Result<List<DevicePhoneContact>> = withContext(Dispatchers.IO) {
        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone._ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val seenPhones = HashSet<String>()
            val results = mutableListOf<DevicePhoneContact>()

            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val phoneCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getString(idCol) ?: "" else ""
                    val name = if (nameCol >= 0) cursor.getString(nameCol)?.trim().orEmpty() else ""
                    val rawPhone = if (phoneCol >= 0) cursor.getString(phoneCol)?.trim().orEmpty() else ""
                    val normalized = PhoneNormalizer.normalize(rawPhone) ?: continue
                    if (seenPhones.add(normalized)) {
                        results.add(
                            DevicePhoneContact(
                                id = "${id}_$normalized",
                                name = name.ifEmpty { normalized },
                                rawPhone = rawPhone,
                                normalizedPhone = normalized,
                                alreadyInDb = existingPhones.contains(normalized)
                            )
                        )
                    }
                }
            }
            Result.success(results)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
