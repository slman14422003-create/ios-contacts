package com.iosphone.app.ui.contacts

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.AppSettings
import com.iosphone.app.data.ContactGroup
import com.iosphone.app.data.ContactSource
import com.iosphone.app.data.ContactsRepository
import com.iosphone.app.data.ContactsWriter
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.ui.common.Avatar
import com.iosphone.app.ui.common.ConfirmSheet
import com.iosphone.app.ui.common.Hairline
import com.iosphone.app.ui.common.LocalNav
import com.iosphone.app.ui.common.Route
import com.iosphone.app.ui.common.SettingsGroup
import com.iosphone.app.ui.common.SettingsPickerRow
import com.iosphone.app.ui.common.SettingsRow
import com.iosphone.app.ui.common.SettingsScaffold
import com.iosphone.app.ui.common.SettingsTint
import com.iosphone.app.ui.common.SettingsToggleRow
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import kotlinx.coroutines.launch

/** The account a new group is created in: the one chosen for new contacts, else the device. */
private suspend fun defaultAccount(context: android.content.Context): ContactSource? {
    val all = ContactsRepository.sources(context)
    return all.firstOrNull { it.key == AppSettings.defaultSource } ?: all.firstOrNull { it.isDevice } ?: all.firstOrNull()
}

@Composable
fun GroupsScreen() {
    val context = LocalContext.current
    val data = LocalAppData.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val groups by produceState<List<ContactGroup>>(emptyList(), tick, data.contacts) {
        value = ContactsRepository.groups(context)
    }
    val failMsg = stringResource(R.string.save_failed)
    SettingsScaffold(stringResource(R.string.groups), onBack = { nav.pop() }) {
        if (groups.isNotEmpty()) {
            SettingsGroup {
                groups.forEachIndexed { index, g ->
                    SettingsRow(
                        title = g.title,
                        icon = Icons.Filled.Group,
                        iconColor = SettingsTint.Blue,
                        value = g.count.toString(),
                        last = index == groups.lastIndex,
                    ) { nav.push(Route.Group(g.id)) }
                }
            }
        }
        SettingsGroup(footer = if (groups.isEmpty()) stringResource(R.string.no_groups) else null) {
            SettingsRow(
                title = stringResource(R.string.new_group),
                icon = Icons.Filled.PersonAdd,
                iconColor = SettingsTint.Green,
                chevron = false,
                last = true,
            ) {
                askText(context, context.getString(R.string.new_group), "") { name ->
                    scope.launch {
                        val id = ContactsWriter.createGroup(context, name, defaultAccount(context))
                        if (id == null) Toast.makeText(context, failMsg, Toast.LENGTH_SHORT).show()
                        tick++
                    }
                }
            }
        }
    }
}

