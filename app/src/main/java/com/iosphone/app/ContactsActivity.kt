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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.iosphone.app.data.AppData
import com.iosphone.app.data.AppSettings
import com.iosphone.app.telecom.Transitions
import com.iosphone.app.data.Contact
import com.iosphone.app.ui.shell.ContactsShell
import com.iosphone.app.ui.theme.IosTheme
import com.iosphone.app.util.LocaleHelper

class ContactsActivity : ComponentActivity() {
    private var request by mutableStateOf<ContactsRequest?>(null)
    private var pick by mutableStateOf<PickKind?>(null)
    private var returnToCaller by mutableStateOf(false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        Transitions.install(this)
        com.iosphone.app.util.SmoothDisplay.apply(this)
        AppData.warm(this)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        pick = ContactIntents.pickKind(intent)
        returnToCaller = intent.getBooleanExtra(Transitions.EXTRA_RETURN, false)
        if (savedInstanceState == null) request = ContactIntents.parse(intent)
        setContent {
            IosTheme(syncSystemBars = true) {
                ContactsShell(
                    request = request,
                    onRequestHandled = { request = null },
                    onPick = pick?.let { kind -> { contact: Contact -> deliver(contact, kind) } },
                    returnToCaller = returnToCaller,
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pick = ContactIntents.pickKind(intent)
        returnToCaller = intent.getBooleanExtra(Transitions.EXTRA_RETURN, false)
        request = ContactIntents.parse(intent)
    }

    override fun onStop() {
        returnToCaller = false
        super.onStop()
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
