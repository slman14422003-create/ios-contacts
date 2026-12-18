package com.iosphone.app.ui.contacts

import com.iosuite.core.heroAnchor as com_heroAnchor
import com.iosuite.core.heroTarget as com_heroTarget
import com.iosphone.app.ui.theme.ltr
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.app.Activity
import android.media.RingtoneManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.iosphone.app.ui.common.ConfirmSheet
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.Contact
import com.iosphone.app.data.ContactGroup
import com.iosphone.app.data.ContactsRepository
import com.iosphone.app.data.ContactsWriter
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.ui.common.IosIcons
import com.iosphone.app.ui.common.Avatar
import com.iosphone.app.ui.common.GlassIconButton
import com.iosphone.app.ui.common.GlassTextButton
import com.iosphone.app.ui.common.Hairline
import com.iosphone.app.ui.common.LocalNav
import com.iosphone.app.ui.common.Route
import com.iosphone.app.ui.common.GlassBox
import com.iosphone.app.ui.common.iosRow
import com.iosphone.app.ui.common.rememberGlassPress
import com.iosphone.app.ui.common.rememberCaller
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import com.iosphone.app.util.PhoneFormat
import kotlinx.coroutines.launch
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.platform.LocalView
import com.iosphone.app.ui.common.MenuItem
import com.iosphone.app.ui.common.QuickMenu
import com.iosphone.app.util.QuickCopy

