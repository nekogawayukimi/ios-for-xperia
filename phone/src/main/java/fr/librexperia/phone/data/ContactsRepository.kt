package fr.librexperia.phone.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.logic.T9
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Contact trouvé pour un numéro. */
data class ContactMatch(
    val contactId: Long,
    val lookupKey: String?,
    val name: String,
    val photoUri: String?,
    val label: String?,
    val customRingtone: String?,
) {
    val contactUri: Uri get() = ContactsContract.Contacts.getLookupUri(contactId, lookupKey)
}

/** Contact avec ses numéros (onglets Contacts et Favoris). */
data class PhoneContact(
    val id: Long,
    val lookupKey: String?,
    val name: String,
    val photoUri: String?,
    val starred: Boolean,
    val numbers: List<LabeledNumber>,
    val customRingtone: String?,
) {
    val contactUri: Uri get() = ContactsContract.Contacts.getLookupUri(id, lookupKey)
    val primary: LabeledNumber? get() = numbers.firstOrNull { it.isPrimary } ?: numbers.firstOrNull()
}

data class LabeledNumber(val number: String, val label: String, val isPrimary: Boolean)

class ContactsRepository(private val context: Context) {
    private val cache = ConcurrentHashMap<String, Optional>()

    /** Petit conteneur pour mémoriser aussi les numéros sans contact. */
    private data class Optional(val match: ContactMatch?)

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun invalidate() = cache.clear()

    /** Recherche le contact d'un numéro (cache en mémoire). Appel bloquant : hors fil principal. */
    fun lookupBlocking(number: String?): ContactMatch? {
        if (number.isNullOrBlank() || !hasPermission()) return null
        val key = PhoneNumbers.normalize(number)
        cache[key]?.let { return it.match }
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val match = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(PhoneLookup._ID, PhoneLookup.LOOKUP_KEY, PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_URI, PhoneLookup.TYPE, PhoneLookup.LABEL, PhoneLookup.CUSTOM_RINGTONE),
                null, null, null,
            )?.use { c ->
                if (!c.moveToFirst()) return@use null
                ContactMatch(
                    contactId = c.getLong(0),
                    lookupKey = c.getString(1),
                    name = c.getString(2) ?: return@use null,
                    photoUri = c.getString(3),
                    label = Phone.getTypeLabel(context.resources, c.getInt(4), c.getString(5)).toString().lowercase(),
                    customRingtone = c.getString(6),
                )
            }
        }.getOrNull()
        cache[key] = Optional(match)
        return match
    }

    suspend fun lookup(number: String?): ContactMatch? = withContext(Dispatchers.IO) { lookupBlocking(number) }

    fun isContactBlocking(number: String?): Boolean = lookupBlocking(number) != null

    /** Tous les contacts qui ont au moins un numéro, triés par nom. */
    suspend fun allWithPhones(): List<PhoneContact> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val byId = LinkedHashMap<Long, PhoneContact>()
        runCatching {
            context.contentResolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.CONTACT_ID, Phone.LOOKUP_KEY, Phone.DISPLAY_NAME_PRIMARY, Phone.PHOTO_URI, Phone.STARRED, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.IS_SUPER_PRIMARY, Phone.CUSTOM_RINGTONE),
                null, null, "${Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val number = c.getString(5) ?: continue
                    val labeled = LabeledNumber(
                        number,
                        Phone.getTypeLabel(context.resources, c.getInt(6), c.getString(7)).toString().lowercase(),
                        c.getInt(8) != 0,
                    )
                    val existing = byId[id]
                    if (existing == null) {
                        byId[id] = PhoneContact(
                            id, c.getString(1), c.getString(2) ?: number, c.getString(3), c.getInt(4) != 0, listOf(labeled), c.getString(9),
                        )
                    } else if (existing.numbers.none { PhoneNumbers.same(it.number, number) }) {
                        byId[id] = existing.copy(numbers = existing.numbers + labeled)
                    }
                }
            }
        }
        byId.values.toList()
    }

    suspend fun favorites(): List<PhoneContact> = allWithPhones().filter { it.starred }

    suspend fun t9Candidates(): List<T9.Candidate> = allWithPhones().flatMap { c ->
        c.numbers.map { T9.Candidate(c.name, it.number, it.label) }
    }

    /** Ajoute ou retire un contact des favoris (partagés avec l'app Contacts via le champ STARRED). */
    suspend fun setStarred(contactId: Long, starred: Boolean) = withContext(Dispatchers.IO) {
        runCatching {
            val v = ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0) }
            context.contentResolver.update(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId), v, null, null)
        }.isSuccess
    }

    /**
     * Sonnerie personnalisée d'un contact (null = sonnerie générale). Android la joue
     * lui-même à l'arrivée d'un appel de ce contact.
     */
    suspend fun setRingtone(contactId: Long, ringtone: Uri?) = withContext(Dispatchers.IO) {
        runCatching {
            val v = ContentValues().apply { put(ContactsContract.Contacts.CUSTOM_RINGTONE, ringtone?.toString()) }
            context.contentResolver.update(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId), v, null, null)
            invalidate()
        }.isSuccess
    }

    /** Id du contact choisi dans le sélecteur de numéros (Phone.CONTENT_URI). */
    suspend fun contactIdFromPhoneUri(uri: Uri): Pair<Long, String>? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(uri, arrayOf(Phone.CONTACT_ID, Phone.NUMBER), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) to (c.getString(1) ?: "") else null
            }
        }.getOrNull()
    }
}
