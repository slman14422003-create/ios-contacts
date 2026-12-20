package com.iosphone.app.data

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ContactsWriter {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingNotify: Runnable? = null

    private fun changed(context: Context) {
        val app = context.applicationContext
        val run = Runnable {
            com.iosuite.core.ContactCache.get(app).syncNow()
            com.iosuite.core.SuiteBridge.notifyContactsChanged(app)
            // The peers also hear about it a second time: a cold peer may have been busy starting up the first time.
            handler.postDelayed({ com.iosuite.core.SuiteBridge.notifyContactsChanged(app) }, 1_500L)
        }
        synchronized(this) {
            pendingNotify?.let { handler.removeCallbacks(it) }
            pendingNotify = run
        }
        handler.postDelayed(run, 150L)
    }

    /** Everything the editor (and the vCard importer) can write for one contact. */
    data class Draft(
        val prefix: String = "",
        val given: String = "",
        val middle: String = "",
        val family: String = "",
        val suffix: String = "",
        val nickname: String = "",
        val company: String = "",
        val jobTitle: String = "",
        val phones: List<ContactPhone> = emptyList(),
        val emails: List<ContactEmail> = emptyList(),
        val addresses: List<ContactAddress> = emptyList(),
        val events: List<ContactEvent> = emptyList(),
        val websites: List<String> = emptyList(),
        val note: String = "",
        val photo: ByteArray? = null,
    )

    /** What to do with the picture when a contact is saved. */
    sealed interface PhotoChange {
        data object Keep : PhotoChange
        data object Remove : PhotoChange
        class Replace(val jpeg: ByteArray) : PhotoChange
    }

    private class RawRef(val id: Long?, val backIndex: Int?)

    private class Phonetic(val given: String?, val middle: String?, val family: String?)

    /** Data kinds the editor owns. Everything else (IM, photo, ringtone, groups, custom kinds) is never touched by a save. */
    private val managedMimes = arrayOf(
        StructuredName.CONTENT_ITEM_TYPE,
        Phone.CONTENT_ITEM_TYPE,
        Email.CONTENT_ITEM_TYPE,
        Note.CONTENT_ITEM_TYPE,
        Organization.CONTENT_ITEM_TYPE,
        Nickname.CONTENT_ITEM_TYPE,
        StructuredPostal.CONTENT_ITEM_TYPE,
        Event.CONTENT_ITEM_TYPE,
        Website.CONTENT_ITEM_TYPE,
    )

    private fun dataInsert(ref: RawRef, mime: String): ContentProviderOperation.Builder {
        val b = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
        if (ref.id != null) {
            b.withValue(ContactsContract.Data.RAW_CONTACT_ID, ref.id)
        } else {
            b.withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, ref.backIndex!!)
        }
        return b.withValue(ContactsContract.Data.MIMETYPE, mime)
    }

    private fun deleteManaged(raw: Long): ContentProviderOperation =
        ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
            .withSelection(
                ContactsContract.Data.RAW_CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + " IN (" +
                    managedMimes.joinToString(",") { "?" } + ")",
                arrayOf(raw.toString()) + managedMimes,
            )
            .build()

    private fun deleteMime(raw: Long, mime: String): ContentProviderOperation =
        ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
            .withSelection(
                ContactsContract.Data.RAW_CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + "=?",
                arrayOf(raw.toString(), mime),
            )
            .build()

    private fun addDraftOps(ops: ArrayList<ContentProviderOperation>, ref: RawRef, d: Draft, phonetic: Phonetic?) {
        val hasName = listOf(d.prefix, d.given, d.middle, d.family, d.suffix).any { it.isNotBlank() }
        if (hasName || phonetic != null) {
            val b = dataInsert(ref, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.PREFIX, d.prefix.trim())
                .withValue(StructuredName.GIVEN_NAME, d.given.trim())
                .withValue(StructuredName.MIDDLE_NAME, d.middle.trim())
                .withValue(StructuredName.FAMILY_NAME, d.family.trim())
                .withValue(StructuredName.SUFFIX, d.suffix.trim())
            if (phonetic != null) {
                b.withValue(StructuredName.PHONETIC_GIVEN_NAME, phonetic.given)
                    .withValue(StructuredName.PHONETIC_MIDDLE_NAME, phonetic.middle)
                    .withValue(StructuredName.PHONETIC_FAMILY_NAME, phonetic.family)
            }
            ops.add(b.build())
        }
        for (p in d.phones) {
            val number = p.number.trim()
            if (number.isEmpty()) continue
            val b = dataInsert(ref, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, number).withValue(Phone.TYPE, p.type)
            if (p.type == Phone.TYPE_CUSTOM) b.withValue(Phone.LABEL, p.custom)
            ops.add(b.build())
        }
        for (e in d.emails) {
            val address = e.address.trim()
            if (address.isEmpty()) continue
            val b = dataInsert(ref, Email.CONTENT_ITEM_TYPE).withValue(Email.ADDRESS, address).withValue(Email.TYPE, e.type)
            if (e.type == Email.TYPE_CUSTOM) b.withValue(Email.LABEL, e.custom)
            ops.add(b.build())
        }
        for (a in d.addresses) {
            val text = a.text.trim()
            if (text.isEmpty()) continue
            val b = dataInsert(ref, StructuredPostal.CONTENT_ITEM_TYPE)
                .withValue(StructuredPostal.FORMATTED_ADDRESS, text)
                .withValue(StructuredPostal.TYPE, a.type)
            if (a.type == StructuredPostal.TYPE_CUSTOM) b.withValue(StructuredPostal.LABEL, a.custom)
            ops.add(b.build())
        }
        for (ev in d.events) {
            val date = ev.date.trim()
            if (date.isEmpty()) continue
            val b = dataInsert(ref, Event.CONTENT_ITEM_TYPE).withValue(Event.START_DATE, date).withValue(Event.TYPE, ev.type)
            if (ev.type == Event.TYPE_CUSTOM) b.withValue(Event.LABEL, ev.custom)
            ops.add(b.build())
        }
        for (w in d.websites.map { it.trim() }.filter { it.isNotEmpty() }) {
            ops.add(dataInsert(ref, Website.CONTENT_ITEM_TYPE).withValue(Website.URL, w).withValue(Website.TYPE, Website.TYPE_HOMEPAGE).build())
        }
        if (d.company.isNotBlank() || d.jobTitle.isNotBlank()) {
            ops.add(
                dataInsert(ref, Organization.CONTENT_ITEM_TYPE)
                    .withValue(Organization.COMPANY, d.company.trim())
                    .withValue(Organization.TITLE, d.jobTitle.trim())
                    .withValue(Organization.TYPE, Organization.TYPE_WORK)
                    .build(),
            )
        }
        if (d.nickname.isNotBlank()) {
            ops.add(
                dataInsert(ref, Nickname.CONTENT_ITEM_TYPE)
                    .withValue(Nickname.NAME, d.nickname.trim())
                    .withValue(Nickname.TYPE, Nickname.TYPE_DEFAULT)
                    .build(),
            )
        }
        if (d.note.isNotBlank()) {
            ops.add(dataInsert(ref, Note.CONTENT_ITEM_TYPE).withValue(Note.NOTE, d.note.trim()).build())
        }
    }

    private fun photoOp(ref: RawRef, jpeg: ByteArray): ContentProviderOperation =
        dataInsert(ref, Photo.CONTENT_ITEM_TYPE).withValue(Photo.PHOTO, jpeg).build()

    private fun newRaw(account: ContactSource?): ContentProviderOperation {
        val acc = account?.takeIf { !it.isDevice }
        return ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
            .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, acc?.type)
            .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, acc?.name)
            .build()
    }

    private fun rawIdsOf(resolver: android.content.ContentResolver, contactId: Long): List<Long> {
        val out = ArrayList<Long>()
        resolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            ContactsContract.RawContacts.CONTACT_ID + "=? AND " + ContactsContract.RawContacts.DELETED + "=0",
            arrayOf(contactId.toString()),
            ContactsContract.RawContacts._ID + " ASC",
        )?.use { c -> while (c.moveToNext()) out += c.getLong(0) }
        return out
    }

    /** The phonetic name of a card, so that rewriting the name does not wipe it. */
    private fun phoneticOf(resolver: android.content.ContentResolver, raw: Long): Phonetic? {
        val cols = arrayOf(StructuredName.PHONETIC_GIVEN_NAME, StructuredName.PHONETIC_MIDDLE_NAME, StructuredName.PHONETIC_FAMILY_NAME)
        return resolver.query(
            ContactsContract.Data.CONTENT_URI,
            cols,
            ContactsContract.Data.RAW_CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + "=?",
            arrayOf(raw.toString(), StructuredName.CONTENT_ITEM_TYPE),
            null,
        )?.use { c ->
            if (!c.moveToFirst()) return@use null
            val g = c.getString(0)
            val m = c.getString(1)
            val f = c.getString(2)
            if (g.isNullOrEmpty() && m.isNullOrEmpty() && f.isNullOrEmpty()) null else Phonetic(g, m, f)
        }
    }

    /**
     * Creates a contact ([existing] null) or rewrites the editor-owned data of an existing one. Data kinds the editor
     * does not own (IM, ringtone, groups, other apps' rows) are left exactly as they were.
     */
    suspend fun save(
        context: Context,
        existing: Contact?,
        draft: Draft,
        photo: PhotoChange = PhotoChange.Keep,
        account: ContactSource? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val ops = ArrayList<ContentProviderOperation>()
            if (existing != null) {
                // A contact can be made of several cards (phone + Google account...). The editor shows the data of all
                // of them, so the editor-owned data of every card is replaced and written once into the first card.
                val allRaw = rawIdsOf(resolver, existing.id)
                val rawId = allRaw.firstOrNull() ?: return@runCatching false
                val phonetic = phoneticOf(resolver, rawId)
                for (raw in allRaw) ops.add(deleteManaged(raw))
                val deleteCount = ops.size
                val ref = RawRef(rawId, null)
                addDraftOps(ops, ref, draft, phonetic)
                when (photo) {
                    PhotoChange.Keep -> Unit
                    PhotoChange.Remove -> for (raw in allRaw) ops.add(deleteMime(raw, Photo.CONTENT_ITEM_TYPE))
                    is PhotoChange.Replace -> {
                        for (raw in allRaw) ops.add(deleteMime(raw, Photo.CONTENT_ITEM_TYPE))
                        ops.add(photoOp(ref, photo.jpeg))
                    }
                }
                try {
                    resolver.applyBatch(ContactsContract.AUTHORITY, ops)
                } catch (e: Exception) {
                    // A read-only card refused the batch: fall back to replacing the data of the first card only.
                    if (allRaw.size < 2) throw e
                    val kept = ArrayList<ContentProviderOperation>()
                    kept.add(deleteManaged(rawId))
                    kept.addAll(ops.drop(deleteCount))
                    resolver.applyBatch(ContactsContract.AUTHORITY, kept)
                }
            } else {
                ops.add(newRaw(account))
                val ref = RawRef(null, 0)
                addDraftOps(ops, ref, draft, null)
                if (photo is PhotoChange.Replace) ops.add(photoOp(ref, photo.jpeg))
                resolver.applyBatch(ContactsContract.AUTHORITY, ops)
            }
            changed(context)
            true
        }.getOrDefault(false)
    }

    private fun insertOne(resolver: android.content.ContentResolver, d: Draft, account: ContactSource?): Boolean {
        val ops = ArrayList<ContentProviderOperation>()
        ops.add(newRaw(account))
        val ref = RawRef(null, 0)
        addDraftOps(ops, ref, d, null)
        d.photo?.let { ops.add(photoOp(ref, it)) }
        return runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, ops) }.isSuccess
    }

    /**
     * Inserts many contacts with few provider round trips (used by the vCard import). Batches stay small in operations
     * and in picture bytes (a provider call is limited to about 1 MB). A batch that fails is retried card by card, so
     * one bad card does not lose its neighbours. Returns how many contacts were saved.
     */
    suspend fun saveMany(
        context: Context,
        drafts: List<Draft>,
        account: ContactSource? = null,
    ): Int = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var saved = 0
        var ops = ArrayList<ContentProviderOperation>()
        var group = ArrayList<Draft>()
        var bytes = 0
        fun flush() {
            if (group.isEmpty()) return
            val ok = runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, ops) }.isSuccess
            if (ok) {
                saved += group.size
            } else {
                for (d in group) if (insertOne(resolver, d, account)) saved++
            }
            ops = ArrayList()
            group = ArrayList()
            bytes = 0
        }
        for (d in drafts) {
            val ref = RawRef(null, ops.size)
            ops.add(newRaw(account))
            addDraftOps(ops, ref, d, null)
            d.photo?.let {
                ops.add(photoOp(ref, it))
                bytes += it.size
            }
            group.add(d)
            if (ops.size >= 200 || bytes > 300_000) flush()
        }
        flush()
        if (saved > 0) changed(context)
        saved
    }

    /** Sets (or clears, when [uri] is null) the contact's own ringtone. */
    suspend fun setRingtone(context: Context, id: Long, uri: String?): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val values = ContentValues().apply { put(ContactsContract.Contacts.CUSTOM_RINGTONE, uri) }
            val ok = context.contentResolver.update(
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), values, null, null,
            ) > 0
            if (ok) changed(context)
            ok
        }.getOrDefault(false)
    }

    // ----- groups -----

    suspend fun createGroup(context: Context, title: String, account: ContactSource?): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val acc = account?.takeIf { !it.isDevice }
            val values = ContentValues().apply {
                put(ContactsContract.Groups.TITLE, title.trim())
                put(ContactsContract.Groups.GROUP_VISIBLE, 1)
                put(ContactsContract.Groups.ACCOUNT_NAME, acc?.name)
                put(ContactsContract.Groups.ACCOUNT_TYPE, acc?.type)
            }
            val uri = context.contentResolver.insert(ContactsContract.Groups.CONTENT_URI, values)
            if (uri != null) changed(context)
            uri?.lastPathSegment?.toLongOrNull()
        }.getOrNull()
    }

    suspend fun renameGroup(context: Context, id: Long, title: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val values = ContentValues().apply { put(ContactsContract.Groups.TITLE, title.trim()) }
            val ok = context.contentResolver.update(
                ContentUris.withAppendedId(ContactsContract.Groups.CONTENT_URI, id), values, null, null,
            ) > 0
            if (ok) changed(context)
            ok
        }.getOrDefault(false)
    }

    suspend fun deleteGroup(context: Context, id: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val ok = context.contentResolver.delete(
                ContentUris.withAppendedId(ContactsContract.Groups.CONTENT_URI, id), null, null,
            ) > 0
            if (ok) changed(context)
            ok
        }.getOrDefault(false)
    }

    private class RawInfo(val raw: Long, val contact: Long, val account: String)

    private fun rawInfos(resolver: android.content.ContentResolver, contactIds: Collection<Long>): List<RawInfo> {
        val out = ArrayList<RawInfo>()
        for (chunk in contactIds.chunked(80)) {
            val marks = chunk.joinToString(",") { "?" }
            resolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts._ID,
                    ContactsContract.RawContacts.CONTACT_ID,
                    ContactsContract.RawContacts.ACCOUNT_NAME,
                    ContactsContract.RawContacts.ACCOUNT_TYPE,
                ),
                ContactsContract.RawContacts.CONTACT_ID + " IN (" + marks + ") AND " + ContactsContract.RawContacts.DELETED + "=0",
                chunk.map { it.toString() }.toTypedArray(),
                null,
            )?.use { c ->
                while (c.moveToNext()) out += RawInfo(c.getLong(0), c.getLong(1), SourceKeys.of(c.getString(2), c.getString(3)))
            }
        }
        return out
    }

    /** Puts the contacts into [group]. A contact is added through its card that lives in the group's own account. */
    suspend fun addToGroup(context: Context, group: ContactGroup, contactIds: Collection<Long>): Int = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val groupKey = SourceKeys.of(group.accountName, group.accountType)
            val infos = rawInfos(resolver, contactIds)
            // Skip cards that already belong to the group.
            val already = HashSet<Long>()
            for (chunk in infos.map { it.raw }.chunked(80)) {
                resolver.query(
                    ContactsContract.Data.CONTENT_URI,
                    arrayOf(ContactsContract.Data.RAW_CONTACT_ID),
                    ContactsContract.Data.MIMETYPE + "=? AND " + GroupMembership.GROUP_ROW_ID + "=? AND " +
                        ContactsContract.Data.RAW_CONTACT_ID + " IN (" + chunk.joinToString(",") + ")",
                    arrayOf(GroupMembership.CONTENT_ITEM_TYPE, group.id.toString()),
                    null,
                )?.use { c -> while (c.moveToNext()) already += c.getLong(0) }
            }
            val ops = ArrayList<ContentProviderOperation>()
            val done = HashSet<Long>()
            for (info in infos) {
                if (info.account != groupKey || info.raw in already || info.contact in done) continue
                done += info.contact
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, info.raw)
                        .withValue(ContactsContract.Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE)
                        .withValue(GroupMembership.GROUP_ROW_ID, group.id)
                        .build(),
                )
            }
            for (chunk in ops.chunked(200)) resolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(chunk))
            if (ops.isNotEmpty()) changed(context)
            val covered = infos.filter { it.account == groupKey || it.raw in already }.map { it.contact }.toSet()
            covered.size
        }.getOrDefault(0)
    }

    suspend fun removeFromGroup(context: Context, groupId: Long, contactIds: Collection<Long>): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val raws = rawInfos(resolver, contactIds).map { it.raw }
            val ops = ArrayList<ContentProviderOperation>()
            for (chunk in raws.chunked(80)) {
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            ContactsContract.Data.MIMETYPE + "=? AND " + GroupMembership.GROUP_ROW_ID + "=? AND " +
                                ContactsContract.Data.RAW_CONTACT_ID + " IN (" + chunk.joinToString(",") + ")",
                            arrayOf(GroupMembership.CONTENT_ITEM_TYPE, groupId.toString()),
                        )
                        .build(),
                )
            }
            if (ops.isNotEmpty()) resolver.applyBatch(ContactsContract.AUTHORITY, ops)
            changed(context)
            true
        }.getOrDefault(false)
    }

    /** Makes the contact belong to exactly [wanted] among the editable [groups]. */
    suspend fun setGroupsFor(context: Context, contact: Contact, wanted: Set<Long>, groups: List<ContactGroup>): Boolean {
        var ok = true
        for (g in groups) {
            val has = g.id in contact.groupIds
            val want = g.id in wanted
            if (want && !has) ok = ok && addToGroup(context, g, listOf(contact.id)) > 0
            if (!want && has) ok = ok && removeFromGroup(context, g.id, listOf(contact.id))
        }
        return ok
    }

    /** Stars or un-stars several contacts at once. */
    suspend fun setStarredMany(context: Context, ids: Collection<Long>, starred: Boolean): Int = withContext(Dispatchers.IO) {
        var done = 0
        for (chunk in ids.chunked(100)) {
            val ok = runCatching {
                val ops = ArrayList<ContentProviderOperation>()
                for (id in chunk) {
                    ops.add(
                        ContentProviderOperation.newUpdate(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id))
                            .withValue(ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
                            .build(),
                    )
                }
                context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                true
            }.getOrDefault(false)
            if (ok) {
                done += chunk.size
                if (!starred) chunk.forEach { com.iosuite.core.ContactPrefs.removeFavorite(context, it) }
            }
        }
        if (done > 0) changed(context)
        done
    }

    suspend fun delete(context: Context, id: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val ok = context.contentResolver.delete(
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id),
                null,
                null,
            ) > 0
            if (ok) changed(context)
            ok
        }.getOrDefault(false)
    }

    /** Deletes many contacts in batches. Returns how many were sent for deletion. */
    suspend fun deleteMany(context: Context, ids: Collection<Long>): Int = withContext(Dispatchers.IO) {
        var done = 0
        for (chunk in ids.chunked(100)) {
            val ok = runCatching {
                val ops = ArrayList<ContentProviderOperation>()
                for (id in chunk) {
                    ops.add(
                        ContentProviderOperation.newDelete(
                            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id),
                        ).build(),
                    )
                }
                context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                true
            }.getOrDefault(false)
            if (ok) {
                done += chunk.size
                chunk.forEach { com.iosuite.core.ContactPrefs.removeFavorite(context, it) }
            }
        }
        if (done > 0) changed(context)
        done
    }

    /** Joins the cards into one contact without losing any data (keep-together aggregation). */
    suspend fun merge(context: Context, ids: List<Long>): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (ids.size < 2) return@runCatching false
            val resolver = context.contentResolver
            val raws = ArrayList<Long>()
            for (chunk in ids.chunked(50)) {
                val marks = chunk.joinToString(",") { "?" }
                resolver.query(
                    ContactsContract.RawContacts.CONTENT_URI,
                    arrayOf(ContactsContract.RawContacts._ID),
                    ContactsContract.RawContacts.CONTACT_ID + " IN (" + marks + ") AND " +
                        ContactsContract.RawContacts.DELETED + "=0",
                    chunk.map { it.toString() }.toTypedArray(),
                    null,
                )?.use { c -> while (c.moveToNext()) raws.add(c.getLong(0)) }
            }
            if (raws.size < 2) return@runCatching false
            val anchor = raws.first()
            val ops = ArrayList<ContentProviderOperation>()
            for (other in raws.drop(1)) {
                ops.add(
                    ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                        .withValue(
                            ContactsContract.AggregationExceptions.TYPE,
                            ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER,
                        )
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, anchor)
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, other)
                        .build(),
                )
            }
            resolver.applyBatch(ContactsContract.AUTHORITY, ops)
            changed(context)
            true
        }.getOrDefault(false)
    }

    suspend fun setStarred(context: Context, id: Long, starred: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val values = ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0) }
            val ok = context.contentResolver.update(
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id),
                values,
                null,
                null,
            ) > 0
            if (ok) {
                if (!starred) com.iosuite.core.ContactPrefs.removeFavorite(context, id)
                changed(context)
            }
            ok
        }.getOrDefault(false)
    }

    suspend fun block(context: Context, number: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (!BlockedNumberContract.canCurrentUserBlockNumbers(context)) return@runCatching false
            val values = ContentValues().apply {
                put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number)
            }
            context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, values) != null
        }.getOrDefault(false)
    }
}