@Composable
fun ContactDetailScreen(id: Long) {
    val data = LocalAppData.current
    val nav = LocalNav.current
    val colors = Ios.colors
    val context = LocalContext.current
    val cached = data.contactById(id)
    var seed by remember(id) { mutableStateOf<Contact?>(null) }
    // A contact the list does not show (hidden by a filter, or the list is still loading) is read from the provider.
    // The screen closes only when the provider no longer has it either (deleted).
    LaunchedEffect(id, cached == null) {
        if (cached == null && seed == null) {
            seed = runCatching { ContactsRepository.loadOne(context, id) }.getOrNull()
            if (seed == null) nav.pop()
        }
    }
    val contact = cached ?: seed
    if (contact == null) {
        Box(Modifier.fillMaxSize().background(if (colors.dark) colors.background else colors.grouped))
        return
    }
    ContactDetailContent(contact)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactDetailContent(contact: Contact) {
    val colors = Ios.colors
    val context = LocalContext.current
    val data = LocalAppData.current
    val nav = LocalNav.current
    val call = rememberCaller()
    val scope = rememberCoroutineScope()
    val first = contact.phones.firstOrNull()
    val screenBg = if (colors.dark) colors.background else colors.grouped
    val cardShape = RoundedCornerShape(22.dp)
    val phoneInstalled = androidx.compose.runtime.remember { com.iosphone.app.telecom.PhoneLink.installed(context) }
    val view = LocalView.current
    val heroAvatar = com.iosuite.core.rememberHeroAnchor()
    val heroName = com.iosuite.core.rememberHeroAnchor()
    val flight = { com.iosuite.core.heroOf(contact.name, contact.photoUri ?: contact.thumbUri, heroAvatar, heroName) }
    var nameMenu by remember { mutableStateOf(false) }
    var phoneMenu by remember { mutableStateOf(-1) }
    var emailMenu by remember { mutableStateOf(-1) }
    var noteMenu by remember { mutableStateOf(false) }
    val nameSource = remember { MutableInteractionSource() }
    var confirmDelete by remember { mutableStateOf(false) }
    val groups by produceState<List<ContactGroup>>(emptyList(), contact.groupIds) { value = ContactsRepository.groups(context) }
    val ringtoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val picked = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val isDefault = picked == null || picked == android.provider.Settings.System.DEFAULT_RINGTONE_URI
            scope.launch {
                ContactsWriter.setRingtone(context, contact.id, if (isDefault) null else picked.toString())
                data.invalidateContacts(contact.id)
            }
        }
    }
    val addedMsg = stringResource(R.string.added_to_group)
    val addFailMsg = stringResource(R.string.add_to_group_failed)

    Column(Modifier.fillMaxSize().background(screenBg).verticalScroll(rememberScrollState()).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, onClick = { nav.pop() }, iconSize = 28.dp)
            Spacer(Modifier.weight(1f))
            GlassTextButton(stringResource(R.string.edit), onClick = { nav.push(Route.Editor(contact.id, null)) })
        }
        Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(
                contact.name, contact.photoUri ?: contact.thumbUri, 160.dp,
                Modifier.com_heroAnchor(heroAvatar).com_heroTarget(false),
            )
            Spacer(Modifier.height(14.dp))
            BasicText(
                contact.name,
                style = IosType.largeTitle.copy(color = colors.label, textAlign = TextAlign.Center),
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .com_heroAnchor(heroName)
                    .com_heroTarget(true)
                    .combinedClickable(
                        interactionSource = nameSource,
                        indication = null,
                        onClick = {},
                        onLongClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            nameMenu = true
                        },
                    ),
            )
            QuickMenu(expanded = nameMenu, onDismiss = { nameMenu = false }, contact = contact, number = null)
            if (contact.nickname.isNotEmpty()) {
                BasicText(
                    "\u201C" + contact.nickname + "\u201D",
                    style = IosType.body.copy(color = colors.secondaryLabel, textAlign = TextAlign.Center),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                )
            }
            val org = listOf(contact.jobTitle, contact.company).filter { it.isNotEmpty() }.joinToString(", ")
            if (org.isNotEmpty()) {
                BasicText(
                    org,
                    style = IosType.body.copy(color = colors.secondaryLabel, textAlign = TextAlign.Center),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ActionCircle(IosIcons.Message, first != null) {
                com.iosphone.app.telecom.Messaging.open(context, first!!.number, hero = flight())
            }
            ActionCircle(IosIcons.Phone, first != null) { call(first!!.number) }
            ActionCircle(Icons.Filled.Mail, contact.emails.isNotEmpty()) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + contact.emails.first().address)))
                }
            }
        }
        if (contact.phones.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(cardShape).background(colors.card)) {
                contact.phones.forEachIndexed { index, phone ->
                    Row(
                        Modifier.fillMaxWidth().combinedClickable(
                            onClick = { call(phone.number) },
                            onLongClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                phoneMenu = index
                            },
                        ).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuickMenu(
                            expanded = phoneMenu == index,
                            onDismiss = { phoneMenu = -1 },
                            contact = null,
                            number = phone.number,
                            extra = listOf(
                                MenuItem(stringResource(R.string.call_action), icon = Icons.Filled.Call) { call(phone.number) },
                                MenuItem(stringResource(R.string.send_message), icon = Icons.Filled.ChatBubble) {
                                    com.iosphone.app.telecom.Messaging.open(context, phone.number, hero = flight())
                                },
                                MenuItem(stringResource(R.string.whatsapp), icon = Icons.Filled.ChatBubble) {
                                    com.iosphone.app.util.WhatsApp.open(context, phone.number)
                                },
                            ),
                        )
                        Column(Modifier.weight(1f)) {
                            BasicText(phone.label, style = IosType.footnote.copy(color = colors.secondaryLabel))
                            BasicText(
                                PhoneFormat.format(phone.number),
                                style = IosType.body.copy(color = if (colors.dark) colors.label else colors.tint).ltr(),
                            )
                        }
                        if (index == 0) {
                            Image(
                                if (contact.starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                                null,
                                Modifier.size(24.dp).clip(CircleShape).clickable {
                                    scope.launch {
                                        ContactsWriter.setStarred(context, contact.id, !contact.starred)
                                        data.invalidateContacts(contact.id)
                                    }
                                },
                                colorFilter = ColorFilter.tint(if (contact.starred) colors.tint else colors.secondaryLabel),
                            )
                        }
                    }
                    if (index < contact.phones.lastIndex) Hairline()
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (contact.emails.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(cardShape).background(colors.card)) {
                contact.emails.forEachIndexed { index, email ->
                    Column(
                        Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + email.address)))
                                }
                            },
                            onLongClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                emailMenu = index
                            },
                        ).padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        com.iosphone.app.ui.common.GlassMenu(
                            expanded = emailMenu == index,
                            onDismiss = { emailMenu = -1 },
                            width = 230.dp,
                            positionProvider = com.iosphone.app.ui.common.ClampedBelowProvider(
                                with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.roundToPx() },
                            ),
                            items = listOf(
                                MenuItem(stringResource(R.string.copy_email), icon = Icons.Filled.ContentCopy) {
                                    QuickCopy.text(context, email.address)
                                },
                            ),
                        )
                        BasicText(email.label, style = IosType.footnote.copy(color = colors.secondaryLabel))
                        BasicText(email.address, style = IosType.body.copy(color = if (colors.dark) colors.label else colors.tint))
                    }
                    if (index < contact.emails.lastIndex) Hairline()
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (contact.addresses.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(cardShape).background(colors.card)) {
                contact.addresses.forEachIndexed { index, address ->
                    Column(
                        Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address.text))))
                                }
                            },
                            onLongClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                QuickCopy.text(context, address.text)
                            },
                        ).padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        BasicText(address.label, style = IosType.footnote.copy(color = colors.secondaryLabel))
                        BasicText(address.text, style = IosType.body.copy(color = if (colors.dark) colors.label else colors.tint))
                    }
                    if (index < contact.addresses.lastIndex) Hairline()
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (contact.websites.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(cardShape).background(colors.card)) {
                contact.websites.forEachIndexed { index, site ->
                    Column(
                        Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                val url = if (site.contains("://")) site else "http://$site"
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            onLongClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                QuickCopy.text(context, site)
                            },
                        ).padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        BasicText(stringResource(R.string.website), style = IosType.footnote.copy(color = colors.secondaryLabel))
                        BasicText(site, style = IosType.body.copy(color = if (colors.dark) colors.label else colors.tint))
                    }
                    if (index < contact.websites.lastIndex) Hairline()
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (contact.events.isNotEmpty() || contact.ims.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(cardShape).background(colors.card)) {
                val rows = contact.events.map { it.label to eventDateText(it.date) } + contact.ims.map { it.label to it.value }
                rows.forEachIndexed { index, (label, text) ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        BasicText(label, style = IosType.footnote.copy(color = colors.secondaryLabel))
                        BasicText(text, style = IosType.body.copy(color = colors.label))
                    }
                    if (index < rows.lastIndex) Hairline()
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        val memberOf = groups.filter { it.id in contact.groupIds }
        if (memberOf.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(cardShape).background(colors.card).padding(16.dp)) {
                BasicText(stringResource(R.string.groups), style = IosType.footnote.copy(color = colors.secondaryLabel))
                BasicText(memberOf.joinToString(", ") { it.title }, style = IosType.body.copy(color = colors.label))
            }
            Spacer(Modifier.height(12.dp))
        }
        if (contact.note.isNotEmpty()) {
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(cardShape).background(colors.card)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            QuickCopy.text(context, contact.note)
                        },
                    )
                    .padding(16.dp),
            ) {
                BasicText(stringResource(R.string.notes), style = IosType.footnote.copy(color = colors.secondaryLabel))
                BasicText(contact.note, style = IosType.body.copy(color = colors.label))
            }
            Spacer(Modifier.height(12.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(cardShape).background(colors.card)) {
            if (first != null) {
                ActionRow(stringResource(R.string.send_message)) {
                    com.iosphone.app.telecom.Messaging.open(context, first.number, hero = flight())
                }
                Hairline()
            }
            if (first != null) {
                ActionRow(stringResource(R.string.whatsapp)) {
                    if (contact.phones.size == 1) {
                        com.iosphone.app.util.WhatsApp.open(context, first.number)
                    } else {
                        val numbers = contact.phones.map { it.number }
                        android.app.AlertDialog.Builder(context)
                            .setTitle(R.string.whatsapp)
                            .setItems(numbers.map { PhoneFormat.format(it) }.toTypedArray()) { _, i ->
                                com.iosphone.app.util.WhatsApp.open(context, numbers[i])
                            }
                            .setNegativeButton(android.R.string.cancel, null)
                            .show()
                    }
                }
                Hairline()
            }
            if (contact.emails.isNotEmpty()) {
                ActionRow(stringResource(R.string.send_email)) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + contact.emails.first().address)))
                    }
                }
                Hairline()
            }
            ActionRow(stringResource(R.string.share_contact)) { shareContact(context, contact) }
            Hairline()
            ActionRow(stringResource(R.string.add_to_group)) {
                pickGroup(
                    context,
                    groups,
                    onPick = { g ->
                        scope.launch {
                            val n = ContactsWriter.addToGroup(context, g, listOf(contact.id))
                            Toast.makeText(context, if (n > 0) addedMsg else addFailMsg, Toast.LENGTH_SHORT).show()
                            data.invalidateContacts(contact.id)
                        }
                    },
                    onCreate = { name ->
                        scope.launch {
                            val acc = ContactsRepository.sources(context).let { list -> list.firstOrNull { it.key in contact.sources } ?: list.firstOrNull { it.isDevice } }
                            val gid = ContactsWriter.createGroup(context, name, acc)
                            val g = ContactsRepository.groups(context).firstOrNull { it.id == gid }
                            val n = if (g != null) ContactsWriter.addToGroup(context, g, listOf(contact.id)) else 0
                            Toast.makeText(context, if (n > 0) addedMsg else addFailMsg, Toast.LENGTH_SHORT).show()
                            data.invalidateContacts(contact.id)
                        }
                    },
                )
            }
            Hairline()
            ActionRow(stringResource(R.string.set_ringtone)) {
                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, android.provider.Settings.System.DEFAULT_RINGTONE_URI)
                    putExtra(
                        RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                        contact.ringtone?.let { Uri.parse(it) } ?: android.provider.Settings.System.DEFAULT_RINGTONE_URI,
                    )
                }
                runCatching { ringtoneLauncher.launch(intent) }
            }
            if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                Hairline()
                ActionRow(stringResource(R.string.add_to_home)) { pinShortcut(context, contact) }
            }
            Hairline()
            ActionRow(
                stringResource(if (contact.starred) R.string.remove_favorite else R.string.add_favorite),
            ) {
                scope.launch {
                    ContactsWriter.setStarred(context, contact.id, !contact.starred)
                    data.invalidateContacts(contact.id)
                }
            }
            if (phoneInstalled && first != null) {
                Hairline()
                ActionRow(stringResource(R.string.call_history_block), destructive = true) {
                    com.iosphone.app.telecom.PhoneLink.openCallInfo(context, first.number, flight())
                }
            }
            Hairline()
            ActionRow(stringResource(R.string.delete_contact), destructive = true) { confirmDelete = true }
        }
        if (confirmDelete) {
            ConfirmSheet(
                title = stringResource(R.string.delete_one_title),
                message = stringResource(R.string.delete_one_body),
                confirmLabel = stringResource(R.string.delete_contact),
                cancelLabel = stringResource(R.string.cancel),
                onConfirm = {
                    confirmDelete = false
                    scope.launch {
                        ContactsWriter.delete(context, contact.id)
                        data.invalidateContacts(contact.id)
                        nav.pop()
                    }
                },
                onDismiss = { confirmDelete = false },
            )
        }
        Spacer(Modifier.height(48.dp))
    }
}

