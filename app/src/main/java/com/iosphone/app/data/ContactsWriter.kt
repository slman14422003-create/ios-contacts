package com.iosphone.app.data

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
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

    suspend fun save(
        context: Context,
        existing: Contact?,
        given: String,
        family: String,
        company: String,
        phones: List<String>,
        emails: List<String>,
        note: String,
        phoneLabels: List<String> = emptyList(),
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val ops = ArrayList<ContentProviderOperation>()
            var rawId: Long? = null
            val allRaw = ArrayList<Long>()
            if (existing != null) {
                // A contact can be made of several cards (phone + Google account...). The editor shows all of their
                // data, so the data of every card is replaced: otherwise the old name / numbers of the other cards stay.
                resolver.query(
                    ContactsContract.RawContacts.CONTENT_URI,
                    arrayOf(ContactsContract.RawContacts._ID),
                    ContactsContract.RawContacts.CONTACT_ID + "=? AND " + ContactsContract.RawContacts.DELETED + "=0",
                    arrayOf(existing.id.toString()),
                    ContactsContract.RawContacts._ID + " ASC",
                )?.use { c -> while (c.moveToNext()) allRaw += c.getLong(0) }
                rawId = allRaw.firstOrNull() ?: return@runCatching false
                for (raw in allRaw) {
                    ops.add(
                        ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                            .withSelection(
                                ContactsContract.Data.RAW_CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + " IN (?,?,?,?,?)",
                                arrayOf(
                                    raw.toString(),
                                    StructuredName.CONTENT_ITEM_TYPE,
                                    Phone.CONTENT_ITEM_TYPE,
                                    Email.CONTENT_ITEM_TYPE,
                                    Note.CONTENT_ITEM_TYPE,
                                    Organization.CONTENT_ITEM_TYPE,
                                ),
                            )
                            .build(),
                    )
                }
            } else {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                        .build(),
                )
            }
            fun dataInsert(mime: String): ContentProviderOperation.Builder {
                val b = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                if (existing != null) {
                    b.withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                } else {
                    b.withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                }
                return b.withValue(ContactsContract.Data.MIMETYPE, mime)
            }
            if (given.isNotBlank() || family.isNotBlank()) {
                ops.add(
                    dataInsert(StructuredName.CONTENT_ITEM_TYPE)
                        .withValue(StructuredName.GIVEN_NAME, given.trim())
                        .withValue(StructuredName.FAMILY_NAME, family.trim())
                        .build(),
                )
            }
            phones.forEachIndexed { index, raw ->
                val number = raw.trim()
                if (number.isNotEmpty()) {
                    ops.add(
                        dataInsert(Phone.CONTENT_ITEM_TYPE)
                            .withValue(Phone.NUMBER, number)
                            .withValue(Phone.TYPE, PhoneLabels.typeOf(phoneLabels.getOrNull(index)))
                            .build(),
                    )
                }
            }
            for (e in emails.map { it.trim() }.filter { it.isNotEmpty() }) {
                ops.add(
                    dataInsert(Email.CONTENT_ITEM_TYPE)
                        .withValue(Email.ADDRESS, e)
                        .withValue(Email.TYPE, Email.TYPE_HOME)
                        .build(),
                )
            }
            if (company.isNotBlank()) {
                ops.add(
                    dataInsert(Organization.CONTENT_ITEM_TYPE)
                        .withValue(Organization.COMPANY, company.trim())
                        .build(),
                )
            }
            if (note.isNotBlank()) {
                ops.add(
                    dataInsert(Note.CONTENT_ITEM_TYPE)
                        .withValue(Note.NOTE, note.trim())
                        .build(),
                )
            }
            try {
                resolver.applyBatch(ContactsContract.AUTHORITY, ops)
            } catch (e: Exception) {
                // A read-only card refused the batch: fall back to replacing the data of the first card only.
                if (existing == null || allRaw.size < 2) throw e
                val kept = ArrayList<ContentProviderOperation>()
                kept.addAll(ops.drop(allRaw.size))
                kept.add(
                    0,
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            ContactsContract.Data.RAW_CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + " IN (?,?,?,?,?)",
                            arrayOf(
                                rawId.toString(),
                                StructuredName.CONTENT_ITEM_TYPE,
                                Phone.CONTENT_ITEM_TYPE,
                                Email.CONTENT_ITEM_TYPE,
                                Note.CONTENT_ITEM_TYPE,
                                Organization.CONTENT_ITEM_TYPE,
                            ),
                        )
                        .build(),
                )
                resolver.applyBatch(ContactsContract.AUTHORITY, kept)
            }
            changed(context)
            true
        }.getOrDefault(false)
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
            if (ok) done += chunk.size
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
            if (ok) changed(context)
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
    val all = listOf("mobile", "home", "work", "main", "other")

    fun normalize(label: String?): String {
        val l = label?.trim()?.lowercase().orEmpty()
        return all.firstOrNull { l == it } ?: if (l.isEmpty()) "mobile" else "other"
    }

    fun typeOf(label: String?): Int = when (normalize(label)) {
        "home" -> Phone.TYPE_HOME
        "work" -> Phone.TYPE_WORK
        "main" -> Phone.TYPE_MAIN
        "other" -> Phone.TYPE_OTHER
        else -> Phone.TYPE_MOBILE
    }
}