object PhoneLabels {
    /** Types offered in the editor menu, in display order. */
    val types = listOf(
        Phone.TYPE_MOBILE, Phone.TYPE_HOME, Phone.TYPE_WORK, Phone.TYPE_MAIN, Phone.TYPE_WORK_MOBILE,
        Phone.TYPE_FAX_WORK, Phone.TYPE_FAX_HOME, Phone.TYPE_PAGER, Phone.TYPE_OTHER,
    )

    fun label(context: Context, type: Int, custom: String): String =
        Phone.getTypeLabel(context.resources, type, custom).toString().lowercase()

    /** The Android type for a vCard TEL type list such as HOME,VOICE or CELL. */
    fun typeOfVcard(params: String): Int {
        val p = params.uppercase()
        return when {
            p.contains("FAX") && p.contains("HOME") -> Phone.TYPE_FAX_HOME
            p.contains("FAX") -> Phone.TYPE_FAX_WORK
            p.contains("PAGER") -> Phone.TYPE_PAGER
            p.contains("CELL") && p.contains("WORK") -> Phone.TYPE_WORK_MOBILE
            p.contains("CELL") || p.contains("MOBILE") -> Phone.TYPE_MOBILE
            p.contains("HOME") -> Phone.TYPE_HOME
            p.contains("WORK") -> Phone.TYPE_WORK
            p.contains("MAIN") -> Phone.TYPE_MAIN
            p.contains("VOICE") -> Phone.TYPE_OTHER
            else -> Phone.TYPE_MOBILE
        }
    }

    fun vcardType(type: Int): String = when (type) {
        Phone.TYPE_HOME -> "HOME,VOICE"
        Phone.TYPE_WORK -> "WORK,VOICE"
        Phone.TYPE_WORK_MOBILE -> "WORK,CELL"
        Phone.TYPE_FAX_WORK -> "WORK,FAX"
        Phone.TYPE_FAX_HOME -> "HOME,FAX"
        Phone.TYPE_PAGER -> "PAGER"
        Phone.TYPE_MAIN, Phone.TYPE_OTHER -> "VOICE"
        else -> "CELL"
    }
}
