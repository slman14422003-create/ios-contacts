package com.iosphone.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Contacts called most in the last 30 days, read from the call log. Needs READ_CALL_LOG. */
object FrequentContacts {
    private const val WindowMs = 30L * 24L * 60L * 60L * 1000L

    suspend fun load(context: Context, data: AppData, limit: Int = 5): List<Long> = withContext(Dispatchers.IO) {
        if (context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return@withContext emptyList()
        }
        val since = System.currentTimeMillis() - WindowMs
        val counts = LinkedHashMap<Long, Int>()
        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER),
                CallLog.Calls.DATE + ">?",
                arrayOf(since.toString()),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val number = c.getString(0).orEmpty()
                    val contact = data.contactFor(number) ?: continue
                    counts[contact.id] = (counts[contact.id] ?: 0) + 1
                }
            }
        }
        counts.entries.sortedByDescending { it.value }.take(limit).map { it.key }
    }
}
