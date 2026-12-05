package com.iosphone.app.data

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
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
                val label = Phone.getTypeLabel(context.resources, c.getInt(2), c.getString(3))
                    .toString()
                    .lowercase()
                val list = phones.getOrPut(id) { mutableListOf() }
                val digits = number.filter { it.isDigit() }
                if (list.none { it.number.filter { ch -> ch.isDigit() } == digits }) {
                    list.add(ContactPhone(number, label))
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
                val label = Email.getTypeLabel(context.resources, c.getInt(2), c.getString(3))
                    .toString()
                    .lowercase()
                val list = emails.getOrPut(id) { mutableListOf() }
                if (list.none { it.address.equals(address, ignoreCase = true) }) {
                    list.add(ContactEmail(address, label))
                }
            }
        }
        }
        val given = HashMap<Long, String>()
        val family = HashMap<Long, String>()
        val company = HashMap<Long, String>()
        val notes = HashMap<Long, String>()
        val nicknames = HashMap<Long, String>()
        val jNames = async {
        resolver.queryOrThrow(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.Data.MIMETYPE,
                ContactsContract.Data.DATA1,
                ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA3,
            ),
            ContactsContract.Data.MIMETYPE + " IN (?,?,?,?)" +
                (inIds(ContactsContract.Data.CONTACT_ID, onlyIds)?.let { " AND $it" } ?: ""),
            arrayOf(StructuredName.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE, Note.CONTENT_ITEM_TYPE, Nickname.CONTENT_ITEM_TYPE),
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                when (c.getString(1)) {
                    StructuredName.CONTENT_ITEM_TYPE -> {
                        if (!given.containsKey(id)) {
                            given[id] = c.getString(3).orEmpty()
                            family[id] = c.getString(4).orEmpty()
                        }
                    }
                    Organization.CONTENT_ITEM_TYPE -> {
                        if (!company.containsKey(id)) company[id] = c.getString(2).orEmpty()
                    }
                    Note.CONTENT_ITEM_TYPE -> {
                        if (!notes.containsKey(id)) notes[id] = c.getString(2).orEmpty()
                    }
                    Nickname.CONTENT_ITEM_TYPE -> {
                        if (!nicknames.containsKey(id)) nicknames[id] = c.getString(2).orEmpty()
                    }
                }
            }
        }
        }
        jPhones.await()
        jEmails.await()
        jNames.await()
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
                    ),
                )
            }
        }
        sorted(out)
    }
}
