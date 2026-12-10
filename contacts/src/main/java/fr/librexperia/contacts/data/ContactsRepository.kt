package fr.librexperia.contacts.data

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.Relation
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.Profile
import android.provider.ContactsContract.RawContacts
import fr.librexperia.contacts.logic.AddressField
import fr.librexperia.contacts.logic.Birthday
import fr.librexperia.contacts.logic.ContactSummary
import fr.librexperia.contacts.logic.DateField
import fr.librexperia.contacts.logic.EmailField
import fr.librexperia.contacts.logic.PhoneField
import fr.librexperia.contacts.logic.RelationField
import fr.librexperia.contacts.logic.WebsiteField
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

    // ------------------------------------------------------------------ comptes

    private fun accountOf(type: String?, name: String?): ContactAccount = when {
        type == null && name == null -> ContactAccount.Phone
        type == GOOGLE_TYPE -> ContactAccount(type, name, "Google · ${name.orEmpty()}", ContactAccount.Kind.Google)
        type != null && SIM_TYPE_HINTS.any { type.contains(it, ignoreCase = true) } ->
            ContactAccount(type, name, "SIM" + (name?.let { " · $it" } ?: ""), ContactAccount.Kind.Sim)
        type != null && LOCAL_TYPE_HINTS.any { type.contains(it, ignoreCase = true) } ->
            ContactAccount(type, name, "Téléphone", ContactAccount.Kind.Phone)
        else -> ContactAccount(type, name, name ?: type.orEmpty(), ContactAccount.Kind.Other)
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

    /** Comptes de tous les contacts bruts, par fiche (pour le filtre « Listes »). */
    private fun rawAccountsByContact(): Map<Long, List<RawInfo>> {
        val map = HashMap<Long, MutableList<RawInfo>>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts._ID, RawContacts.CONTACT_ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME),
            "${RawContacts.DELETED}=0", null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                map.getOrPut(c.getLong(1)) { mutableListOf() } += RawInfo(c.getLong(0), accountOf(c.getString(2), c.getString(3)))
            }
        }
        return map
    }

    // ------------------------------------------------------------------ liste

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
            var nickname = ""
            val phones = mutableListOf<String>()
            val emails = mutableListOf<String>()
            val groups = HashSet<Long>()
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
            "${Data.MIMETYPE} IN (?,?,?,?,?,?)",
            arrayOf(
                StructuredName.CONTENT_ITEM_TYPE, Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE,
                Organization.CONTENT_ITEM_TYPE, Nickname.CONTENT_ITEM_TYPE, GroupMembership.CONTENT_ITEM_TYPE,
            ),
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
                    Nickname.CONTENT_ITEM_TYPE -> if (acc.nickname.isBlank()) acc.nickname = c.getString(3).orEmpty()
                    GroupMembership.CONTENT_ITEM_TYPE -> c.getString(3)?.toLongOrNull()?.let { acc.groups += it }
                }
            }
        }
        val raws = rawAccountsByContact()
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
                nickname = it.nickname,
                accountKeys = raws[it.id].orEmpty().map { r -> r.account.key }.toSet(),
                groupIds = it.groups,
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
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority != ContactsContract.AUTHORITY) return@withContext null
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

    // ------------------------------------------------------------------ fiches

    private class Header(
        val ref: ContactRef,
        val display: String,
        val starred: Boolean,
        val photo: String?,
        val thumb: String?,
        val ringtone: String?,
        val nameRawId: Long,
    )

    /** Ligne de la table Data : DATA1 à DATA10 dans [data] (index 0 à 9). */
    private class Row(val dataId: Long, val rawId: Long, val mime: String, val contactId: Long, val data: Array<String?>) {
        fun s(n: Int) = data[n - 1].orEmpty()
        fun i(n: Int) = data[n - 1]?.toIntOrNull() ?: 0
        fun nul(n: Int) = data[n - 1]
    }

    private fun readHeader(c: Cursor, isProfile: Boolean) = Header(
        ref = ContactRef(c.getLong(0), c.getString(1).orEmpty(), isProfile),
        display = c.getString(2).orEmpty(),
        starred = c.getInt(3) != 0,
        photo = c.getString(4),
        thumb = c.getString(5),
        ringtone = c.getString(6),
        nameRawId = c.getLong(7),
    )

    private fun readRows(uri: Uri, selection: String?, args: Array<String>?): List<Row> {
        val rows = mutableListOf<Row>()
        resolver.query(
            uri, DATA_PROJECTION, selection, args,
            "${Data.IS_SUPER_PRIMARY} DESC, ${Data.IS_PRIMARY} DESC, ${Data._ID} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                rows += Row(c.getLong(0), c.getLong(1), c.getString(2).orEmpty(), c.getLong(3), Array(10) { c.getString(4 + it) })
            }
        }
        return rows
    }

    private fun build(h: Header, raws: List<RawInfo>, rows: List<Row>): ContactDetail {
        val primary = raws.firstOrNull { it.id == h.nameRawId }?.id ?: raws.firstOrNull()?.id
        var d = ContactDetail(
            ref = h.ref,
            displayName = h.display,
            starred = h.starred,
            photoUri = h.photo,
            thumbnailUri = h.thumb,
            customRingtone = h.ringtone,
            rawContacts = raws,
            primaryRawId = primary,
        )
        val phones = mutableListOf<Item<PhoneField>>()
        val emails = mutableListOf<Item<EmailField>>()
        val addresses = mutableListOf<Item<AddressField>>()
        val websites = mutableListOf<Item<WebsiteField>>()
        val relations = mutableListOf<Item<RelationField>>()
        val dates = mutableListOf<Item<DateField>>()
        val groups = HashSet<Long>()
        for (r in rows) {
            val fromPrimary = r.rawId == primary
            when (r.mime) {
                StructuredName.CONTENT_ITEM_TYPE -> if (d.nameDataId == null || fromPrimary) {
                    d = d.copy(
                        nameDataId = r.dataId, givenName = r.s(2), familyName = r.s(3), prefix = r.s(4),
                        middleName = r.s(5), suffix = r.s(6), phoneticGivenName = r.s(7), phoneticFamilyName = r.s(9),
                    )
                }
                Phone.CONTENT_ITEM_TYPE -> r.s(1).takeIf { it.isNotBlank() }?.let { num ->
                    if (phones.none { it.value.number == num }) {
                        phones += Item(PhoneField(num, AndroidMapping.phoneKind(r.i(2)), r.nul(3)), r.dataId, r.rawId)
                    }
                }
                Email.CONTENT_ITEM_TYPE -> r.s(1).takeIf { it.isNotBlank() }?.let { mail ->
                    if (emails.none { it.value.address.equals(mail, true) }) {
                        emails += Item(EmailField(mail, AndroidMapping.emailKind(r.i(2)), r.nul(3)), r.dataId, r.rawId)
                    }
                }
                StructuredPostal.CONTENT_ITEM_TYPE -> {
                    var a = AddressField(
                        street = r.s(4), city = r.s(7), region = r.s(8), postcode = r.s(9), country = r.s(10),
                        kind = AndroidMapping.addressKind(r.i(2)), customLabel = r.nul(3),
                    )
                    if (a.isBlank && r.s(1).isNotBlank()) a = a.copy(street = r.s(1))
                    if (!a.isBlank) addresses += Item(a, r.dataId, r.rawId)
                }
                Website.CONTENT_ITEM_TYPE -> r.s(1).takeIf { it.isNotBlank() }?.let { url ->
                    websites += Item(WebsiteField(url, AndroidMapping2.websiteKind(r.i(2)), r.nul(3)), r.dataId, r.rawId)
                }
                Relation.CONTENT_ITEM_TYPE -> r.s(1).takeIf { it.isNotBlank() }?.let { name ->
                    relations += Item(RelationField(name, AndroidMapping2.relationKind(r.i(2)), r.nul(3)), r.dataId, r.rawId)
                }
                Event.CONTENT_ITEM_TYPE -> {
                    val date = Birthday.parse(r.s(1))
                    if (r.i(2) == Event.TYPE_BIRTHDAY) {
                        if (d.birthdayDataId == null) d = d.copy(birthdayDataId = r.dataId, birthday = date)
                    } else if (date != null) {
                        dates += Item(DateField(date, AndroidMapping2.dateKind(r.i(2)), r.nul(3)), r.dataId, r.rawId)
                    }
                }
                Note.CONTENT_ITEM_TYPE -> if (d.noteDataId == null || (fromPrimary && d.note.isBlank())) {
                    if (r.s(1).isNotBlank() || d.noteDataId == null) d = d.copy(noteDataId = r.dataId, note = r.s(1))
                }
                Organization.CONTENT_ITEM_TYPE -> if (d.orgDataId == null) {
                    d = d.copy(orgDataId = r.dataId, organization = r.s(1), jobTitle = r.s(4), department = r.s(5))
                }
                Nickname.CONTENT_ITEM_TYPE -> if (d.nicknameDataId == null) {
                    d = d.copy(nicknameDataId = r.dataId, nickname = r.s(1))
                }
                Photo.CONTENT_ITEM_TYPE -> if (d.photoDataId == null || fromPrimary) {
                    d = d.copy(photoDataId = r.dataId)
                }
                GroupMembership.CONTENT_ITEM_TYPE -> r.nul(1)?.toLongOrNull()?.let { groups += it }
            }
        }
        return d.copy(
            phones = phones, emails = emails, addresses = addresses,
            websites = websites, relations = relations, dates = dates, groupIds = groups,
        )
    }

    suspend fun loadDetail(ref: ContactRef): ContactDetail? = withContext(Dispatchers.IO) {
        val uri = contactUri(ref) ?: return@withContext null
        val header = resolver.query(uri, HEADER_PROJECTION, null, null, null)?.use { c ->
            if (c.moveToFirst()) readHeader(c, ref.isProfile) else null
        } ?: return@withContext null
        val contactId = header.ref.id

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
        val rows = if (ref.isProfile) {
            readRows(Uri.withAppendedPath(Profile.CONTENT_URI, Contacts.Data.CONTENT_DIRECTORY), null, null)
        } else {
            readRows(Data.CONTENT_URI, "${Data.CONTACT_ID}=?", arrayOf(contactId.toString()))
        }
        build(header, raws, rows)
    }

    /** Toutes les fiches en trois requêtes (export, partage multiple). */
    suspend fun loadAllDetails(onlyIds: Set<Long>? = null): List<ContactDetail> = withContext(Dispatchers.IO) {
        val headers = mutableListOf<Header>()
        resolver.query(Contacts.CONTENT_URI, HEADER_PROJECTION, null, null, Contacts.SORT_KEY_PRIMARY)?.use { c ->
            while (c.moveToNext()) {
                val h = readHeader(c, false)
                if (onlyIds == null || h.ref.id in onlyIds) headers += h
            }
        }
        val raws = rawAccountsByContact()
        val rows = readRows(Data.CONTENT_URI, "${Data.MIMETYPE}<>?", arrayOf(Photo.CONTENT_ITEM_TYPE)).groupBy { it.contactId }
        headers.map { h -> build(h, raws[h.ref.id].orEmpty(), rows[h.ref.id].orEmpty()) }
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
    suspend fun save(input: ContactDraft, existing: ContactDetail?, profile: Boolean = false): ContactRef? = withContext(Dispatchers.IO) {
        // Une carte SIM ne garde que le nom et un numéro : on n'envoie rien d'autre.
        val draft = if (existing == null && input.account.kind == ContactAccount.Kind.Sim) {
            ContactDraft(
                givenName = input.givenName,
                familyName = input.familyName,
                phones = input.phones.filter { it.value.number.isNotBlank() }.take(1),
                account = input.account,
            )
        } else {
            input
        }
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

        fun String.orNull() = trim().ifEmpty { null }

        single(
            StructuredName.CONTENT_ITEM_TYPE, existing?.nameDataId,
            draft.givenName.isBlank() && draft.familyName.isBlank() && !draft.hasStructuredNameExtras,
            mapOf(
                StructuredName.PREFIX to draft.prefix.orNull(),
                StructuredName.GIVEN_NAME to draft.givenName.orNull(),
                StructuredName.MIDDLE_NAME to draft.middleName.orNull(),
                StructuredName.FAMILY_NAME to draft.familyName.orNull(),
                StructuredName.SUFFIX to draft.suffix.orNull(),
                StructuredName.PHONETIC_GIVEN_NAME to draft.phoneticGivenName.orNull(),
                StructuredName.PHONETIC_FAMILY_NAME to draft.phoneticFamilyName.orNull(),
                StructuredName.DISPLAY_NAME to null,
            ),
        )
        single(
            Organization.CONTENT_ITEM_TYPE, existing?.orgDataId,
            draft.organization.isBlank() && draft.jobTitle.isBlank() && draft.department.isBlank(),
            mapOf(
                Organization.COMPANY to draft.organization.orNull(),
                Organization.TITLE to draft.jobTitle.orNull(),
                Organization.DEPARTMENT to draft.department.orNull(),
            ),
        )
        single(Nickname.CONTENT_ITEM_TYPE, existing?.nicknameDataId, draft.nickname.isBlank(), mapOf(Nickname.NAME to draft.nickname.trim()))
        single(Note.CONTENT_ITEM_TYPE, existing?.noteDataId, draft.note.isBlank(), mapOf(Note.NOTE to draft.note.trim()))
        single(
            Event.CONTENT_ITEM_TYPE, existing?.birthdayDataId, draft.birthday == null,
            mapOf(Event.TYPE to Event.TYPE_BIRTHDAY, Event.START_DATE to draft.birthday?.toStorage(), Event.LABEL to null),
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
        list(Website.CONTENT_ITEM_TYPE, existing?.websites.orEmpty(), draft.websites, { it.url.isBlank() }) {
            mapOf(Website.URL to it.url.trim(), Website.TYPE to AndroidMapping2.websiteType(it.kind), Website.LABEL to it.customLabel)
        }
        list(Relation.CONTENT_ITEM_TYPE, existing?.relations.orEmpty(), draft.relations, { it.name.isBlank() }) {
            mapOf(Relation.NAME to it.name.trim(), Relation.TYPE to AndroidMapping2.relationType(it.kind), Relation.LABEL to it.customLabel)
        }
        list(Event.CONTENT_ITEM_TYPE, existing?.dates.orEmpty(), draft.dates, { false }) {
            mapOf(Event.START_DATE to it.date.toStorage(), Event.TYPE to AndroidMapping2.dateType(it.kind), Event.LABEL to it.customLabel)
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
        resolver.update(uri, ContentValues().apply { put(Contacts.STARRED, if (starred) 1 else 0) }, null, null)
    }

    suspend fun setRingtone(ref: ContactRef, ringtone: String?) = withContext(Dispatchers.IO) {
        val uri = contactUri(ref) ?: return@withContext
        resolver.update(uri, ContentValues().apply { put(Contacts.CUSTOM_RINGTONE, ringtone) }, null, null)
    }

    suspend fun delete(ref: ContactRef) = withContext(Dispatchers.IO) {
        if (ref.isProfile) {
            resolver.delete(Profile.CONTENT_RAW_CONTACTS_URI, null, null)
        } else {
            contactUri(ref)?.let { resolver.delete(it, null, null) }
        }
    }

    suspend fun deleteMany(ids: Collection<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val ops = ArrayList<ContentProviderOperation>()
        ids.forEach { ops += ContentProviderOperation.newDelete(ContentUris.withAppendedId(Contacts.CONTENT_URI, it)).build() }
        ops.chunked(400).forEach { resolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(it)) }
    }

    private fun rawIdsOf(contactIds: Collection<Long>): Map<Long, List<RawInfo>> {
        if (contactIds.isEmpty()) return emptyMap()
        val map = HashMap<Long, MutableList<RawInfo>>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts._ID, RawContacts.CONTACT_ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME),
            "${RawContacts.DELETED}=0 AND ${RawContacts.CONTACT_ID} IN (${contactIds.joinToString(",")})",
            null, null,
        )?.use { c ->
            while (c.moveToNext()) map.getOrPut(c.getLong(1)) { mutableListOf() } += RawInfo(c.getLong(0), accountOf(c.getString(2), c.getString(3)))
        }
        return map
    }

    /** Fusionne plusieurs contacts en un seul (exceptions d'agrégation « garder ensemble »). */
    suspend fun merge(contactIds: List<Long>) = withContext(Dispatchers.IO) {
        if (contactIds.size < 2) return@withContext
        val byContact = rawIdsOf(contactIds)
        val raws = contactIds.map { id -> byContact[id].orEmpty().map { it.id } }
        val anchor = raws.firstOrNull { it.isNotEmpty() }?.first() ?: return@withContext
        val ops = ArrayList<ContentProviderOperation>()
        raws.flatten().filter { it != anchor }.forEach { other ->
            ops += aggregation(AggregationExceptions.TYPE_KEEP_TOGETHER, anchor, other)
        }
        if (ops.isNotEmpty()) resolver.applyBatch(ContactsContract.AUTHORITY, ops)
    }

    /** Dissocie une fiche liée : chaque contact brut redevient une fiche séparée. */
    suspend fun separate(ref: ContactRef) = withContext(Dispatchers.IO) {
        val raws = rawIdsOf(listOf(ref.id))[ref.id].orEmpty().map { it.id }
        if (raws.size < 2) return@withContext
        val ops = ArrayList<ContentProviderOperation>()
        for (i in raws.indices) for (j in i + 1 until raws.size) {
            ops += aggregation(AggregationExceptions.TYPE_KEEP_SEPARATE, raws[i], raws[j])
        }
        resolver.applyBatch(ContactsContract.AUTHORITY, ops)
    }

    private fun aggregation(type: Int, a: Long, b: Long) =
        ContentProviderOperation.newUpdate(AggregationExceptions.CONTENT_URI)
            .withValue(AggregationExceptions.TYPE, type)
            .withValue(AggregationExceptions.RAW_CONTACT_ID1, a)
            .withValue(AggregationExceptions.RAW_CONTACT_ID2, b)
            .build()

    // ------------------------------------------------------------------ listes

    /** Listes créées par l'utilisateur (groupes non système), avec leur nombre de membres. */
    suspend fun groups(): List<ContactGroup> = withContext(Dispatchers.IO) {
        val out = mutableListOf<ContactGroup>()
        runCatching {
            resolver.query(
                Groups.CONTENT_SUMMARY_URI,
                arrayOf(Groups._ID, Groups.TITLE, Groups.ACCOUNT_TYPE, Groups.ACCOUNT_NAME, Groups.GROUP_IS_READ_ONLY, Groups.SUMMARY_COUNT),
                "${Groups.DELETED}=0 AND ${Groups.SYSTEM_ID} IS NULL",
                null,
                "${Groups.TITLE} COLLATE LOCALIZED ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    out += ContactGroup(
                        id = c.getLong(0),
                        title = c.getString(1).orEmpty().ifBlank { "Sans titre" },
                        account = accountOf(c.getString(2), c.getString(3)),
                        count = c.getInt(5),
                        readOnly = c.getInt(4) != 0,
                    )
                }
            }
        }
        out
    }

    suspend fun createGroup(title: String, account: ContactAccount): Long? = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(Groups.TITLE, title.trim())
            put(Groups.ACCOUNT_TYPE, account.type)
            put(Groups.ACCOUNT_NAME, account.name)
            put(Groups.GROUP_VISIBLE, 1)
        }
        resolver.insert(Groups.CONTENT_URI, values)?.let { ContentUris.parseId(it) }
    }

    suspend fun renameGroup(id: Long, title: String) = withContext(Dispatchers.IO) {
        resolver.update(ContentUris.withAppendedId(Groups.CONTENT_URI, id), ContentValues().apply { put(Groups.TITLE, title.trim()) }, null, null)
    }

    suspend fun deleteGroup(id: Long) = withContext(Dispatchers.IO) {
        resolver.delete(ContentUris.withAppendedId(Groups.CONTENT_URI, id), null, null)
    }

    /**
     * Ajoute ou retire des fiches d'une liste. Une liste appartient à un compte : une
     * fiche n'y entre que si elle a un contact brut dans ce compte. Renvoie le nombre
     * de fiches modifiées.
     */
    suspend fun setGroupMembership(group: ContactGroup, contactIds: Collection<Long>, member: Boolean): Int = withContext(Dispatchers.IO) {
        if (contactIds.isEmpty()) return@withContext 0
        // Adhésions existantes : contact -> ids de ligne Data.
        val existing = HashMap<Long, MutableList<Long>>()
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data._ID, Data.CONTACT_ID),
            "${Data.MIMETYPE}=? AND ${GroupMembership.GROUP_ROW_ID}=? AND ${Data.CONTACT_ID} IN (${contactIds.joinToString(",")})",
            arrayOf(GroupMembership.CONTENT_ITEM_TYPE, group.id.toString()),
            null,
        )?.use { c -> while (c.moveToNext()) existing.getOrPut(c.getLong(1)) { mutableListOf() } += c.getLong(0) }

        val ops = ArrayList<ContentProviderOperation>()
        var changed = 0
        if (member) {
            val raws = rawIdsOf(contactIds)
            for (id in contactIds) {
                if (existing.containsKey(id)) continue
                val raw = raws[id].orEmpty().firstOrNull { it.account.key == group.account.key } ?: continue
                ops += ContentProviderOperation.newInsert(Data.CONTENT_URI)
                    .withValue(Data.RAW_CONTACT_ID, raw.id)
                    .withValue(Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE)
                    .withValue(GroupMembership.GROUP_ROW_ID, group.id)
                    .build()
                changed++
            }
        } else {
            existing.forEach { (_, dataIds) ->
                dataIds.forEach { ops += ContentProviderOperation.newDelete(ContentUris.withAppendedId(Data.CONTENT_URI, it)).build() }
                changed++
            }
        }
        ops.chunked(400).forEach { resolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(it)) }
        changed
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
        phoneticGivenName = d.phoneticGivenName,
        phoneticFamilyName = d.phoneticFamilyName,
        organization = d.organization,
        department = d.department,
        jobTitle = d.jobTitle,
        phones = d.phones.map { it.value },
        emails = d.emails.map { it.value },
        addresses = d.addresses.map { it.value },
        birthday = d.birthday,
        websites = d.websites.map { it.value },
        relations = d.relations.map { it.value },
        dates = d.dates.map { it.value },
        note = d.note,
        photo = photo,
    )

    /** Fiches pour l'export (sans les photos, pour garder un fichier léger). */
    suspend fun export(onlyIds: Set<Long>? = null): List<VCardContact> = loadAllDetails(onlyIds).map { toVCard(it) }

    /** Importe des cartes dans le compte choisi. Renvoie le nombre de contacts créés. */
    suspend fun import(cards: List<VCardContact>, account: ContactAccount): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (card in cards) {
            val draft = ContactDraft(
                prefix = card.prefix,
                givenName = card.givenName.ifBlank { if (card.familyName.isBlank()) card.formattedName else "" },
                middleName = card.middleName,
                familyName = card.familyName,
                suffix = card.suffix,
                phoneticGivenName = card.phoneticGivenName,
                phoneticFamilyName = card.phoneticFamilyName,
                organization = card.organization,
                department = card.department,
                jobTitle = card.jobTitle,
                nickname = card.nickname,
                phones = card.phones.map { Item(it) },
                emails = card.emails.map { Item(it) },
                addresses = card.addresses.map { Item(it) },
                websites = card.websites.map { Item(it) },
                relations = card.relations.map { Item(it) },
                dates = card.dates.map { Item(it) },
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

        private val HEADER_PROJECTION = arrayOf(
            Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.STARRED,
            Contacts.PHOTO_URI, Contacts.PHOTO_THUMBNAIL_URI, Contacts.CUSTOM_RINGTONE, Contacts.NAME_RAW_CONTACT_ID,
        )

        private val DATA_PROJECTION = arrayOf(
            Data._ID, Data.RAW_CONTACT_ID, Data.MIMETYPE, Data.CONTACT_ID,
            Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4, Data.DATA5,
            Data.DATA6, Data.DATA7, Data.DATA8, Data.DATA9, Data.DATA10,
        )
    }
}
