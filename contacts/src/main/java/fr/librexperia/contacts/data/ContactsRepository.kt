package fr.librexperia.contacts.data

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Profile
import android.provider.ContactsContract.RawContacts
import fr.librexperia.contacts.logic.AddressField
import fr.librexperia.contacts.logic.Birthday
import fr.librexperia.contacts.logic.ContactSummary
import fr.librexperia.contacts.logic.EmailField
import fr.librexperia.contacts.logic.PhoneField
import fr.librexperia.contacts.vcard.VCardContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

/**
 * Accès à la base de contacts Android (ContactsContract). Toutes les lectures et
 * écritures se font hors du fil principal. Les favoris sont la colonne STARRED,
 * partagée avec l'app Téléphone et toutes les autres apps.
 */
class ContactsRepository(private val context: Context) {
    private val resolver: ContentResolver get() = context.contentResolver

    /** Émet à l'abonnement puis à chaque modification de la base de contacts. */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(ContactsContract.AUTHORITY_URI, true, observer)
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    // ------------------------------------------------------------------ lecture

    suspend fun loadSummaries(): List<ContactSummary> = withContext(Dispatchers.IO) {
        class Acc(
            val id: Long,
            val lookup: String,
            val display: String,
            val photo: String?,
            val starred: Boolean,
            val nameRawId: Long,
        ) {
            var given = ""
            var family = ""
            var nameFromPrimary = false
            var org = ""
            val phones = mutableListOf<String>()
            val emails = mutableListOf<String>()
        }

        val map = LinkedHashMap<Long, Acc>()
        resolver.query(
            Contacts.CONTENT_URI,
            arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI, Contacts.STARRED, Contacts.NAME_RAW_CONTACT_ID),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                map[id] = Acc(id, c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getString(3), c.getInt(4) != 0, c.getLong(5))
            }
        }
        if (map.isEmpty()) return@withContext emptyList()

        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data.CONTACT_ID, Data.RAW_CONTACT_ID, Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3),
            "${Data.MIMETYPE} IN (?,?,?,?)",
            arrayOf(StructuredName.CONTENT_ITEM_TYPE, Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val acc = map[c.getLong(0)] ?: continue
                val raw = c.getLong(1)
                when (c.getString(2)) {
                    StructuredName.CONTENT_ITEM_TYPE -> {
                        val fromPrimary = raw == acc.nameRawId
                        if (!acc.nameFromPrimary || fromPrimary) {
                            val g = c.getString(4).orEmpty()
                            val f = c.getString(5).orEmpty()
                            if (g.isNotBlank() || f.isNotBlank() || fromPrimary) {
                                acc.given = g
                                acc.family = f
                                acc.nameFromPrimary = fromPrimary
                            }
                        }
                    }
                    Phone.CONTENT_ITEM_TYPE -> c.getString(3)?.takeIf { it.isNotBlank() }?.let { acc.phones += it }
                    Email.CONTENT_ITEM_TYPE -> c.getString(3)?.takeIf { it.isNotBlank() }?.let { acc.emails += it }
                    Organization.CONTENT_ITEM_TYPE -> if (acc.org.isBlank()) acc.org = c.getString(3).orEmpty()
                }
            }
        }
        map.values.map {
            ContactSummary(
                id = it.id,
                lookupKey = it.lookup,
                displayName = it.display,
                givenName = it.given,
                familyName = it.family,
                organization = it.org,
                photoUri = it.photo,
                starred = it.starred,
                phones = it.phones.distinct(),
                emails = it.emails.distinct(),
            )
        }
    }

    /** « Ma fiche » (profil de l'appareil), ou null si elle n'existe pas encore. */
    suspend fun loadProfile(): ContactSummary? = withContext(Dispatchers.IO) {
        runCatching {
            resolver.query(
                Profile.CONTENT_URI,
                arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI),
                null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    ContactSummary(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), photoUri = c.getString(3))
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    /** Retrouve un contact à partir d'une URI reçue d'une autre app (lookup, contact ou contact brut). */
    suspend fun resolve(uri: Uri): ContactRef? = withContext(Dispatchers.IO) {
        runCatching {
            val target = when {
                uri.toString().startsWith(RawContacts.CONTENT_URI.toString()) -> RawContacts.getContactLookupUri(resolver, uri)
                else -> uri
            } ?: return@runCatching null
            resolver.query(Contacts.lookupContact(resolver, target) ?: target, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY), null, null, null)
                ?.use { c -> if (c.moveToFirst()) ContactRef(c.getLong(0), c.getString(1).orEmpty()) else null }
        }.getOrNull()
    }

    private fun contactUri(ref: ContactRef): Uri? {
        if (ref.isProfile) return Profile.CONTENT_URI
        val lookupUri = Contacts.getLookupUri(ref.id, ref.lookupKey)
        return runCatching { Contacts.lookupContact(resolver, lookupUri) }.getOrNull()
            ?: ContentUris.withAppendedId(Contacts.CONTENT_URI, ref.id)
    }

    private fun accountOf(type: String?, name: String?): ContactAccount = when {
        type == null && name == null -> ContactAccount.Phone
        type == GOOGLE_TYPE -> ContactAccount(type, name, "Google · ${name.orEmpty()}", ContactAccount.Kind.Google)
        type != null && SIM_TYPE_HINTS.any { type.contains(it, ignoreCase = true) } ->
            ContactAccount(type, name, "SIM" + (name?.let { " · $it" } ?: ""), ContactAccount.Kind.Sim)
        type != null && LOCAL_TYPE_HINTS.any { type.contains(it, ignoreCase = true) } ->
            ContactAccount(type, name, "Téléphone", ContactAccount.Kind.Phone)
        else -> ContactAccount(type, name, name ?: type.orEmpty(), ContactAccount.Kind.Other)
    }

    suspend fun loadDetail(ref: ContactRef): ContactDetail? = withContext(Dispatchers.IO) {
        val uri = contactUri(ref) ?: return@withContext null
        var detail: ContactDetail? = null
        var nameRawId = -1L
        resolver.query(
            uri,
            arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.STARRED, Contacts.PHOTO_URI, Contacts.PHOTO_THUMBNAIL_URI, Contacts.CUSTOM_RINGTONE, Contacts.NAME_RAW_CONTACT_ID),
            null, null, null,
        )?.use { c ->
            if (!c.moveToFirst()) return@use
            nameRawId = c.getLong(7)
            detail = ContactDetail(
                ref = ContactRef(c.getLong(0), c.getString(1).orEmpty(), ref.isProfile),
                displayName = c.getString(2).orEmpty(),
                starred = c.getInt(3) != 0,
                photoUri = c.getString(4),
                thumbnailUri = c.getString(5),
                customRingtone = c.getString(6),
                rawContacts = emptyList(),
                primaryRawId = null,
            )
        }
        var d = detail ?: return@withContext null
        val contactId = d.ref.id

        // Contacts bruts et leurs comptes.
        val raws = mutableListOf<RawInfo>()
        val rawUri = if (ref.isProfile) Profile.CONTENT_RAW_CONTACTS_URI else RawContacts.CONTENT_URI
        resolver.query(
            rawUri,
            arrayOf(RawContacts._ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME),
            "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0",
            arrayOf(contactId.toString()),
            null,
        )?.use { c ->
            while (c.moveToNext()) raws += RawInfo(c.getLong(0), accountOf(c.getString(1), c.getString(2)))
        }
        val primary = raws.firstOrNull { it.id == nameRawId }?.id ?: raws.firstOrNull()?.id
        d = d.copy(rawContacts = raws, primaryRawId = primary)

        // Données.
        val dataUri = if (ref.isProfile) Uri.withAppendedPath(Profile.CONTENT_URI, Contacts.Data.CONTENT_DIRECTORY) else Data.CONTENT_URI
        val phones = mutableListOf<Item<PhoneField>>()
        val emails = mutableListOf<Item<EmailField>>()
        val addresses = mutableListOf<Item<AddressField>>()
        resolver.query(
            dataUri,
            DATA_PROJECTION,
            if (ref.isProfile) null else "${Data.CONTACT_ID}=?",
            if (ref.isProfile) null else arrayOf(contactId.toString()),
            "${Data.IS_SUPER_PRIMARY} DESC, ${Data.IS_PRIMARY} DESC, ${Data._ID} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val dataId = c.getLong(0)
                val raw = c.getLong(1)
                val primaryName = raw == primary
                fun s(i: Int) = c.getString(i).orEmpty()
                when (c.getString(2)) {
                    StructuredName.CONTENT_ITEM_TYPE -> if (d.nameDataId == null || primaryName) {
                        d = d.copy(nameDataId = dataId, givenName = s(4), familyName = s(5), prefix = s(6), middleName = s(7), suffix = s(8))
                    }
                    Phone.CONTENT_ITEM_TYPE -> s(3).takeIf { it.isNotBlank() }?.let { num ->
                        if (phones.none { it.value.number == num }) {
                            phones += Item(PhoneField(num, AndroidMapping.phoneKind(c.getInt(4)), c.getString(5)), dataId, raw)
                        }
                    }
                    Email.CONTENT_ITEM_TYPE -> s(3).takeIf { it.isNotBlank() }?.let { mail ->
                        if (emails.none { it.value.address.equals(mail, true) }) {
                            emails += Item(EmailField(mail, AndroidMapping.emailKind(c.getInt(4)), c.getString(5)), dataId, raw)
                        }
                    }
                    StructuredPostal.CONTENT_ITEM_TYPE -> {
                        var a = AddressField(
                            street = s(6),
                            city = s(9),
                            region = s(10),
                            postcode = s(11),
                            country = s(12),
                            kind = AndroidMapping.addressKind(c.getInt(4)),
                            customLabel = c.getString(5),
                        )
                        if (a.isBlank && s(3).isNotBlank()) a = a.copy(street = s(3))
                        if (!a.isBlank) addresses += Item(a, dataId, raw)
                    }
                    Event.CONTENT_ITEM_TYPE -> if (c.getInt(4) == Event.TYPE_BIRTHDAY && d.birthdayDataId == null) {
                        d = d.copy(birthdayDataId = dataId, birthday = Birthday.parse(s(3)))
                    }
                    Note.CONTENT_ITEM_TYPE -> if (d.noteDataId == null || (primaryName && d.note.isBlank())) {
                        if (s(3).isNotBlank() || d.noteDataId == null) d = d.copy(noteDataId = dataId, note = s(3))
                    }
                    Organization.CONTENT_ITEM_TYPE -> if (d.orgDataId == null) {
                        d = d.copy(orgDataId = dataId, organization = s(3), jobTitle = s(6))
                    }
                    Nickname.CONTENT_ITEM_TYPE -> if (d.nicknameDataId == null) {
                        d = d.copy(nicknameDataId = dataId, nickname = s(3))
                    }
                    Photo.CONTENT_ITEM_TYPE -> if (d.photoDataId == null || primaryName) {
                        d = d.copy(photoDataId = dataId)
                    }
                }
            }
        }
        d.copy(phones = phones, emails = emails, addresses = addresses)
    }

    /** Photo en taille réelle (ou miniature) d'un contact, en octets. */
    suspend fun photoBytes(d: ContactDetail): ByteArray? = withContext(Dispatchers.IO) {
        val uri = (d.photoUri ?: d.thumbnailUri)?.let(Uri::parse) ?: return@withContext null
        runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
    }

    // --------------------------------------------------------------- écriture

    /**
     * Crée (si [existing] est nul) ou met à jour un contact. Les champs supprimés sont
     * effacés de leur contact brut d'origine, les ajouts vont dans le contact brut principal.
     * Renvoie la référence du contact enregistré.
     */
    suspend fun save(draft: ContactDraft, existing: ContactDetail?, profile: Boolean = false): ContactRef? = withContext(Dispatchers.IO) {
        val ops = ArrayList<ContentProviderOperation>()
        val rawId: Long?
        if (existing == null || existing.primaryRawId == null) {
            val rawInsertUri = if (profile || existing?.ref?.isProfile == true) Profile.CONTENT_RAW_CONTACTS_URI else RawContacts.CONTENT_URI
            ops += ContentProviderOperation.newInsert(rawInsertUri)
                .withValue(RawContacts.ACCOUNT_TYPE, draft.account.type)
                .withValue(RawContacts.ACCOUNT_NAME, draft.account.name)
                .build()
            rawId = null
        } else {
            rawId = existing.primaryRawId
        }

        fun insert(mime: String, values: Map<String, Any?>): ContentProviderOperation {
            val b = ContentProviderOperation.newInsert(Data.CONTENT_URI)
            if (rawId == null) b.withValueBackReference(Data.RAW_CONTACT_ID, 0) else b.withValue(Data.RAW_CONTACT_ID, rawId)
            b.withValue(Data.MIMETYPE, mime)
            values.forEach { (k, v) -> b.withValue(k, v) }
            return b.build()
        }

        fun update(dataId: Long, values: Map<String, Any?>) =
            ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Data.CONTENT_URI, dataId)).apply {
                values.forEach { (k, v) -> withValue(k, v) }
            }.build()

        fun delete(dataId: Long) = ContentProviderOperation.newDelete(ContentUris.withAppendedId(Data.CONTENT_URI, dataId)).build()

        /** Champ unique (nom, entreprise, note…) : insère, met à jour ou efface. */
        fun single(mime: String, dataId: Long?, blank: Boolean, values: Map<String, Any?>) {
            when {
                dataId != null && blank -> ops += delete(dataId)
                dataId != null -> ops += update(dataId, values)
                !blank -> ops += insert(mime, values)
            }
        }

        single(
            StructuredName.CONTENT_ITEM_TYPE, existing?.nameDataId,
            draft.givenName.isBlank() && draft.familyName.isBlank(),
            mapOf(
                StructuredName.GIVEN_NAME to draft.givenName.trim(),
                StructuredName.FAMILY_NAME to draft.familyName.trim(),
                StructuredName.DISPLAY_NAME to null,
            ),
        )
        single(
            Organization.CONTENT_ITEM_TYPE, existing?.orgDataId,
            draft.organization.isBlank() && draft.jobTitle.isBlank(),
            mapOf(Organization.COMPANY to draft.organization.trim(), Organization.TITLE to draft.jobTitle.trim().ifEmpty { null }),
        )
        single(Nickname.CONTENT_ITEM_TYPE, existing?.nicknameDataId, draft.nickname.isBlank(), mapOf(Nickname.NAME to draft.nickname.trim()))
        single(Note.CONTENT_ITEM_TYPE, existing?.noteDataId, draft.note.isBlank(), mapOf(Note.NOTE to draft.note.trim()))
        single(
            Event.CONTENT_ITEM_TYPE, existing?.birthdayDataId, draft.birthday == null,
            mapOf(Event.TYPE to Event.TYPE_BIRTHDAY, Event.START_DATE to draft.birthday?.toStorage()),
        )

        when (val p = draft.photo) {
            PhotoChange.Unchanged -> Unit
            PhotoChange.Remove -> existing?.photoDataId?.let { ops += delete(it) }
            is PhotoChange.Set -> {
                val values = mapOf<String, Any?>(Photo.PHOTO to p.jpeg, Data.IS_SUPER_PRIMARY to 1)
                val id = existing?.photoDataId
                if (id != null) ops += update(id, values) else ops += insert(Photo.CONTENT_ITEM_TYPE, values)
            }
        }

        fun <T> list(
            mime: String,
            old: List<Item<T>>,
            new: List<Item<T>>,
            blank: (T) -> Boolean,
            values: (T) -> Map<String, Any?>,
        ) {
            val kept = new.filter { !blank(it.value) }
            val keptIds = kept.mapNotNull { it.dataId }.toSet()
            old.forEach { o -> if (o.dataId != null && o.dataId !in keptIds) ops += delete(o.dataId) }
            kept.forEach { n ->
                val before = old.firstOrNull { it.dataId != null && it.dataId == n.dataId }
                when {
                    before == null -> ops += insert(mime, values(n.value))
                    before.value != n.value -> ops += update(n.dataId!!, values(n.value))
                }
            }
        }

        list(Phone.CONTENT_ITEM_TYPE, existing?.phones.orEmpty(), draft.phones, { it.number.isBlank() }) {
            mapOf(Phone.NUMBER to it.number.trim(), Phone.TYPE to AndroidMapping.phoneType(it.kind), Phone.LABEL to it.customLabel)
        }
        list(Email.CONTENT_ITEM_TYPE, existing?.emails.orEmpty(), draft.emails, { it.address.isBlank() }) {
            mapOf(Email.ADDRESS to it.address.trim(), Email.TYPE to AndroidMapping.emailType(it.kind), Email.LABEL to it.customLabel)
        }
        list(StructuredPostal.CONTENT_ITEM_TYPE, existing?.addresses.orEmpty(), draft.addresses, { it.isBlank }) {
            mapOf(
                StructuredPostal.STREET to it.street.trim(),
                StructuredPostal.POSTCODE to it.postcode.trim(),
                StructuredPostal.CITY to it.city.trim(),
                StructuredPostal.REGION to it.region.trim(),
                StructuredPostal.COUNTRY to it.country.trim(),
                StructuredPostal.FORMATTED_ADDRESS to null,
                StructuredPostal.TYPE to AndroidMapping.addressType(it.kind),
                StructuredPostal.LABEL to it.customLabel,
            )
        }

        if (ops.isEmpty()) return@withContext existing?.ref
        val results = resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        if (existing != null && existing.primaryRawId != null) {
            // La clé de recherche peut changer avec le nom : on la relit.
            return@withContext resolve(Contacts.getLookupUri(existing.ref.id, existing.ref.lookupKey))
                ?.copy(isProfile = existing.ref.isProfile) ?: existing.ref
        }
        val newRaw = results.firstOrNull()?.uri ?: return@withContext null
        val raw = ContentUris.parseId(newRaw)
        val isProfile = profile || existing?.ref?.isProfile == true
        if (isProfile) {
            return@withContext loadProfile()?.let { ContactRef(it.id, it.lookupKey, true) }
        }
        resolver.query(
            ContentUris.withAppendedId(RawContacts.CONTENT_URI, raw),
            arrayOf(RawContacts.CONTACT_ID), null, null, null,
        )?.use { c ->
            if (c.moveToFirst()) {
                val contactId = c.getLong(0)
                resolver.query(ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId), arrayOf(Contacts.LOOKUP_KEY), null, null, null)
                    ?.use { l -> if (l.moveToFirst()) ContactRef(contactId, l.getString(0).orEmpty()) else null }
            } else {
                null
            }
        }
    }

    suspend fun setStarred(ref: ContactRef, starred: Boolean) = withContext(Dispatchers.IO) {
        val uri = contactUri(ref) ?: return@withContext
        resolver.update(uri, android.content.ContentValues().apply { put(Contacts.STARRED, if (starred) 1 else 0) }, null, null)
    }

    suspend fun setRingtone(ref: ContactRef, ringtone: String?) = withContext(Dispatchers.IO) {
        val uri = contactUri(ref) ?: return@withContext
        resolver.update(uri, android.content.ContentValues().apply { put(Contacts.CUSTOM_RINGTONE, ringtone) }, null, null)
    }

    suspend fun delete(ref: ContactRef) = withContext(Dispatchers.IO) {
        if (ref.isProfile) {
            resolver.delete(Profile.CONTENT_RAW_CONTACTS_URI, null, null)
        } else {
            contactUri(ref)?.let { resolver.delete(it, null, null) }
        }
    }

    /** Fusionne plusieurs contacts en un seul (exceptions d'agrégation « garder ensemble »). */
    suspend fun merge(contactIds: List<Long>) = withContext(Dispatchers.IO) {
        if (contactIds.size < 2) return@withContext
        val raws = contactIds.map { id ->
            val list = mutableListOf<Long>()
            resolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts._ID),
                "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0", arrayOf(id.toString()), null,
            )?.use { c -> while (c.moveToNext()) list += c.getLong(0) }
            list
        }
        val anchor = raws.firstOrNull { it.isNotEmpty() }?.first() ?: return@withContext
        val ops = ArrayList<ContentProviderOperation>()
        raws.flatten().filter { it != anchor }.forEach { other ->
            ops += ContentProviderOperation.newUpdate(AggregationExceptions.CONTENT_URI)
                .withValue(AggregationExceptions.TYPE, AggregationExceptions.TYPE_KEEP_TOGETHER)
                .withValue(AggregationExceptions.RAW_CONTACT_ID1, anchor)
                .withValue(AggregationExceptions.RAW_CONTACT_ID2, other)
                .build()
        }
        if (ops.isNotEmpty()) resolver.applyBatch(ContactsContract.AUTHORITY, ops)
    }

    /** Comptes où l'on peut créer un contact : téléphone, comptes synchronisés (Google…), SIM. */
    suspend fun writableAccounts(): List<ContactAccount> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, ContactAccount>()
        out[ContactAccount.Phone.key] = ContactAccount.Phone
        val writableTypes = ContentResolver.getSyncAdapterTypes()
            .filter { it.authority == ContactsContract.AUTHORITY && it.supportsUploading() }
            .map { it.accountType }
            .toSet()
        runCatching {
            AccountManager.get(context).accounts
                .filter { it.type in writableTypes }
                .forEach { a -> accountOf(a.type, a.name).let { out[it.key] = it } }
        }
        // Comptes déjà présents dans la base (si AccountManager ne les montre pas).
        runCatching {
            resolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME),
                "${RawContacts.DELETED}=0", null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val type = c.getString(0)
                    if (type != null && type in writableTypes) accountOf(type, c.getString(1)).let { out.putIfAbsent(it.key, it) }
                }
            }
        }
        runCatching {
            ContactsContract.SimContacts.getSimAccounts(resolver).forEach { sim ->
                val acc = ContactAccount(sim.accountType, sim.accountName, "SIM ${sim.simSlotIndex + 1}", ContactAccount.Kind.Sim)
                out[acc.key] = acc
            }
        }
        out.values.toList()
    }

    // ----------------------------------------------------------- vCard

    fun toVCard(d: ContactDetail, photo: ByteArray? = null) = VCardContact(
        givenName = d.givenName,
        familyName = d.familyName,
        middleName = d.middleName,
        prefix = d.prefix,
        suffix = d.suffix,
        formattedName = d.displayName,
        nickname = d.nickname,
        organization = d.organization,
        jobTitle = d.jobTitle,
        phones = d.phones.map { it.value },
        emails = d.emails.map { it.value },
        addresses = d.addresses.map { it.value },
        birthday = d.birthday,
        note = d.note,
        photo = photo,
    )

    /** Toutes les fiches, pour l'export (sans les photos, pour garder un fichier léger). */
    suspend fun exportAll(): List<VCardContact> = withContext(Dispatchers.IO) {
        loadSummaries().mapNotNull { s -> loadDetail(ContactRef(s.id, s.lookupKey))?.let { toVCard(it) } }
    }

    /** Importe des cartes dans le compte choisi. Renvoie le nombre de contacts créés. */
    suspend fun import(cards: List<VCardContact>, account: ContactAccount): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (card in cards) {
            val draft = ContactDraft(
                givenName = card.givenName.ifBlank { if (card.familyName.isBlank()) card.formattedName else "" },
                familyName = card.familyName,
                organization = card.organization,
                jobTitle = card.jobTitle,
                nickname = card.nickname,
                phones = card.phones.map { Item(it) },
                emails = card.emails.map { Item(it) },
                addresses = card.addresses.map { Item(it) },
                birthday = card.birthday,
                note = card.note,
                photo = card.photo?.let { PhotoChange.Set(it) } ?: PhotoChange.Unchanged,
                account = account,
            )
            if (!draft.isEmpty && runCatching { save(draft, null) }.getOrNull() != null) count++
        }
        count
    }

    companion object {
        const val GOOGLE_TYPE = "com.google"
        private val SIM_TYPE_HINTS = listOf("sim", "icc")
        private val LOCAL_TYPE_HINTS = listOf("local", "phone", "device", "pcsc")

        private val DATA_PROJECTION = arrayOf(
            Data._ID, // 0
            Data.RAW_CONTACT_ID, // 1
            Data.MIMETYPE, // 2
            Data.DATA1, // 3
            Data.DATA2, // 4
            Data.DATA3, // 5
            Data.DATA4, // 6
            Data.DATA5, // 7
            Data.DATA6, // 8
            Data.DATA7, // 9
            Data.DATA8, // 10
            Data.DATA9, // 11
            Data.DATA10, // 12
        )
    }
}
