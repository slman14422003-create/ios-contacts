package com.iosphone.app.ui.contacts

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.iosphone.app.ContactIntents
import com.iosphone.app.R
import com.iosphone.app.VCards
import com.iosphone.app.data.AppSettings
import com.iosphone.app.data.Contact
import com.iosphone.app.data.ContactPhotos
import com.iosphone.app.data.ContactsRepository
import com.iosphone.app.data.LocalAppData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VcardTransfer(
    val importFile: () -> Unit,
    val exportFile: (List<Contact>) -> Unit,
    val exportAll: () -> Unit,
)

@Composable
fun rememberVcardTransfer(): VcardTransfer {
    val context = LocalContext.current
    val data = LocalAppData.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var pendingAll by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val count = ContactIntents.importVcard(context, uri)
                val text = if (count > 0) context.getString(R.string.vcard_imported, count) else context.getString(R.string.vcard_failed)
                Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                data.invalidateContacts()
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri ->
        if (uri != null) {
            val all = pendingAll
            val chosen = pending
            scope.launch {
                // "Export all" reads the provider itself, so contacts hidden from the list (no number, hidden account) are kept.
                val list = if (all) runCatching { ContactsRepository.load(context) }.getOrDefault(emptyList()) else chosen
                val withPhotos = AppSettings.exportPhotos
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            val writer = stream.bufferedWriter(Charsets.UTF_8)
                            VCards.writeTo(
                                writer,
                                list,
                                if (withPhotos) { c -> if (c.photoUri != null || c.thumbUri != null) ContactPhotos.forExport(context, c.id) else null } else null,
                            )
                            writer.flush()
                        } != null
                    }.getOrDefault(false)
                }
                val text = if (ok) context.getString(R.string.exported_n, list.size) else context.getString(R.string.export_failed)
                Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            }
        }
    }
    return remember {
        VcardTransfer(
            importFile = { importLauncher.launch(arrayOf("*/*")) },
            exportFile = { list ->
                if (list.isEmpty()) {
                    Toast.makeText(context, context.getString(R.string.no_results), Toast.LENGTH_SHORT).show()
                } else {
                    pending = list
                    pendingAll = false
                    exportLauncher.launch("contacts.vcf")
                }
            },
            exportAll = {
                pendingAll = true
                exportLauncher.launch("contacts.vcf")
            },
        )
    }
}
