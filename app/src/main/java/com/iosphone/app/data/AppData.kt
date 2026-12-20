package com.iosphone.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iosphone.app.util.PhoneFormat
import com.iosuite.core.ContactCache

class AppData {
    private val lock = Mutex()

    var contacts by mutableStateOf<List<Contact>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var version by mutableIntStateOf(0)
        private set
    var resumeCount by mutableIntStateOf(0)
        private set
    private var index: Map<String, Contact> = emptyMap()
    private var idIndex: Map<Long, Contact> = emptyMap()
    private var lastRefresh = 0L
    private var contactsStamp = 0L
    private var grantMask = -1

    /** Bumped when the address book changed: only the changed contacts are re-read (see [refreshContacts]). */
    var contactsVersion by mutableIntStateOf(0)
        private set

    /**
     * Address-book changes waiting to be applied: ids reported by the shared ContactCache (one observer per process,
     * one debounce window) or by local edits. [refreshContacts] consumes them; a failed run puts them back.
     */
    private val pendingLock = Any()
    private val pendingTouched = HashSet<Long>()
    private val pendingDeleted = HashSet<Long>()
    private var pendingScan = false
    private var retries = 0
    private var suspectEmpty = false

    private class Pending(val touched: Set<Long>, val deleted: Set<Long>, val scan: Boolean)
    @Volatile private var benchSeeded = false

    /** Macrobenchmark only: a synthetic contact list that no refresh overwrites. */
    fun seedBenchmark(n: Int) {
        benchSeeded = true
        val c = List(n) { i ->
            Contact(
                i + 1L, null, "Contact %04d".format(i), "Contact", "%04d".format(i), "", i % 11 == 0, null, null,
                listOf(ContactPhone("+96655%07d".format(i), "mobile")), emptyList(), "",
            )
        }
        val map = HashMap<String, Contact>()
        for (ct in c) for (p in ct.phones) map.putIfAbsent(PhoneFormat.key(p.number), ct)
        index = map
        idIndex = c.associateBy { it.id }
        contacts = c
        loaded = true
    }

    /** Everything changed (permissions, settings): full reload. */
    fun invalidate() {
        version++
    }

    /**
     * Address book changed: delta reload. With [ids] only those contacts are re-read (use it after a local edit that
     * knows what it touched); without ids the address book is compared by timestamp (merges, imports).
     */
    fun invalidateContacts(vararg ids: Long) {
        synchronized(pendingLock) {
            if (ids.isEmpty()) pendingScan = true else pendingTouched += ids.toList()
        }
        contactsVersion++
    }

    /** Called on the main thread by [ContactCache] after it synced a real change (ids already known: no scan). */
    fun onCacheDelta(d: ContactCache.Delta) {
        if (d.full) {
            // The mirror was rebuilt from scratch: compare this app's own list with the provider.
            invalidateContacts()
            return
        }
        synchronized(pendingLock) {
            pendingTouched += d.touched
            pendingDeleted += d.deleted
        }
        contactsVersion++
    }

    /** Guard: compares the list with the provider (timestamps and names) without waking the UI when nothing differs. */
    suspend fun guardCheck(context: Context) {
        if (benchSeeded || !loaded) return
        synchronized(pendingLock) { pendingScan = true }
        refreshContacts(context)
    }

    private fun takePending(): Pending = synchronized(pendingLock) {
        Pending(HashSet(pendingTouched), HashSet(pendingDeleted), pendingScan).also {
            pendingTouched.clear()
            pendingDeleted.clear()
            pendingScan = false
        }
    }

    private fun requeue(p: Pending) = synchronized(pendingLock) {
        pendingTouched += p.touched
        pendingDeleted += p.deleted
        if (p.scan) pendingScan = true
    }

    /** Quiet retry after a temporary provider failure: 3 s, 6 s, 12 s, then the next resume / change takes over. */
    private fun scheduleRetry(full: Boolean) {
        if (retries >= 3) return
        val wait = 3_000L shl retries
        retries++
        scope.launch {
            delay(wait)
            if (full) version++ else contactsVersion++
        }
    }

    private fun visible(list: List<Contact>): List<Contact> {
        var out = list
        if (AppSettings.hideNoNumber) out = out.filter { it.phones.isNotEmpty() }
        val hidden = AppSettings.hiddenSources
        // A contact stays visible while at least one of its cards lives in a source that is not hidden.
        if (hidden.isNotEmpty()) out = out.filter { it.sources.isEmpty() || it.sources.any { s -> s !in hidden } }
        return out
    }

    fun onResume(context: Context) {
        resumeCount++
        val mask = grantMask(context)
        if (grantMask == -1) {
            grantMask = mask
            return
        }
        val stale = SystemClock.elapsedRealtime() - lastRefresh > 1_500L
        if (mask != grantMask) version++ else if (stale) invalidateContacts()
    }