private fun pinShortcut(context: android.content.Context, contact: Contact) {
    runCatching {
        val lookup = ContactsContract.Contacts.getLookupUri(contact.id, contact.lookupKey)
        val intent = Intent(Intent.ACTION_VIEW, lookup).setClass(context, com.iosphone.app.ContactsActivity::class.java)
        val photo = (contact.photoUri ?: contact.thumbUri)?.let { u ->
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(u))?.use { android.graphics.BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
        val icon = if (photo != null) {
            IconCompat.createWithAdaptiveBitmap(photo)
        } else {
            IconCompat.createWithResource(context, R.mipmap.ic_contacts)
        }
        val info = ShortcutInfoCompat.Builder(context, "contact_" + contact.id)
            .setShortLabel(contact.name)
            .setIcon(icon)
            .setIntent(intent)
            .build()
        ShortcutManagerCompat.requestPinShortcut(context, info, null)
    }
}

private fun shareContact(context: android.content.Context, contact: Contact) {
    runCatching {
        val key = contact.lookupKey
        val intent = Intent(Intent.ACTION_SEND)
        if (key != null) {
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, key)
            intent.type = ContactsContract.Contacts.CONTENT_VCARD_TYPE
            intent.putExtra(Intent.EXTRA_STREAM, uri)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else {
            intent.type = "text/plain"
            intent.putExtra(Intent.EXTRA_TEXT, contact.name + " " + contact.phones.joinToString { it.number })
        }
        context.startActivity(Intent.createChooser(intent, null))
    }
}

@Composable
private fun ActionCircle(icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val colors = Ios.colors
    val (source, scale, lit) = rememberGlassPress()
    GlassBox(
        shape = CircleShape,
        modifier = Modifier
            .size(60.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = lit.value * (if (colors.dark) 0.16f else 0.45f) }
                .background(androidx.compose.ui.graphics.Color.White),
        )
        Image(icon, null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(colors.label))
    }
}

@Composable
fun ActionRow(text: String, destructive: Boolean = false, onClick: () -> Unit) {
    val colors = Ios.colors
    Box(
        Modifier.fillMaxWidth().height(52.dp).iosRow(onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(text, style = IosType.body.copy(color = if (destructive) colors.red else colors.tint))
    }
}
