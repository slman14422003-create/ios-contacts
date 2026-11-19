package com.iosphone.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.ContactsContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iosphone.app.util.PhoneFormat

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
    private var grantMask = -1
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

    fun invalidate() {
        version++
    }

    fun onResume(context: Context) {
        resumeCount++
        val mask = grantMask(context)
        if (grantMask == -1) {
            grantMask = mask
            return
        }
        val stale = SystemClock.elapsedRealtime() - lastRefresh > 120_000L
        if (mask != grantMask || stale) version++
    }

    suspend fun refresh(context: Context) = lock.withLock {
        if (benchSeeded) return@withLock
        grantMask = grantMask(context)
        val canContacts = granted(context, Manifest.permission.READ_CONTACTS)
        val c = if (canContacts) {
            runCatching { ContactsRepository.load(context) }.getOrDefault(emptyList())
                .let { all -> if (AppSettings.hideNoNumber) all.filter { it.phones.isNotEmpty() } else all }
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
        lastRefresh = SystemClock.elapsedRealtime()
        loaded = true
    }

    companion object {
        val shared = AppData()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun warm(context: Context) {
            val app = context.applicationContext
            scope.launch { runCatching { shared.refresh(app) } }
        }
    }

    fun contactFor(number: String): Contact? = if (number.isEmpty()) null else index[PhoneFormat.key(number)]

    fun contactById(id: Long): Contact? = idIndex[id]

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
    DisposableEffect(context) {
        val handler = Handler(Looper.getMainLooper())
        val pending = Runnable { data.invalidate() }
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                handler.removeCallbacks(pending)
                handler.postDelayed(pending, 300)
            }
        }
        val resolver = context.contentResolver
        runCatching { resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer) }
        onDispose {
            handler.removeCallbacks(pending)
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }
    LaunchedEffect(data.version) { data.refresh(context) }
    return data
}
