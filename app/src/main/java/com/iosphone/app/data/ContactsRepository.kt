package com.iosphone.app.data

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Im
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Contacts as ContactsTable
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

object ContactsRepository {
    suspend fun loadOne(context: Context, id: Long): Contact? = load(context, listOf(id)).firstOrNull()

    /** `col IN (1,2,3)` for a delta load; null = no filter (full load). Callers keep the id list small (<= 400). */
    private fun inIds(column: String, ids: Collection<Long>?): String? =
        ids?.let { "$column IN (" + it.joinToString(",") + ")" }

    /** A provider that answers null is a failure, not an empty address book: callers keep what they already show. */
    private fun ContentResolver.queryOrThrow(
        uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?,
    ): Cursor = query(uri, projection, selection, args, sort) ?: throw IllegalStateException("contacts provider unavailable")

    /**
     * Newest CONTACT_LAST_UPDATED_TIMESTAMP in the address book (0 when empty / unreadable). One LIMIT 1 query; if the
     * provider refuses that sort order it falls back to scanning the (id-less) timestamp column.
     */
    suspend fun newestStamp(context: Context): Long = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val col = ContactsTable.CONTACT_LAST_UPDATED_TIMESTAMP
        runCatching {
            resolver.queryOrThrow(ContactsTable.CONTENT_URI, arrayOf(col), null, null, "$col DESC LIMIT 1")
                .use { if (it.moveToFirst()) it.getLong(0) else 0L }
        }.getOrElse {
            var newest = 0L
            runCatching {
                resolver.queryOrThrow(ContactsTable.CONTENT_URI, arrayOf(col), null, null, null)
                    .use { c -> while (c.moveToNext()) newest = maxOf(newest, c.getLong(0)) }
            }
            newest
        }
    }

    /** Ids of contacts added or edited since [since] (inclusive), and ids that exist now (to find deletions). */
    suspend fun changes(
        context: Context,
        since: Long,
        known: Map<Long, String>? = null,
    ): Pair<Set<Long>, Set<Long>> = withContext(Dispatchers.IO) {
        val changed = HashSet<Long>()
        val live = HashSet<Long>()
        context.contentResolver.queryOrThrow(
            ContactsTable.CONTENT_URI,
            arrayOf(ContactsTable._ID, ContactsTable.CONTACT_LAST_UPDATED_TIMESTAMP, ContactsTable.DISPLAY_NAME_PRIMARY),
            null, null, null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                live += id
                if (c.getLong(1) >= since) changed += id
                // A name that differs from the one shown is a change even when the timestamp did not move.
                val shown = known?.get(id)
                if (shown != null && shown != c.getString(2)?.trim().orEmpty()) changed += id
            }
        }
        changed to live
    }

    fun sorted(list: List<Contact>): List<Contact> {
        val collator = Collator.getInstance()
        return list.map { collator.getCollationKey(it.name) to it }.sortedWith(compareBy { it.first }).map { it.second }
    }

    /** Loads the whole address book, or only [onlyIds] (delta). */
    suspend fun load(context: Context, onlyIds: Collection<Long>? = null): List<Contact> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val phones = HashMap<Long, MutableList<ContactPhone>>()
        val jPhones = async {
        resolver.queryOrThrow(
            Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.NUMBER, Phone.TYPE, Phone.LABEL),
            inIds(Phone.CONTACT_ID, onlyIds),
            null,
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val number = c.getString(1) ?: continue
                val type = c.getInt(2)
                val custom = c.getString(3).orEmpty()
                val label = Phone.getTypeLabel(context.resources, type, custom)
                    .toString()
                    .lowercase()
                val list = phones.getOrPut(id) { mutableListOf() }
                val digits = number.filter { it.isDigit() }
                if (list.none { it.number.filter { ch -> ch.isDigit() } == digits }) {
                    list.add(ContactPhone(number, label, type, custom))
                }
            }
        }
        }
        val emails = HashMap<Long, MutableList<ContactEmail>>()
        val jEmails = async {
        resolver.queryOrThrow(
            Email.CONTENT_URI,
            arrayOf(Email.CONTACT_ID, Email.ADDRESS, Email.TYPE, Email.LABEL),
            inIds(Email.CONTACT_ID, onlyIds),
            null,
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val address = c.getString(1) ?: continue
                val type = c.getInt(2)
                val custom = c.getString(3).orEmpty()
                val label = Email.getTypeLabel(context.resources, type, custom)
                    .toString()
                    .lowercase()
                val list = emails.getOrPut(id) { mutableListOf() }
                if (list.none { it.address.equals(address, ignoreCase = true) }) {
                    list.add(ContactEmail(address, label, type, custom))
                }
            }
        }
        }
        val given = HashMap<Long, String>()
        val family = HashMap<Long, String>()
        val prefixes = HashMap<Long, String>()
        val middles = HashMap<Long, String>()
        val suffixes = HashMap<Long, String>()
        val company = HashMap<Long, String>()
        val titles = HashMap<Long, String>()
        val notes = HashMap<Long, String>()
        val nicknames = HashMap<Long, String>()
        val addresses = HashMap<Long, MutableList<ContactAddress>>()
        val events = HashMap<Long, MutableList<ContactEvent>>()
        val websites = HashMap<Long, MutableList<String>>()
        val ims = HashMap<Long, MutableList<ContactIm>>()
        val groupIds = HashMap<Long, MutableSet<Long>>()
        val jNames = async {
        val mimes = arrayOf(
            StructuredName.CONTENT_ITEM_TYPE,
            Organization.CONTENT_ITEM_TYPE,
            Note.CONTENT_ITEM_TYPE,
            Nickname.CONTENT_ITEM_TYPE,
            StructuredPostal.CONTENT_ITEM_TYPE,
            Event.CONTENT_ITEM_TYPE,
            Website.CONTENT_ITEM_TYPE,
            Im.CONTENT_ITEM_TYPE,
            GroupMembership.CONTENT_ITEM_TYPE,
        )
        resolver.queryOrThrow(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.Data.MIMETYPE,
                ContactsContract.Data.DATA1,
                ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA3,
                ContactsContract.Data.DATA4,
                ContactsContract.Data.DATA5,
                ContactsContract.Data.DATA6,
            ),
            ContactsContract.Data.MIMETYPE + " IN (" + mimes.joinToString(",") { "?" } + ")" +
                (inIds(ContactsContract.Data.CONTACT_ID, onlyIds)?.let { " AND $it" } ?: ""),
            mimes,
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                when (c.getString(1)) {
                    StructuredName.CONTENT_ITEM_TYPE -> {
                        if (!given.containsKey(id)) {
                            given[id] = c.getString(3).orEmpty()
                            family[id] = c.getString(4).orEmpty()
                            prefixes[id] = c.getString(5).orEmpty()
                            middles[id] = c.getString(6).orEmpty()
                            suffixes[id] = c.getString(7).orEmpty()
                        }
                    }
                    Organization.CONTENT_ITEM_TYPE -> {
                        if (!company.containsKey(id)) company[id] = c.getString(2).orEmpty()
                        if (!titles.containsKey(id)) titles[id] = c.getString(5).orEmpty()
                    }
                    Note.CONTENT_ITEM_TYPE -> {
                        if (!notes.containsKey(id)) notes[id] = c.getString(2).orEmpty()
                    }
                    Nickname.CONTENT_ITEM_TYPE -> {
                        if (!nicknames.containsKey(id)) nicknames[id] = c.getString(2).orEmpty()
                    }
                    StructuredPostal.CONTENT_ITEM_TYPE -> {
                        val text = c.getString(2)?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            val type = c.getInt(3)
                            val custom = c.getString(4).orEmpty()
                            val label = StructuredPostal.getTypeLabel(context.resources, type, custom).toString().lowercase()
                            val list = addresses.getOrPut(id) { mutableListOf() }
                            if (list.none { it.text == text }) list.add(ContactAddress(text, label, type, custom))
                        }
                    }
                    Event.CONTENT_ITEM_TYPE -> {
                        val date = c.getString(2)?.trim().orEmpty()
                        if (date.isNotEmpty()) {
                            val type = c.getInt(3)
                            val custom = c.getString(4).orEmpty()
                            val label = Event.getTypeLabel(context.resources, type, custom).toString().lowercase()
                            val list = events.getOrPut(id) { mutableListOf() }
                            if (list.none { it.date == date && it.type == type }) list.add(ContactEvent(date, label, type, custom))
                        }
                    }
                    Website.CONTENT_ITEM_TYPE -> {
                        val url = c.getString(2)?.trim().orEmpty()
                        if (url.isNotEmpty()) {
                            val list = websites.getOrPut(id) { mutableListOf() }
                            if (url !in list) list.add(url)
                        }
                    }
                    Im.CONTENT_ITEM_TYPE -> {
                        val value = c.getString(2)?.trim().orEmpty()
                        if (value.isNotEmpty()) {
                            val type = c.getInt(3)
                            val label = Im.getTypeLabel(context.resources, type, c.getString(4)).toString().lowercase()
                            val list = ims.getOrPut(id) { mutableListOf() }
                            if (list.none { it.value == value }) list.add(ContactIm(value, label))
                        }
                    }
                    GroupMembership.CONTENT_ITEM_TYPE -> {
                        val gid = c.getLong(2)
                        if (gid > 0) groupIds.getOrPut(id) { mutableSetOf() }.add(gid)
                    }
                }
            }
        }
        }
        val sources = HashMap<Long, MutableSet<String>>()
        val jSources = async {
        resolver.queryOrThrow(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(
                ContactsContract.RawContacts.CONTACT_ID,
                ContactsContract.RawContacts.ACCOUNT_NAME,
                ContactsContract.RawContacts.ACCOUNT_TYPE,
            ),
            ContactsContract.RawContacts.DELETED + "=0" +
                (inIds(ContactsContract.RawContacts.CONTACT_ID, onlyIds)?.let { " AND $it" } ?: ""),
            null,
            null,
        ).use { c ->
            while (c.moveToNext()) {
                sources.getOrPut(c.getLong(0)) { mutableSetOf() }.add(SourceKeys.of(c.getString(1), c.getString(2)))
            }
        }
        }
        jPhones.await()
        jEmails.await()
        jNames.await()
        jSources.await()
        val out = ArrayList<Contact>()
        resolver.queryOrThrow(
            ContactsTable.CONTENT_URI,
            arrayOf(
                ContactsTable._ID,
                ContactsTable.DISPLAY_NAME_PRIMARY,
                ContactsTable.STARRED,
                ContactsTable.PHOTO_THUMBNAIL_URI,
                ContactsTable.PHOTO_URI,
                ContactsTable.LOOKUP_KEY,
                ContactsTable.CUSTOM_RINGTONE,
            ),
            inIds(ContactsTable._ID, onlyIds),
            null,
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1)?.trim().orEmpty()
                if (name.isEmpty()) continue
                val id = c.getLong(0)
                out.add(
                    Contact(
                        id = id,
                        lookupKey = c.getString(5),
                        name = name,
                        given = given[id].orEmpty(),
                        family = family[id].orEmpty(),
                        company = company[id].orEmpty(),
                        starred = c.getInt(2) == 1,
                        thumbUri = c.getString(3),
                        photoUri = c.getString(4),
                        phones = phones[id].orEmpty(),
                        emails = emails[id].orEmpty(),
                        note = notes[id].orEmpty(),
                        nickname = nicknames[id].orEmpty(),
                        prefix = prefixes[id].orEmpty(),
                        middle = middles[id].orEmpty(),
                        suffix = suffixes[id].orEmpty(),
                        jobTitle = titles[id].orEmpty(),
                        addresses = addresses[id].orEmpty(),
                        events = events[id].orEmpty(),
                        websites = websites[id].orEmpty(),
                        ims = ims[id].orEmpty(),
                        groupIds = groupIds[id]?.toSet().orEmpty(),
                        sources = sources[id]?.toSet().orEmpty(),
                        ringtone = c.getString(6),
                    ),
                )
            }
        }
        sorted(out)
    }

    /** Accounts that own contacts, with how many cards each one holds. The device-only account has an empty name/type. */
    suspend fun sources(context: Context): List<ContactSource> = withContext(Dispatchers.IO) {
        val counts = LinkedHashMap<String, Int>()
        runCatching {
            context.contentResolver.queryOrThrow(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.ACCOUNT_TYPE),
                ContactsContract.RawContacts.DELETED + "=0",
                null,
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    val key = SourceKeys.of(c.getString(0), c.getString(1))
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }
        }
        counts.map { (key, n) ->
            val (name, type) = SourceKeys.split(key)
            ContactSource(key, name, type, n)
        }.sortedBy { it.name.lowercase() }
    }

    /** Visible groups (the system ones such as "My Contacts" are left out) with their member counts. */
    suspend fun groups(context: Context): List<ContactGroup> = withContext(Dispatchers.IO) {
        val out = ArrayList<ContactGroup>()
        runCatching {
            context.contentResolver.queryOrThrow(
                ContactsContract.Groups.CONTENT_SUMMARY_URI,
                arrayOf(
                    ContactsContract.Groups._ID,
                    ContactsContract.Groups.TITLE,
                    ContactsContract.Groups.ACCOUNT_NAME,
                    ContactsContract.Groups.ACCOUNT_TYPE,
                    ContactsContract.Groups.SUMMARY_COUNT,
                    ContactsContract.Groups.SYSTEM_ID,
                    ContactsContract.Groups.GROUP_IS_READ_ONLY,
                ),
                ContactsContract.Groups.DELETED + "=0",
                null,
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(1)?.trim().orEmpty()
                    if (title.isEmpty() || !c.getString(5).isNullOrEmpty()) continue
                    out.add(
                        ContactGroup(
                            id = c.getLong(0),
                            title = title,
                            accountName = c.getString(2),
                            accountType = c.getString(3),
                            count = c.getInt(4),
                            readOnly = c.getInt(6) == 1,
                        ),
                    )
                }
            }
        }
        out.sortedBy { it.title.lowercase() }
    }
}
