package com.iosphone.app

import android.app.AlertDialog
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import com.iosphone.app.ui.common.LocalBlurTarget
import com.iosphone.app.ui.common.Route
import com.iosphone.app.ui.common.SimPickerHost
import com.iosphone.app.ui.shell.ContactsChrome
import com.iosphone.app.ui.shell.ContactsContent
import com.iosphone.app.ui.shell.ContactsViewModel
import eightbitlab.com.blurview.BlurTarget
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.iosphone.app.data.AppData
import com.iosphone.app.data.AppSettings
import com.iosphone.app.telecom.Transitions
import com.iosphone.app.data.Contact
import com.iosphone.app.ui.theme.IosTheme
import com.iosphone.app.util.LocaleHelper

class ContactsActivity : ComponentActivity() {
    private val vm: ContactsViewModel by viewModels()
    private var request by mutableStateOf<ContactsRequest?>(null)
    private var pick by mutableStateOf<PickKind?>(null)
    private var returnToCaller by mutableStateOf(false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    private val splashGate = com.iosuite.core.SplashGate()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.init(this)
        splashGate.install(this)
        super.onCreate(savedInstanceState)
        com.iosuite.core.WindowBg.apply(this, AppSettings.appearance)
        Transitions.install(this)
        com.iosphone.app.util.SmoothDisplay.apply(this)
        com.iosuite.core.Jank.attach(this, "Contacts")
        AppData.warm(this)
        if (BuildConfig.BENCH) runBenchHooks()
        lifecycleScope.launch {
            snapshotFlow { AppData.shared.loaded }.first { it }
            splashGate.release()
        }
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        pick = ContactIntents.pickKind(intent)
        returnToCaller = intent.getBooleanExtra(Transitions.EXTRA_RETURN, false)
        if (savedInstanceState == null) {
            request = ContactIntents.parse(intent)
            if (request != null) com.iosuite.core.HeroHost.accept(intent)
            (request as? ContactsRequest.Open)?.let { r ->
                ContactIntents.quickId(r.uri)?.let { vm.nav.push(Route.ContactDetail(it)) }
            }
        }

        val root = FrameLayout(this)
        val target = BlurTarget(this)
        val content = ComposeView(this).apply {
            setContent {
                IosTheme(syncSystemBars = true) {
                    ContactsContent(
                        vm = vm,
                        request = request,
                        onRequestHandled = { request = null },
                        onPick = pick?.let { kind -> { contact: Contact -> deliver(contact, kind) } },
                        returnToCaller = returnToCaller,
                        onClose = { finish() },
                    )
                    com.iosuite.core.ReportFullyDrawnWhen(AppData.shared.loaded)
                }
            }
        }
        target.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(target, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val chrome = ComposeView(this).apply {
            setContent {
                IosTheme(syncSystemBars = true) {
                    CompositionLocalProvider(LocalBlurTarget provides target) { ContactsChrome(vm) }
                }
            }
        }
        root.addView(
            chrome,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM),
        )
        val overlay = ComposeView(this).apply {
            setContent {
                IosTheme(syncSystemBars = true) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                        SimPickerHost()
                        val hero = com.iosuite.core.HeroHost.landing?.hero
                        val colors = com.iosphone.app.ui.theme.Ios.colors
                        com.iosuite.core.HeroHost.Overlay(
                            avatar = { sz -> com.iosphone.app.ui.common.Avatar(hero?.name.orEmpty(), hero?.photo, sz) },
                            name = { n ->
                                androidx.compose.foundation.text.BasicText(
                                    n,
                                    style = com.iosphone.app.ui.theme.IosType.largeTitle.copy(
                                        color = colors.label,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
        root.addView(
            overlay,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        setContentView(root)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pick = ContactIntents.pickKind(intent)
        returnToCaller = intent.getBooleanExtra(Transitions.EXTRA_RETURN, false)
        request = ContactIntents.parse(intent)
        if (request != null) com.iosuite.core.HeroHost.accept(intent)
    }

    override fun onResume() {
        super.onResume()
        com.iosuite.core.ContactCache.get(this).syncAsync()
    }

    override fun onStop() {
        returnToCaller = false
        com.iosuite.core.WindowBg.persistSplash(this, AppSettings.appearance)
        super.onStop()
    }

    /** Macrobenchmark only (benchmark build type): seeded contacts, and a programmatic hop to the Messages app. */
    private fun runBenchHooks() {
        val items = intent.getIntExtra("bench_items", 0)
        if (items > 0) AppData.shared.seedBenchmark(items)
        if (intent.getStringExtra("bench_action") == "open_peer") {
            lifecycleScope.launch {
                kotlinx.coroutines.delay(900)
                com.iosphone.app.telecom.Messaging.open(
                    this@ContactsActivity, "5550100", null,
                    com.iosuite.core.Hero("Benchmark", null, com.iosuite.core.HeroRect(60, 320, 160, 160), null)
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        Transitions.finished(this)
    }

    /** Returns the chosen contact / number / address to the app that asked (ACTION_PICK). */
    private fun deliver(contact: Contact, kind: PickKind) {
        when (kind) {
            PickKind.Contact -> finishWith(contactUri(contact))
            PickKind.Phone -> {
                val numbers = contact.phones.map { it.number }
                when {
                    numbers.isEmpty() -> Unit
                    numbers.size == 1 -> finishWith(dataUri(contact, numbers[0], true))
                    else -> choose(numbers) { finishWith(dataUri(contact, it, true)) }
                }
            }
            PickKind.Email -> {
                val addresses = contact.emails.map { it.address }
                when {
                    addresses.isEmpty() -> Unit
                    addresses.size == 1 -> finishWith(dataUri(contact, addresses[0], false))
                    else -> choose(addresses) { finishWith(dataUri(contact, it, false)) }
                }
            }
        }
    }

    private fun contactUri(contact: Contact): Uri {
        val key = contact.lookupKey
        return if (key != null) {
            ContactsContract.Contacts.getLookupUri(contact.id, key)
        } else {
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id)
        }
    }

    private fun dataUri(contact: Contact, value: String, phone: Boolean): Uri {
        val base = if (phone) {
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        } else {
            ContactsContract.CommonDataKinds.Email.CONTENT_URI
        }
        val column = if (phone) {
            ContactsContract.CommonDataKinds.Phone.NUMBER
        } else {
            ContactsContract.CommonDataKinds.Email.ADDRESS
        }
        val id = runCatching {
            contentResolver.query(
                base,
                arrayOf(ContactsContract.Data._ID),
                ContactsContract.Data.CONTACT_ID + "=? AND " + column + "=?",
                arrayOf(contact.id.toString(), value),
                null,
            )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
        }.getOrNull()
        return if (id != null) ContentUris.withAppendedId(base, id) else contactUri(contact)
    }

    private fun choose(items: List<String>, onChosen: (String) -> Unit) {
        AlertDialog.Builder(this)
            .setItems(items.toTypedArray()) { _, which -> onChosen(items[which]) }
            .show()
    }

    private fun finishWith(uri: Uri) {
        setResult(RESULT_OK, Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        finish()
    }
}
