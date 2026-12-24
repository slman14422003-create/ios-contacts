package com.iosphone.app.ui.contacts

import com.iosuite.core.liquidRim
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.iosuite.core.rememberAvatarPhoto
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.iosphone.app.ui.common.initialsOf
import com.iosphone.app.ui.common.liquidEdge
import com.iosphone.app.data.AppSettings
import com.iosphone.app.telecom.SimManager
import com.iosphone.app.telecom.SimInfo
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.foundation.ScrollState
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
import com.iosphone.app.ui.common.GlassMenu
import com.iosphone.app.ui.common.ClampedBelowProvider
import com.iosphone.app.ui.common.resolveSim
import com.iosuite.core.ContactPrefs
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
    LaunchedEffect(id) {
        if (data.contactById(id) == null && seed == null) {
            val one = com.iosphone.app.util.safely { ContactsRepository.loadOne(context, id) }
            if (one != null) {
                seed = one
            } else {
                snapshotFlow { data.loaded }.first { it }
                if (data.contactById(id) == null) nav.pop()
            }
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
    val scope = rememberCoroutineScope()
    val first = contact.phones.firstOrNull()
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

    val pal = detailPalette()
    val density = LocalDensity.current
    val topPx = WindowInsets.statusBars.getTop(density).toFloat()
    val topDp = with(density) { topPx.toDp() }
    val sims by produceState<List<SimInfo>>(emptyList()) {
        value = withContext(Dispatchers.IO) { SimManager.list(context) }
    }
    var simId by remember(contact.id) { mutableStateOf(ContactPrefs.simOf(context, contact.id)) }
    val pickedSim = sims.firstOrNull { it.id == simId }
    val showSim = sims.size >= 2
    val shownSim = remember(sims, pickedSim) {
        if (!showSim) null else {
            val handle = resolveSim(context, first?.number.orEmpty(), pickedSim?.handle)
            sims.firstOrNull { it.handle == handle } ?: sims.firstOrNull()
        }
    }
    var starOverride by remember(contact.id, contact.starred) { mutableStateOf<Boolean?>(null) }
    val starred = starOverride ?: contact.starred
    var circleMenu by remember { mutableStateOf(0) }
    var favMenu by remember { mutableStateOf(0) }
    var favAction by remember { mutableStateOf("") }
    val gapPx = with(density) { 8.dp.roundToPx() }
    val edgePx = with(density) { 14.dp.roundToPx() }
    val actionMessage = stringResource(R.string.fav_action_message)
    val actionCall = stringResource(R.string.call_action)
    val actionVideo = stringResource(R.string.fav_action_video)
    val actionMail = stringResource(R.string.email)
    val commitFavorite: (String, String) -> Unit = { action, value ->
        starOverride = true
        scope.launch {
            ContactPrefs.setFavorite(context, contact.id, action, value)
            val ok = ContactsWriter.setStarred(context, contact.id, true)
            if (ok) data.invalidateContacts(contact.id) else {
                starOverride = null
                ContactPrefs.removeFavorite(context, contact.id)
            }
        }
    }
    val dropFavorite: () -> Unit = {
        starOverride = false
        scope.launch {
            val ok = ContactsWriter.setStarred(context, contact.id, false)
            if (ok) data.invalidateContacts(contact.id) else starOverride = null
        }
    }
    val call = rememberCaller { pickedSim?.handle }
    val videoCall = rememberCaller(video = true) { pickedSim?.handle }
    val telegramInstalled = remember { com.iosphone.app.util.Telegram.installed(context) }

    // Collapsing header: the name, SIM chip and action circles travel up with the content until they reach the
    // pinned positions below the top bar (measured from the reference design), the avatar stays put and dissolves,
    // and everything scrolling underneath fades out towards the top edge.
    val scroll = rememberScrollState()
    var nameCenter by remember { mutableFloatStateOf(0f) }
    var simTop by remember { mutableFloatStateOf(0f) }
    var circlesTop by remember { mutableFloatStateOf(0f) }
    val pinName = topPx + with(density) { 28.dp.toPx() }
    val pinSim = topPx + with(density) { 50.dp.toPx() }
    val pinCircles = topPx + with(density) { (if (showSim) 99.dp else 66.dp).toPx() }
    val fadeFrom = topPx + with(density) { 12.dp.toPx() }
    val fadeTo = topPx + with(density) { 160.dp.toPx() }
    val progress: () -> Float = { (scroll.value / (circlesTop - pinCircles).coerceAtLeast(1f)).coerceIn(0f, 1f) }

    Box(Modifier.fillMaxSize().background(pal.backdrop)) {
        DetailBackdrop(contact.photoUri ?: contact.thumbUri, colors.dark)
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = topDp + 82.dp)
                .size(184.dp)
                .graphicsLayer {
                    val p = progress()
                    alpha = 1f - 0.82f * p
                    val r = Math.round(p * 36f / 6f) * 6f
                    renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Decal) else null
                },
        ) {
            DetailAvatar(
                contact.name, contact.photoUri ?: contact.thumbUri, 184.dp, pal,
                Modifier.com_heroAnchor(heroAvatar).com_heroTarget(false),
            )
        }
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Spacer(Modifier.height(topDp + 82.dp + 184.dp + 22.dp))
            Box(
                Modifier
                    .zIndex(3f)
                    .fillMaxWidth()
                    .onPlaced { nameCenter = it.positionInParent().y + it.size.height / 2f }
                    .graphicsLayer {
                        val p = progress()
                        translationY = scroll.value - p * (nameCenter - pinName)
                        val s = 1f - 0.4f * p
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    contact.name,
                    style = IosType.largeTitle.copy(color = pal.ink, textAlign = TextAlign.Center),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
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
            }
            val org = listOf(contact.jobTitle, contact.company).filter { it.isNotEmpty() }.joinToString(", ")
            if (contact.nickname.isNotEmpty() || org.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().fadeUnderHeader(scroll, fadeFrom, fadeTo),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (contact.nickname.isNotEmpty()) {
                        BasicText(
                            "\u201C" + contact.nickname + "\u201D",
                            style = IosType.body.copy(color = pal.sub, textAlign = TextAlign.Center),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                        )
                    }
                    if (org.isNotEmpty()) {
                        BasicText(
                            org,
                            style = IosType.body.copy(color = pal.sub, textAlign = TextAlign.Center),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (showSim) {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .zIndex(2f)
                        .fillMaxWidth()
                        .onPlaced { simTop = it.positionInParent().y }
                        .graphicsLayer { translationY = maxOf(0f, scroll.value - (simTop - pinSim)) },
                    contentAlignment = Alignment.Center,
                ) {
                    SimChip(sims, shownSim) {
                        simId = it.id
                        ContactPrefs.setSim(context, contact.id, it.id)
                    }
                }
            }
            Spacer(Modifier.height(if (showSim) 17.dp else 20.dp))
            Row(
                Modifier
                    .zIndex(2f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .onPlaced { circlesTop = it.positionInParent().y }
                    .graphicsLayer { translationY = maxOf(0f, scroll.value - (circlesTop - pinCircles)) },
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val phoneItems: (androidx.compose.ui.graphics.vector.ImageVector, (String) -> Unit) -> List<MenuItem> = { icon, act ->
                    contact.phones.map { ph ->
                        MenuItem(PhoneFormat.format(ph.number), icon = icon, subtitle = ph.label.cap()) { act(ph.number) }
                    }
                }
                val openMessage: (String) -> Unit = { n -> com.iosphone.app.telecom.Messaging.open(context, n, hero = flight()) }
                val openMail: (String) -> Unit = { a ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", a, null))) }
                }
                CircleWithMenu(
                    IosIcons.Message, first != null, pal, circleMenu == 1, { circleMenu = it },
                    1, phoneItems(IosIcons.Message, openMessage), gapPx, edgePx,
                ) { openMessage(first!!.number) }
                CircleWithMenu(
                    IosIcons.Phone, first != null, pal, circleMenu == 2, { circleMenu = it },
                    2, phoneItems(IosIcons.Phone) { call(it) }, gapPx, edgePx,
                ) { call(first!!.number) }
                CircleWithMenu(
                    Icons.Filled.Videocam, first != null, pal, circleMenu == 3, { circleMenu = it },
                    3, phoneItems(Icons.Filled.Videocam) { videoCall(it) }, gapPx, edgePx,
                ) { videoCall(first!!.number) }
                CircleWithMenu(
                    Icons.Filled.Mail, contact.emails.isNotEmpty(), pal, circleMenu == 4, { circleMenu = it },
                    4, contact.emails.map { e -> MenuItem(e.address, icon = Icons.Filled.Mail, subtitle = e.label.cap()) { openMail(e.address) } }, gapPx, edgePx,
                ) { openMail(contact.emails.first().address) }
            }
            Spacer(Modifier.height(37.dp))
            Column(Modifier.fadeUnderHeader(scroll, fadeFrom, fadeTo)) {
                if (contact.phones.isNotEmpty()) {
                    DetailCard(pal) {
                        contact.phones.forEachIndexed { index, phone ->
                            Row(
                                Modifier.fillMaxWidth().combinedClickable(
                                    onClick = { call(phone.number) },
                                    onLongClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        phoneMenu = index
                                    },
                                ).padding(horizontal = 16.dp, vertical = 14.dp),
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
                                    BasicText(phone.label, style = IosType.callout.copy(color = pal.sub))
                                    BasicText(
                                        PhoneFormat.format(phone.number),
                                        style = IosType.body.copy(color = pal.ink, fontWeight = FontWeight.SemiBold).ltr(),
                                    )
                                }
                            }
                            if (index < contact.phones.lastIndex) DetailDivider(pal)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    DetailCard(pal) {
                        contact.phones.forEachIndexed { index, phone ->
                            val intl = PhoneFormat.format("+" + com.iosphone.app.util.WhatsApp.international(context, phone.number))
                            if (index > 0) DetailDivider(pal)
                            MessengerRow(stringResource(R.string.whatsapp), intl, pal) {
                                com.iosphone.app.util.WhatsApp.open(context, phone.number)
                            }
                            if (telegramInstalled) {
                                DetailDivider(pal)
                                MessengerRow(stringResource(R.string.telegram), intl, pal) {
                                    com.iosphone.app.util.Telegram.open(context, phone.number)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (contact.emails.isNotEmpty()) {
                    DetailCard(pal) {
                        contact.emails.forEachIndexed { index, email ->
                            Column(
                                Modifier.fillMaxWidth().combinedClickable(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", email.address, null)))
                                        }
                                    },
                                    onLongClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        emailMenu = index
                                    },
                                ).padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                com.iosphone.app.ui.common.GlassMenu(
                                    expanded = emailMenu == index,
                                    onDismiss = { emailMenu = -1 },
                                    width = 230.dp,
                                    positionProvider = com.iosphone.app.ui.common.ClampedBelowProvider(
                                        with(density) { 6.dp.roundToPx() },
                                    ),
                                    items = listOf(
                                        MenuItem(stringResource(R.string.copy_email), icon = Icons.Filled.ContentCopy) {
                                            QuickCopy.text(context, email.address)
                                        },
                                    ),
                                )
                                BasicText(email.label, style = IosType.callout.copy(color = pal.sub))
                                BasicText(email.address, style = IosType.body.copy(color = pal.ink, fontWeight = FontWeight.SemiBold))
                            }
                            if (index < contact.emails.lastIndex) DetailDivider(pal)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (contact.addresses.isNotEmpty()) {
                    DetailCard(pal) {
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
                                ).padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                BasicText(address.label, style = IosType.callout.copy(color = pal.sub))
                                BasicText(address.text, style = IosType.body.copy(color = pal.ink, fontWeight = FontWeight.SemiBold))
                            }
                            if (index < contact.addresses.lastIndex) DetailDivider(pal)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (contact.websites.isNotEmpty()) {
                    DetailCard(pal) {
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
                                ).padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                BasicText(stringResource(R.string.website), style = IosType.callout.copy(color = pal.sub))
                                BasicText(site, style = IosType.body.copy(color = pal.ink, fontWeight = FontWeight.SemiBold))
                            }
                            if (index < contact.websites.lastIndex) DetailDivider(pal)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (contact.events.isNotEmpty() || contact.ims.isNotEmpty()) {
                    DetailCard(pal) {
                        val rows = contact.events.map { it.label to eventDateText(it.date) } + contact.ims.map { it.label to it.value }
                        rows.forEachIndexed { index, (label, text) ->
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                                BasicText(label, style = IosType.callout.copy(color = pal.sub))
                                BasicText(text, style = IosType.body.copy(color = pal.ink, fontWeight = FontWeight.SemiBold))
                            }
                            if (index < rows.lastIndex) DetailDivider(pal)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                val memberOf = groups.filter { it.id in contact.groupIds }
                if (memberOf.isNotEmpty()) {
                    DetailCard(pal) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                            BasicText(stringResource(R.string.groups), style = IosType.callout.copy(color = pal.sub))
                            BasicText(
                                memberOf.joinToString(", ") { it.title },
                                style = IosType.body.copy(color = pal.ink, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (contact.note.isNotEmpty()) {
                    DetailCard(pal) {
                        Column(
                            Modifier.fillMaxWidth()
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        QuickCopy.text(context, contact.note)
                                    },
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            BasicText(stringResource(R.string.notes), style = IosType.callout.copy(color = pal.sub))
                            BasicText(contact.note, style = IosType.body.copy(color = pal.ink, fontWeight = FontWeight.SemiBold))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                DetailCard(pal) {
                    DetailActionRow(stringResource(R.string.share_contact), pal) { shareContact(context, contact) }
                    DetailDivider(pal)
                    DetailActionRow(stringResource(R.string.add_to_group), pal) {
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
                    DetailDivider(pal)
                    DetailActionRow(stringResource(R.string.set_ringtone), pal) {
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
                        DetailDivider(pal)
                        DetailActionRow(stringResource(R.string.add_to_home), pal) { pinShortcut(context, contact) }
                    }
                    DetailDivider(pal)
                    Box {
                        DetailActionRow(
                            stringResource(if (starred) R.string.remove_favorite else R.string.add_favorite),
                            pal,
                        ) {
                            if (starred) dropFavorite() else favMenu = 1
                        }
                        val actionItems = buildList {
                            if (contact.phones.isNotEmpty()) {
                                add(MenuItem(actionMessage, icon = Icons.Filled.ChatBubble) {
                                    if (contact.phones.size > 1) { favAction = ContactPrefs.MESSAGE; favMenu = 2 }
                                    else commitFavorite(ContactPrefs.MESSAGE, contact.phones.first().number)
                                })
                                add(MenuItem(actionCall, icon = Icons.Filled.Call) {
                                    if (contact.phones.size > 1) { favAction = ContactPrefs.CALL; favMenu = 2 }
                                    else commitFavorite(ContactPrefs.CALL, contact.phones.first().number)
                                })
                                add(MenuItem(actionVideo, icon = Icons.Filled.Videocam) {
                                    if (contact.phones.size > 1) { favAction = ContactPrefs.VIDEO; favMenu = 2 }
                                    else commitFavorite(ContactPrefs.VIDEO, contact.phones.first().number)
                                })
                            }
                            if (contact.emails.isNotEmpty()) {
                                add(MenuItem(actionMail, icon = Icons.Filled.Mail) {
                                    if (contact.emails.size > 1) { favAction = ContactPrefs.MAIL; favMenu = 2 }
                                    else commitFavorite(ContactPrefs.MAIL, contact.emails.first().address)
                                })
                            }
                        }
                        GlassMenu(
                            expanded = favMenu == 1 && actionItems.isNotEmpty(),
                            onDismiss = { favMenu = 0 },
                            items = actionItems,
                            width = 250.dp,
                            positionProvider = ClampedBelowProvider(gapPx, edgePx),
                        )
                        GlassMenu(
                            expanded = favMenu == 2,
                            onDismiss = { favMenu = 0 },
                            items = if (favAction == ContactPrefs.MAIL) {
                                contact.emails.map { e -> MenuItem(e.address, icon = Icons.Filled.Mail, subtitle = e.label.cap()) { commitFavorite(favAction, e.address) } }
                            } else {
                                contact.phones.map { ph -> MenuItem(PhoneFormat.format(ph.number), icon = favoriteMenuIcon(favAction), subtitle = ph.label.cap()) { commitFavorite(favAction, ph.number) } }
                            },
                            width = 264.dp,
                            positionProvider = ClampedBelowProvider(gapPx, edgePx),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (phoneInstalled && first != null) {
                    DetailCard(pal) {
                        DetailActionRow(stringResource(R.string.call_history_block), pal) {
                            com.iosphone.app.telecom.PhoneLink.openCallInfo(context, first.number, flight())
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                DetailCard(pal) {
                    DetailActionRow(stringResource(R.string.delete_contact), pal, destructive = true) { confirmDelete = true }
                }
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
            Spacer(Modifier.navigationBarsPadding().height(40.dp))
        }
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).zIndex(10f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                onClick = { nav.pop() },
                size = 40.dp,
                iconSize = 26.dp,
                tint = pal.ink,
                overlay = pal.glass,
            )
            Spacer(Modifier.weight(1f))
            GlassTextButton(
                stringResource(R.string.edit),
                onClick = { nav.push(Route.Editor(contact.id, null)) },
                accent = pal.ink,
                height = 40.dp,
                overlay = pal.glass,
            )
        }
    }
}

private const val BackdropPx = 48

@Composable
private fun DetailBackdrop(uri: String?, dark: Boolean) {
    if (uri == null) return
    val entry = rememberAvatarPhoto(uri, 96).entry ?: return
    val soft by produceState<ImageBitmap?>(null, entry) {
        value = withContext(Dispatchers.Default) { runCatching { softened(entry.bitmap) }.getOrNull() }
    }
    val image = soft ?: return
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(220)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium)
        Box(Modifier.fillMaxSize().background(if (dark) Color.Black.copy(alpha = 0.46f) else Color.White.copy(alpha = 0.62f)))
    }
}

private fun softened(source: ImageBitmap): ImageBitmap {
    val src = source.asAndroidBitmap()
    val scale = BackdropPx.toFloat() / maxOf(src.width, src.height)
    val w = (src.width * scale).toInt().coerceAtLeast(1)
    val h = (src.height * scale).toInt().coerceAtLeast(1)
    val small = Bitmap.createScaledBitmap(src, w, h, true)
    var from = IntArray(w * h)
    small.getPixels(from, 0, w, 0, 0, w, h)
    var to = IntArray(w * h)
    repeat(3) {
        boxBlur(from, to, w, h, 1, w)
        boxBlur(to, from, h, w, w, 1)
    }
    to = from
    return Bitmap.createBitmap(to, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun boxBlur(from: IntArray, to: IntArray, length: Int, lines: Int, step: Int, lineStep: Int) {
    val radius = 4
    for (line in 0 until lines) {
        for (i in 0 until length) {
            var r = 0
            var g = 0
            var b = 0
            for (k in -radius..radius) {
                val c = from[line * lineStep + (i + k).coerceIn(0, length - 1) * step]
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
            }
            val n = radius * 2 + 1
            to[line * lineStep + i * step] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
    }
}

internal class DetailPalette(
    val ink: Color,
    val sub: Color,
    val card: Color,
    val line: Color,
    val glass: Color,
    val avatarFill: Color,
    val backdrop: Brush,
)

/** Dark values are measured from the reference screenshots; the light set is an adaptation (no light reference yet). */
@Composable
internal fun detailPalette(): DetailPalette {
    val dark = Ios.colors.dark
    return remember(dark) {
        if (dark) {
            DetailPalette(
                ink = Color.White,
                sub = Color.White.copy(alpha = 0.92f),
                card = Color.White.copy(alpha = 0.09f),
                line = Color.White.copy(alpha = 0.20f),
                glass = Color.Black.copy(alpha = 0.16f),
                avatarFill = Color.White.copy(alpha = 0.12f),
                backdrop = Brush.verticalGradient(
                    0f to Color(0xFF6B7590),
                    0.13f to Color(0xFF6A7392),
                    0.21f to Color(0xFF62668B),
                    0.30f to Color(0xFF585580),
                    0.43f to Color(0xFF473D6F),
                    0.56f to Color(0xFF352C59),
                    0.64f to Color(0xFF2B234C),
                    0.77f to Color(0xFF20193B),
                    0.85f to Color(0xFF1D1637),
                    1f to Color(0xFF1A1430),
                ),
            )
        } else {
            DetailPalette(
                ink = Color.Black,
                sub = Color.Black.copy(alpha = 0.6f),
                card = Color.White.copy(alpha = 0.72f),
                line = Color.Black.copy(alpha = 0.12f),
                glass = Color.White.copy(alpha = 0.45f),
                avatarFill = Color.White.copy(alpha = 0.25f),
                backdrop = Brush.verticalGradient(
                    0f to Color(0xFFC9CEE6),
                    0.5f to Color(0xFFE4E5F2),
                    1f to Color(0xFFF2F2F7),
                ),
            )
        }
    }
}

/** Content scrolling under the header dissolves towards the top edge (transparent at [fromPx], opaque at [toPx]). */
private fun Modifier.fadeUnderHeader(scroll: ScrollState, fromPx: Float, toPx: Float): Modifier = composed {
    var top by remember { mutableFloatStateOf(0f) }
    this
        .onPlaced { top = it.positionInParent().y }
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val shift = top - scroll.value
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black),
                    startY = fromPx - shift,
                    endY = toPx - shift,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
}

@Composable
private fun DetailCard(pal: DetailPalette, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(com.iosuite.core.IosDesign.CardRadius)
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(shape).background(pal.card).liquidRim(shape, Ios.colors.dark, 0.75f),
        content = content,
    )
}

@Composable
private fun DetailDivider(pal: DetailPalette) {
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(0.5.dp).background(pal.line))
}

@Composable
internal fun DetailActionRow(text: String, pal: DetailPalette, destructive: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(52.dp).iosRow(onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(text, style = IosType.headline.copy(color = if (destructive) Ios.colors.red else pal.ink))
    }
}

@Composable
private fun MessengerRow(label: String, number: String, pal: DetailPalette, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().iosRow(onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(label, style = IosType.callout.copy(color = pal.sub))
            BasicText(number, style = IosType.body.copy(color = pal.ink, fontWeight = FontWeight.SemiBold).ltr())
        }
        Box(Modifier.size(33.dp).clip(CircleShape).background(pal.glass), contentAlignment = Alignment.Center) {
            Image(IosIcons.Message, null, Modifier.size(15.dp), colorFilter = ColorFilter.tint(pal.ink))
        }
    }
}

@Composable
internal fun DetailAvatar(name: String, photo: String?, size: Dp, pal: DetailPalette, modifier: Modifier = Modifier) {
    if (photo != null) {
        Box(modifier.size(size)) {
            Avatar(name, photo, size)
            Box(Modifier.matchParentSize().liquidEdge(CircleShape, 0.6f))
        }
    } else {
        val letters = remember(name) { initialsOf(name) }
        Box(
            modifier.size(size).clip(CircleShape).background(pal.avatarFill).liquidEdge(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (letters.isEmpty()) {
                Image(Icons.Filled.Person, null, Modifier.size(size * 0.6f), colorFilter = ColorFilter.tint(pal.ink))
            } else {
                BasicText(
                    letters,
                    style = TextStyle(color = pal.ink, fontSize = (size.value * 0.5f).sp, fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}

/** Which SIM this contact is called with. Hidden when the phone has fewer than two SIMs. */
@Composable
private fun SimChip(sims: List<SimInfo>, current: SimInfo?, onPick: (SimInfo) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    Box {
        Row(
            Modifier.height(32.dp).clip(CircleShape).background(Color(0xFFE0E0E0)).clickable { open = true }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                Image(Icons.Filled.SimCard, null, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(Color(0xFF6094F7)))
                if (current != null) {
                    BasicText(
                        (current.slot + 1).toString(),
                        style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
            Image(Icons.Filled.ArrowDropDown, null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(Color(0xFF686868)))
        }
        com.iosphone.app.ui.common.GlassMenu(
            expanded = open,
            onDismiss = { open = false },
            width = 230.dp,
            positionProvider = com.iosphone.app.ui.common.ClampedBelowProvider(gap),
            items = sims.map { sim ->
                MenuItem(sim.label, icon = Icons.Filled.SimCard, checked = sim.id == current?.id) { onPick(sim) }
            },
        )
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

private fun String.cap(): String = replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

private fun favoriteMenuIcon(action: String): androidx.compose.ui.graphics.vector.ImageVector = when (action) {
    ContactPrefs.MESSAGE -> IosIcons.Message
    ContactPrefs.VIDEO -> Icons.Filled.Videocam
    ContactPrefs.MAIL -> Icons.Filled.Mail
    else -> IosIcons.Phone
}

@Composable
private fun CircleWithMenu(
    icon: ImageVector,
    enabled: Boolean,
    pal: DetailPalette,
    open: Boolean,
    setOpen: (Int) -> Unit,
    id: Int,
    items: List<MenuItem>,
    gapPx: Int,
    edgePx: Int,
    onSingle: () -> Unit,
) {
    Box {
        ActionCircle(icon, enabled, pal) { if (items.size > 1) setOpen(id) else onSingle() }
        GlassMenu(
            expanded = open && items.size > 1,
            onDismiss = { setOpen(0) },
            items = items,
            width = 264.dp,
            positionProvider = ClampedBelowProvider(gapPx, edgePx),
        )
    }
}

@Composable
private fun ActionCircle(icon: ImageVector, enabled: Boolean, pal: DetailPalette, onClick: () -> Unit) {
    val colors = Ios.colors
    val (source, scale, lit) = rememberGlassPress()
    GlassBox(
        shape = CircleShape,
        overlay = pal.glass,
        modifier = Modifier
            .size(62.dp)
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
                .background(Color.White),
        )
        Image(
            icon, null,
            Modifier.size(24.dp).alpha(if (enabled) 1f else 0.45f),
            colorFilter = ColorFilter.tint(pal.ink),
        )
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