@Composable
fun GroupScreen(id: Long) {
    val context = LocalContext.current
    val data = LocalAppData.current
    val nav = LocalNav.current
    val colors = Ios.colors
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val groups by produceState<List<ContactGroup>?>(null, tick, data.contacts) {
        value = ContactsRepository.groups(context)
    }
    val group = groups?.firstOrNull { it.id == id }
    var confirmDelete by remember { mutableStateOf(false) }
    val members = remember(data.contacts, id) { data.contacts.filter { id in it.groupIds } }
    val failMsg = stringResource(R.string.save_failed)
    val addedMsg = stringResource(R.string.added_to_group)

    if (groups != null && group == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { nav.pop() }
    }
    SettingsScaffold(group?.title.orEmpty(), onBack = { nav.pop() }) {
        if (members.isNotEmpty()) {
            SettingsGroup(header = stringResource(R.string.members)) {
                members.forEachIndexed { index, c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { nav.push(Route.ContactDetail(c.id)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(c.name, c.thumbUri ?: c.photoUri, 38.dp)
                        Spacer(Modifier.width(12.dp))
                        BasicText(c.name, style = IosType.body.copy(color = colors.label), maxLines = 1, modifier = Modifier.weight(1f))
                        if (group?.readOnly != true) {
                            Image(
                                Icons.Filled.RemoveCircle,
                                null,
                                Modifier.size(26.dp).clip(CircleShape).clickable {
                                    scope.launch {
                                        ContactsWriter.removeFromGroup(context, id, listOf(c.id))
                                        data.invalidateContacts(c.id)
                                    }
                                },
                                colorFilter = ColorFilter.tint(colors.red),
                            )
                        }
                    }
                    if (index < members.lastIndex) Hairline(66.dp)
                }
            }
        }
        SettingsGroup {
            if (group?.readOnly != true) {
                SettingsRow(
                    title = stringResource(R.string.add_contacts),
                    icon = Icons.Filled.PersonAdd,
                    iconColor = SettingsTint.Green,
                    chevron = false,
                ) {
                    val g = group ?: return@SettingsRow
                    val key = com.iosphone.app.data.SourceKeys.of(g.accountName, g.accountType)
                    // Only contacts that have a card in the group's own account can join it.
                    val candidates = data.contacts.filter { id !in it.groupIds && (it.sources.isEmpty() || key in it.sources) }
                    val checked = BooleanArray(candidates.size)
                    AlertDialog.Builder(context)
                        .setTitle(R.string.add_contacts)
                        .setMultiChoiceItems(candidates.map { it.name }.toTypedArray(), checked) { _, which, on -> checked[which] = on }
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            val picked = candidates.filterIndexed { i, _ -> checked[i] }.map { it.id }
                            if (picked.isNotEmpty()) {
                                scope.launch {
                                    val n = ContactsWriter.addToGroup(context, g, picked)
                                    Toast.makeText(context, if (n > 0) addedMsg else failMsg, Toast.LENGTH_SHORT).show()
                                    data.invalidateContacts(*picked.toLongArray())
                                }
                            }
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }
            }
            val numbers = members.mapNotNull { it.phones.firstOrNull()?.number }
            if (numbers.isNotEmpty()) {
                SettingsRow(
                    title = stringResource(R.string.message_group),
                    icon = Icons.Filled.Message,
                    iconColor = SettingsTint.Green,
                ) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + numbers.joinToString(";"))))
                    }
                }
            }
            val addresses = members.mapNotNull { it.emails.firstOrNull()?.address }
            if (addresses.isNotEmpty()) {
                SettingsRow(
                    title = stringResource(R.string.email_group),
                    icon = Icons.Filled.Mail,
                    iconColor = SettingsTint.Blue,
                ) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + addresses.joinToString(","))))
                    }
                }
            }
            if (group?.readOnly != true) {
                SettingsRow(
                    title = stringResource(R.string.rename_group),
                    icon = Icons.Filled.Edit,
                    iconColor = SettingsTint.Orange,
                    chevron = false,
                ) {
                    askText(context, context.getString(R.string.rename_group), group?.title.orEmpty()) { name ->
                        scope.launch {
                            if (!ContactsWriter.renameGroup(context, id, name)) {
                                Toast.makeText(context, failMsg, Toast.LENGTH_SHORT).show()
                            }
                            tick++
                        }
                    }
                }
                SettingsRow(
                    title = stringResource(R.string.delete_group),
                    icon = Icons.Filled.Delete,
                    iconColor = SettingsTint.Red,
                    chevron = false,
                    last = true,
                ) { confirmDelete = true }
            }
        }
    }
    if (confirmDelete) {
        ConfirmSheet(
            title = stringResource(R.string.delete_group),
            message = stringResource(R.string.delete_group_body),
            confirmLabel = stringResource(R.string.delete_group),
            cancelLabel = stringResource(R.string.cancel),
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    ContactsWriter.deleteGroup(context, id)
                    data.invalidate()
                    nav.pop()
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
fun SourcesScreen() {
    val context = LocalContext.current
    val data = LocalAppData.current
    val nav = LocalNav.current
    val sources by produceState<List<ContactSource>>(emptyList(), data.contacts) { value = ContactsRepository.sources(context) }
    SettingsScaffold(stringResource(R.string.contact_sources), onBack = { nav.pop() }) {
        SettingsGroup(footer = stringResource(R.string.contact_sources_footer)) {
            sources.forEachIndexed { index, s ->
                val title = sourceTitle(s) + " (" + s.count + ")"
                SettingsToggleRow(
                    title = title,
                    icon = if (s.isDevice) Icons.Filled.Group else Icons.Filled.Cloud,
                    iconColor = if (s.isDevice) SettingsTint.Teal else SettingsTint.Blue,
                    checked = s.key !in AppSettings.hiddenSources,
                    last = index == sources.lastIndex,
                ) { on ->
                    AppSettings.changeSourceHidden(s.key, !on)
                    data.invalidate()
                }
            }
        }
        if (sources.size > 1) {
            SettingsGroup(footer = stringResource(R.string.default_source_footer)) {
                val titles = sources.map { sourceTitleText(context, it) }
                val current = sources.indexOfFirst { it.key == AppSettings.defaultSource }.let { if (it < 0) sources.indexOfFirst { s -> s.isDevice }.coerceAtLeast(0) else it }
                SettingsPickerRow(
                    title = stringResource(R.string.default_source),
                    icon = Icons.Filled.PersonAdd,
                    iconColor = SettingsTint.Green,
                    options = titles,
                    selected = current,
                    last = true,
                ) { AppSettings.changeDefaultSource(sources[it].key) }
            }
        }
    }
}

private fun sourceTitleText(context: android.content.Context, s: ContactSource): String =
    if (s.isDevice) context.getString(R.string.device_storage) else s.name.ifEmpty { s.type }
