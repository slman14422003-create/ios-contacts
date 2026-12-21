package com.iosphone.app.ui.contacts

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.ContactsWriter
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.ui.common.ConfirmSheet
import com.iosphone.app.ui.common.GlassBox
import com.iosphone.app.ui.common.pressable
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import kotlinx.coroutines.launch

/** Bottom bar shown in edit mode: delete the ticked contacts or export them to a vCard file. */
@Composable
fun SelectionBar(selection: ContactSelection, modifier: Modifier = Modifier) {
    val colors = Ios.colors
    val context = LocalContext.current
    val data = LocalAppData.current
    val scope = rememberCoroutineScope()
    val transfer = rememberVcardTransfer()
    var confirm by remember { mutableStateOf(false) }
    val count = selection.ids.size
    val enabled = count > 0
    val addedMsg = stringResource(R.string.added_to_group)
    val failMsg = stringResource(R.string.add_to_group_failed)

    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassBox(
            shape = RoundedCornerShape(31.dp),
            modifier = Modifier
                .weight(1f)
                .height(62.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .pressable(enabled = enabled) { confirm = true },
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(Icons.Filled.Delete, null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(colors.red))
                Spacer(Modifier.width(8.dp))
                BasicText(
                    stringResource(R.string.delete_n, count),
                    style = IosType.headline.copy(color = colors.red),
                )
            }
        }
        GlassBox(
            shape = RoundedCornerShape(31.dp),
            modifier = Modifier
                .size(62.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .pressable(enabled = enabled) {
                    transfer.exportFile(selection.ids.mapNotNull { data.contactById(it) })
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(Icons.Filled.FileUpload, null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(colors.label))
        }
        GlassBox(
            shape = RoundedCornerShape(31.dp),
            modifier = Modifier
                .size(62.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .pressable(enabled = enabled) { showMore(context, selection, data, scope, addedMsg, failMsg) },
            contentAlignment = Alignment.Center,
        ) {
            Image(Icons.Filled.MoreHoriz, null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(colors.label))
        }
    }

    if (confirm) {
        ConfirmSheet(
            title = stringResource(R.string.delete_confirm_title),
            message = stringResource(R.string.delete_confirm_body),
            confirmLabel = stringResource(R.string.delete_confirm_action, count),
            cancelLabel = stringResource(R.string.cancel),
            onConfirm = {
                confirm = false
                val ids = selection.ids.toList()
                scope.launch {
                    ContactsWriter.deleteMany(context, ids)
                    data.invalidateContacts(*ids.toLongArray())
                    selection.stop()
                }
            },
            onDismiss = { confirm = false },
        )
    }
}

private fun showMore(
    context: android.content.Context,
    selection: ContactSelection,
    data: com.iosphone.app.data.AppData,
    scope: kotlinx.coroutines.CoroutineScope,
    addedMsg: String,
    failMsg: String,
) {
    val labels = arrayOf(
        context.getString(R.string.add_favorite),
        context.getString(R.string.remove_favorite),
        context.getString(R.string.add_to_group),
        context.getString(R.string.send_message),
        context.getString(R.string.send_email),
    )
    com.iosphone.app.ui.common.IosPrompt.current = com.iosphone.app.ui.common.IosPrompt.Choice(null, labels.toList()) { which ->
            val ids = selection.ids.toList()
            val picked = ids.mapNotNull { data.contactById(it) }
            when (which) {
                0, 1 -> scope.launch {
                    ContactsWriter.setStarredMany(context, ids, which == 0)
                    data.invalidateContacts(*ids.toLongArray())
                    selection.stop()
                }
                2 -> scope.launch {
                    val groups = com.iosphone.app.data.ContactsRepository.groups(context)
                    pickGroup(
                        context,
                        groups,
                        onPick = { g ->
                            scope.launch {
                                val n = ContactsWriter.addToGroup(context, g, ids)
                                android.widget.Toast.makeText(context, if (n > 0) addedMsg else failMsg, android.widget.Toast.LENGTH_SHORT).show()
                                data.invalidateContacts(*ids.toLongArray())
                                selection.stop()
                            }
                        },
                        onCreate = { name ->
                            scope.launch {
                                val account = com.iosphone.app.data.ContactsRepository.sources(context).firstOrNull { it.isDevice }
                                val gid = ContactsWriter.createGroup(context, name, account)
                                val g = com.iosphone.app.data.ContactsRepository.groups(context).firstOrNull { it.id == gid }
                                val n = if (g != null) ContactsWriter.addToGroup(context, g, ids) else 0
                                android.widget.Toast.makeText(context, if (n > 0) addedMsg else failMsg, android.widget.Toast.LENGTH_SHORT).show()
                                data.invalidateContacts(*ids.toLongArray())
                                selection.stop()
                            }
                        },
                    )
                }
                3 -> {
                    val numbers = picked.mapNotNull { it.phones.firstOrNull()?.number }
                    if (numbers.isNotEmpty()) {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + android.net.Uri.encode(numbers.joinToString(";"), ";+"))),
                            )
                        }
                    }
                }
                4 -> {
                    val addresses = picked.mapNotNull { it.emails.firstOrNull()?.address }
                    if (addresses.isNotEmpty()) {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + android.net.Uri.encode(addresses.joinToString(","), "@,+"))),
                            )
                        }
                    }
                }
            }
    }
}