    suspend fun refresh(context: Context) = lock.withLock {
        if (benchSeeded) return@withLock
        grantMask = grantMask(context)
        val canContacts = granted(context, Manifest.permission.READ_CONTACTS)
        var failed = false
        val stampBefore = if (canContacts) ContactsRepository.newestStamp(context) else 0L
        val c = if (canContacts) {
            // A temporary failure (provider busy / not answering) keeps the list we already show and retries quietly;
            // only a revoked permission empties it.
            runCatching { visible(ContactsRepository.load(context)) }
                .onFailure { failed = true }
                .getOrDefault(contacts)
        } else {
            emptyList()
        }
        val contactsChanged = withContext(Dispatchers.Default) { c != contacts }
        if (contactsChanged) {
            index = withContext(Dispatchers.Default) {
                val map = HashMap<String, Contact>()
                for (ct in c) for (p in ct.phones) map.putIfAbsent(PhoneFormat.key(p.number), ct)
                map
            }
            idIndex = withContext(Dispatchers.Default) { c.associateBy { it.id } }
            contacts = c
        }
        if (failed) {
            scheduleRetry(full = true)
        } else {
            retries = 0
            contactsStamp = stampBefore
        }
        lastRefresh = SystemClock.elapsedRealtime()
        loaded = true
    }

    /**
     * Delta reload: re-reads only the contacts that changed, drops deleted ones, keeps the rest of the list. The ids
     * normally come from the shared ContactCache or from the local edit itself (no provider scan); a timestamp scan
     * is only the safety net. A temporary failure keeps the current list, puts the pending ids back and retries
     * quietly. Falls back to a full load when more than 300 contacts changed.
     */
    suspend fun refreshContacts(context: Context) {
        if (benchSeeded) return
        if (!loaded) { refresh(context); return }
        if (!granted(context, Manifest.permission.READ_CONTACTS)) return
        lock.withLock {
            val p = takePending()
            val current = contacts
            try {
                val touched = HashSet(p.touched)
                val gone = HashSet(p.deleted)
                var stamp = contactsStamp
                if (p.scan) {
                    val newest = ContactsRepository.newestStamp(context)
                    val (changed, live) = ContactsRepository.changes(
                        context, contactsStamp, current.associate { it.id to it.name }
                    )
                    // The list may hide number-less contacts, so "not in the list" cannot be told from "deleted":
                    // only ids that are really gone from the provider are dropped here.
                    if (live.isEmpty() && current.isNotEmpty() && !suspectEmpty) {
                        suspectEmpty = true
                        throw IllegalStateException("empty address book answer")
                    }
                    suspectEmpty = false
                    touched += changed
                    current.forEach { if (it.id !in live) gone += it.id }
                    stamp = maxOf(stamp, newest)
                }
                if (touched.isEmpty() && gone.isEmpty()) {
                    contactsStamp = maxOf(contactsStamp, stamp)
                    retries = 0
                    return
                }
                val next = withContext(Dispatchers.Default) {
                    if (touched.size > 300) null
                    else {
                        val fresh = visible(ContactsRepository.load(context, touched))
                        ContactsRepository.sorted(current.filter { it.id !in gone && it.id !in touched } + fresh)
                    }
                } ?: visible(ContactsRepository.load(context))
                if (next != current) {
                    val newIndex = withContext(Dispatchers.Default) {
                        val map = HashMap<String, Contact>()
                        for (ct in next) for (ph in ct.phones) map.putIfAbsent(PhoneFormat.key(ph.number), ct)
                        map
                    }
                    index = newIndex
                    idIndex = next.associateBy { it.id }
                    contacts = next
                }
                contactsStamp = maxOf(contactsStamp, stamp)
                lastRefresh = SystemClock.elapsedRealtime()
                retries = 0
            } catch (e: Throwable) {
                requeue(p) // nothing was applied: keep the list, keep the ids
                if (e is CancellationException) throw e
                scheduleRetry(full = false)
            }
        }
    }

    companion object {
        val shared = AppData()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun warm(context: Context) {
            val app = context.applicationContext
            scope.launch { runCatching { shared.refresh(app) } }
        }
    }

    fun contactFor(number: String): Contact? =
        if (number.isEmpty() || contacts.isEmpty()) null else index[PhoneFormat.key(number)]

    fun contactById(id: Long): Contact? = if (contacts.isEmpty()) null else idIndex[id]

    private fun granted(context: Context, permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun grantMask(context: Context): Int {
        var mask = 0
        arrayOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_PHONE_STATE,
        ).forEachIndexed { i, p -> if (granted(context, p)) mask = mask or (1 shl i) }
        return mask
    }
}

val LocalAppData = staticCompositionLocalOf<AppData> { error("AppData missing") }

@Composable
fun rememberAppData(): AppData {
    val context = LocalContext.current
    val data = AppData.shared
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) data.onResume(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(data.version) { data.refresh(context) }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                // ContactCache already watches the provider and reports changes; this scan is only a safety net.
                kotlinx.coroutines.delay(45_000L)
                runCatching { data.guardCheck(context) }
            }
        }
    }
    LaunchedEffect(data.contactsVersion) { if (data.loaded && data.contactsVersion > 0) data.refreshContacts(context) }
    return data
}
