package fr.librexperia.messages.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.LruCache
import fr.librexperia.messages.util.PhoneNumbers

/** Contact proposé dans « Nouveau message ». */
data class ContactSuggestion(
    val contactId: Long,
    val name: String,
    val number: String,
    val label: String,
    val photoUri: String?,
)

/** Résolution numéro → contact, avec cache. */
class ContactResolver(private val context: Context) {
    private val cache = LruCache<String, Participant>(512)

    private fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun clear() = cache.evictAll()

    fun resolve(address: String): Participant {
        val key = PhoneNumbers.key(address)
        cache.get(key)?.let { return it.copy(address = address) }
        val p = lookup(address)
        cache.put(key, p)
        return p
    }

    private fun lookup(address: String): Participant {
        if (!hasPermission() || address.isBlank()) return Participant(address)
        if (address.contains('@')) return lookupEmail(address)
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI),
                null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) Participant(address, c.getString(1), c.getString(2), c.getLong(0)) else null
            }
        }.getOrNull() ?: Participant(address)
    }

    private fun lookupEmail(address: String): Participant {
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Email.CONTENT_LOOKUP_URI, Uri.encode(address))
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.DISPLAY_NAME, ContactsContract.Data.PHOTO_THUMBNAIL_URI),
                null, null, null,
            )?.use { c -> if (c.moveToFirst()) Participant(address, c.getString(1), c.getString(2), c.getLong(0)) else null }
        }.getOrNull() ?: Participant(address)
    }

    /** Contacts dont le nom ou le numéro correspond à [query]. */
    fun search(query: String, limit: Int = 30): List<ContactSuggestion> {
        if (!hasPermission() || query.isBlank()) return emptyList()
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(query.trim()))
        val out = ArrayList<ContactSuggestion>()
        val seen = HashSet<String>()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.TYPE,
                    ContactsContract.CommonDataKinds.Phone.LABEL,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ),
                null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
            )?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val number = c.getString(2) ?: continue
                    val k = c.getLong(0).toString() + PhoneNumbers.key(number)
                    if (!seen.add(k)) continue
                    val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, c.getInt(3), c.getString(4)).toString()
                    out += ContactSuggestion(c.getLong(0), c.getString(1) ?: number, number, label.lowercase(), c.getString(5))
                }
            }
        }
        return out
    }
}
