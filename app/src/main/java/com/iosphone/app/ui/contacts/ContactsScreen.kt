package com.iosphone.app.ui.contacts

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.combinedClickable
import com.iosuite.core.liquidRim
import com.iosphone.app.ui.common.Motion
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import com.iosphone.app.ui.theme.autoDir
import android.Manifest
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.iosphone.app.ui.common.glass
import com.iosphone.app.ui.common.iosRow
import kotlin.math.exp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iosphone.app.R
import com.iosphone.app.data.Contact
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.domain.ContactSearch
import com.iosphone.app.ui.common.Avatar
import com.iosphone.app.ui.common.GlassIconButton
import com.iosphone.app.ui.common.Hairline
import com.iosphone.app.ui.common.LocalNav
import com.iosphone.app.ui.common.PermissionGate
import com.iosphone.app.ui.common.Route
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.ui.platform.LocalContext
import com.iosphone.app.data.AppSettings
import com.iosphone.app.data.FrequentContacts
import com.iosphone.app.ui.common.GlassTextButton
import java.text.Collator
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.unit.IntOffset
import com.iosphone.app.ui.common.MenuItem
import com.iosphone.app.ui.common.QuickMenu
import com.iosphone.app.ui.common.rememberClipboardNumber
import com.iosphone.app.ui.theme.ltr
import com.iosphone.app.util.PhoneFormat

private const val ArabicOrder = "ابتثجحخدذرزسشصضطظعغفقكلمنهوي"

private fun normalizeLetter(c: Char): Char = when (c) {
    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
    'ى', 'ئ' -> 'ي'
    'ة' -> 'ه'
    'ؤ' -> 'و'
    else -> c
}

private fun sectionRank(section: String): Int {
    if (section == "#") return 100000
    val c = section[0]
    val arabic = ArabicOrder.indexOf(c)
    return when {
        arabic >= 0 -> arabic
        c.code < 0x250 -> 1000 + c.code
        else -> 5000 + c.code
    }
}

/**
 * Kept as a separate function with two separate returns on purpose. With `if (..) sortedMap else linkedMap` the compiler
 * merges the two branch types into java.util.SequencedMap (Java 21, Android 15+ only), and the app then dies with
 * NoClassDefFoundError on Android 12-14 (minSdk is 31). Do not merge them back into one expression.
 */
private fun buildSections(ordered: List<Contact>, byLast: Boolean, query: String): Map<String, List<Contact>> {
    if (query.isBlank()) {
        val sorted = java.util.TreeMap<String, List<Contact>>(sectionComparator)
        for ((letter, people) in ordered.groupBy { sectionOf(sortName(it, byLast)) }) sorted[letter] = people
        return sorted
    }
    val single = HashMap<String, List<Contact>>(2)
    single[""] = ordered
    return single
}

private val sectionComparator = Comparator<String> { a, b -> sectionRank(a).compareTo(sectionRank(b)) }

private fun sectionOf(name: String): String {
    val first = name.trim().firstOrNull() ?: return "#"
    if (!first.isLetter()) return "#"
    return normalizeLetter(first).uppercaseChar().toString()
}

@Composable
fun ContactsScreen(query: String = "", onPick: ((Contact) -> Unit)? = null, selection: ContactSelection) {
    PermissionGate(
        Manifest.permission.READ_CONTACTS,
        stringResource(R.string.contacts_perm_title),
        stringResource(R.string.contacts_perm_body),
    ) { ContactList(query, onPick, selection) }
}

private val IndexWidth = 30.dp

private fun splitName(c: Contact): Pair<String, String> {
    val full = c.name.trim()
    if (c.family.isNotEmpty() && full.length > c.family.length && full.endsWith(c.family)) {
        return full.removeSuffix(c.family).trim() to c.family
    }
    val parts = full.split(' ').filter { it.isNotEmpty() }
    return if (parts.size > 1) parts.dropLast(1).joinToString(" ") to parts.last() else "" to full
}

private fun sortName(c: Contact, byLast: Boolean): String {
    if (!byLast) return c.name
    val (given, family) = splitName(c)
    return (family + " " + given).trim()
}

private class TopSection(val key: String, val titleRes: Int, val people: List<Contact>)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactList(query: String, onPick: ((Contact) -> Unit)?, selection: ContactSelection) {
    val colors = Ios.colors
    val context = LocalContext.current
    val data = LocalAppData.current
    val nav = LocalNav.current
    val all = data.contacts
    val byLast = AppSettings.sortBy == 1
    val filtered = remember(all, query) { ContactSearch.filter(all, query) }
    val ordered = remember(filtered, byLast, query) {
        if (query.isNotBlank() || !byLast) {
            filtered
        } else {
            val collator = Collator.getInstance()
            filtered.map { collator.getCollationKey(sortName(it, true)) to it }.sortedWith(compareBy { it.first }).map { it.second }
        }
    }
    val sections = remember(ordered, byLast, query) { buildSections(ordered, byLast, query) }
    val showFavorites = AppSettings.showFavorites
    val favorites = remember(all, showFavorites, query) {
        if (query.isBlank() && showFavorites) all.filter { it.starred } else emptyList()
    }
    val showFrequent = AppSettings.showFrequent
    var frequentIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    LaunchedEffect(showFrequent, all) {
        frequentIds = if (showFrequent) FrequentContacts.load(context, data) else emptyList()
    }
    val frequent = remember(frequentIds, all, query) {
        if (query.isBlank()) frequentIds.mapNotNull { id -> data.contactById(id) } else emptyList()
    }
    val topSections = remember(favorites, frequent) {
        buildList {
            if (favorites.isNotEmpty()) add(TopSection("fav", R.string.favorites, favorites))
            if (frequent.isNotEmpty()) add(TopSection("freq", R.string.frequently_contacted, frequent))
        }
    }
    val favoriteCards = onPick == null && !selection.active
    val topCount = topSections.sumOf { if (favoriteCards && it.key == "fav") 2 else 1 + it.people.size }
    val clipNumber = rememberClipboardNumber()
    var clipDismissed by remember { mutableStateOf<String?>(null) }
    val showClip = onPick == null && !selection.active && query.isBlank() && clipNumber != null &&
        clipNumber != clipDismissed && data.loaded && data.contactFor(clipNumber) == null
    val extraTop = if (showClip) 1 else 0
    val indexMap = remember(sections, topCount, extraTop) {
        val map = LinkedHashMap<String, Int>()
        var i = 1 + topCount + extraTop
        for ((letter, people) in sections) {
            map[letter] = i
            i += (if (letter.isEmpty()) 0 else 1) + people.size
        }
        map
    }
    val visibleIds = remember(filtered) { filtered.map { it.id } }
    val allSelected = visibleIds.isNotEmpty() && selection.ids.containsAll(visibleIds)
    val listState = rememberLazyListState()
    // Created once for the screen: every row used to register its own ActivityResultLauncher (rememberCaller) and read
    // three string resources, which cost a binder-free but real amount of work for each row that scrolled in.
    val rowCaller = com.iosphone.app.ui.common.rememberCaller()
    val selectText = stringResource(R.string.select_action)
    val callText = stringResource(R.string.call_action)
    val messageText = stringResource(R.string.send_message)
    // remember: a new instance on every recomposition would make every visible row recompose too.
    val rowLabels = remember(selectText, callText, messageText) { RowLabels(selectText, callText, messageText) }
    val showIndex = query.isBlank() && sections.size > 1
    val rowEndInset = if (showIndex) IndexWidth - 4.dp else 0.dp
    var activeLetter by remember { mutableStateOf<String?>(null) }
    var lastLetter by remember { mutableStateOf("") }
    val isActive by remember { derivedStateOf { activeLetter != null } }
    val blurAnim = animateFloatAsState(
        targetValue = if (isActive) 44f else 0f,
        animationSpec = tween(260),
        label = "indexBlur",
    )
    val dimAnim = animateFloatAsState(
        targetValue = if (isActive) 0.32f else 0f,
        animationSpec = tween(260),
        label = "indexDim",
    )

    BackHandler(enabled = selection.active) { selection.stop() }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val r = Math.round(blurAnim.value / 7f) * 7f
                    renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Clamp) else null
                },
            contentPadding = PaddingValues(bottom = 150.dp),
            // UIScrollView's deceleration, shared with Phone and Messages.
            flingBehavior = com.iosuite.core.IosScroll.fling(),
        ) {
            item(key = "top", contentType = "top") {
                Spacer(Modifier.statusBarsPadding().height(64.dp))
            }
            if (showClip && clipNumber != null) {
                item(key = "clip", contentType = "clip") {
                    ClipNumberRow(
                        clipNumber,
                        onSave = { nav.push(Route.Editor(null, clipNumber)) },
                        onDismiss = { clipDismissed = clipNumber },
                    )
                }
            }
            for (section in topSections) {
                stickyHeader(key = "t_" + section.key, contentType = "header") {
                    SectionHeader(stringResource(section.titleRes))
                }
                if (favoriteCards && section.key == "fav") {
                    item(key = "fav_cards", contentType = "cards") {
                        FavoriteCards(section.people, rowEndInset, selection, rowCaller, rowLabels)
                    }
                } else items(section.people, key = { section.key + "_" + it.id }, contentType = { "contact" }) { c ->
                    // Placement animation only while selecting (rows close up after a delete); idle scrolling pays nothing for it.
                    val m = if (selection.active) Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = rowPlacement) else Modifier
                    ListRow(c, rowEndInset, selection, onPick, rowCaller, rowLabels, m)
                }
            }
            for ((letter, people) in sections) {
                if (letter.isNotEmpty()) {
                    stickyHeader(key = "h_$letter", contentType = "header") { SectionHeader(letter) }
                }
                items(people, key = { it.id }, contentType = { "contact" }) { c ->
                    val m = if (selection.active) Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = rowPlacement) else Modifier
                    ListRow(c, rowEndInset, selection, onPick, rowCaller, rowLabels, m)
                }
            }
            if (filtered.isEmpty() && data.loaded) {
                item(key = "empty", contentType = "empty") {
                    BasicText(
                        stringResource(R.string.no_results),
                        style = IosType.body.copy(color = colors.secondaryLabel, textAlign = TextAlign.Center),
                        modifier = Modifier.fillMaxWidth().padding(48.dp),
                    )
                }
            }
        }
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(colors.background, colors.background.copy(alpha = 0.94f), Color.Transparent)))
                .statusBarsPadding(),
        ) {
            Box(Modifier.fillMaxWidth().height(60.dp)) {
                Row(Modifier.align(Alignment.CenterStart).padding(start = 16.dp)) {
                    if (selection.active) {
                        GlassTextButton(
                            stringResource(if (allSelected) R.string.deselect_all else R.string.select_all),
                            onClick = { if (allSelected) selection.replace(emptyList()) else selection.replace(visibleIds) },
                        )
                    } else if (onPick == null && all.isNotEmpty()) {
                        GlassTextButton(stringResource(R.string.edit), onClick = { selection.start() }, accent = colors.tint)
                    }
                }
                BasicText(
                    if (selection.active) stringResource(R.string.n_selected, selection.ids.size) else stringResource(R.string.contacts_title),
                    style = IosType.headline.copy(color = colors.label, textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).widthIn(max = 190.dp),
                )
                Row(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)) {
                    if (selection.active) {
                        GlassTextButton(stringResource(R.string.done), onClick = { selection.stop() }, accent = colors.tint, bold = true)
                    } else {
                        GlassIconButton(Icons.Filled.Settings, onClick = { nav.push(Route.Settings) })
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = dimAnim.value }.background(Color.Black))
        AnimatedVisibility(
            visible = isActive,
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 500f), initialScale = 0.6f),
            exit = fadeOut(tween(140)) + scaleOut(Motion.smooth(0.24f), targetScale = 0.8f),
        ) {
            BasicText(
                lastLetter,
                style = IosType.largeTitle.copy(color = Color.White, fontSize = 110.sp, fontWeight = FontWeight.Bold),
            )
        }
        if (showIndex) {
            SideIndex(
                letters = sections.keys.toList(),
                onSelect = { l -> indexMap[l]?.let { listState.requestScrollToItem(it) } },
                onActive = {
                    activeLetter = it
                    if (it != null) lastLetter = it
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .statusBarsPadding()
                    .padding(top = 112.dp, bottom = 150.dp),
            )
        }
    }
}

private val rowPlacement = spring<IntOffset>(dampingRatio = 1f, stiffness = 700f, visibilityThreshold = IntOffset.VisibilityThreshold)

@Composable
private fun ListRow(
    c: Contact,
    endInset: Dp,
    selection: ContactSelection,
    onPick: ((Contact) -> Unit)?,
    callNumber: (String) -> Unit,
    labels: RowLabels,
    modifier: Modifier = Modifier,
) {
    val nav = LocalNav.current
    val view = LocalView.current
    var menu by remember { mutableStateOf(false) }
    val selectLabel = labels.select
    val callLabel = labels.call
    val messageLabel = labels.message
    val ctx = LocalContext.current
    val handleLong: () -> Unit = {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (selection.active) selection.toggle(c.id) else menu = true
    }
    Box(modifier.fillMaxWidth()) {
        ContactRow(
            c,
            endInset = endInset,
            selecting = selection.active,
            selected = c.id in selection.ids,
            onLongClick = handleLong,
        ) {
            when {
                selection.active -> selection.toggle(c.id)
                onPick != null -> onPick(c)
                else -> nav.push(Route.ContactDetail(c.id))
            }
        }
        if (menu) {
            QuickMenu(
                expanded = true,
                onDismiss = { menu = false },
                contact = c,
                number = null,
                extra = buildList {
                    val first = c.phones.firstOrNull()?.number
                    if (onPick == null && first != null) {
                        add(MenuItem(callLabel, icon = Icons.Filled.Call) { callNumber(first) })
                        add(MenuItem(messageLabel, icon = Icons.Filled.ChatBubble) { com.iosphone.app.telecom.Messaging.open(ctx, first) })
                    }
                    if (onPick == null) add(MenuItem(selectLabel, icon = Icons.Filled.Check) { selection.start(c.id) })
                },
            )
        }
    }
}

@Composable
private fun FavoriteCards(
    people: List<Contact>,
    endInset: Dp,
    selection: ContactSelection,
    callNumber: (String) -> Unit,
    labels: RowLabels,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val overflow = people.size > 8
    val shown = if (overflow && !expanded) people.take(7) else people
    val cells: List<Contact?> = if (overflow) shown + listOf<Contact?>(null) else shown
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 16.dp, end = endInset.coerceAtLeast(16.dp), top = 8.dp, bottom = 8.dp)) {
        val width = (maxWidth - 36.dp) / 4
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            for (line in cells.chunked(4)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (c in line) {
                        if (c != null) FavoriteCard(c, width, selection, callNumber, labels)
                        else MoreCard(people.drop(shown.size), expanded, width) { expanded = !expanded }
                    }
                }
            }
        }
    }
}

private fun cardFill(dark: Boolean): Color = if (dark) Color(0xFF262628) else Color(0xFFF0F0F3)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteCard(
    c: Contact,
    width: Dp,
    selection: ContactSelection,
    callNumber: (String) -> Unit,
    labels: RowLabels,
) {
    val colors = Ios.colors
    val nav = LocalNav.current
    val view = LocalView.current
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.width(width).combinedClickable(
            onClick = { nav.push(Route.ContactDetail(c.id)) },
            onLongClick = {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                menu = true
            },
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(width, width * 1.5f).clip(shape).background(cardFill(colors.dark)).liquidRim(shape, colors.dark, 0.5f),
            contentAlignment = Alignment.Center,
        ) {
            Avatar(c.name, c.photoUri ?: c.thumbUri, width * 0.62f)
        }
        Spacer(Modifier.height(6.dp))
        BasicText(
            c.name.trim().split(' ').firstOrNull().orEmpty(),
            style = IosType.footnote.copy(color = colors.secondaryLabel),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (menu) {
            QuickMenu(
                expanded = true,
                onDismiss = { menu = false },
                contact = c,
                number = null,
                extra = buildList {
                    val first = c.phones.firstOrNull()?.number
                    if (first != null) {
                        add(MenuItem(labels.call, icon = Icons.Filled.Call) { callNumber(first) })
                        add(MenuItem(labels.message, icon = Icons.Filled.ChatBubble) { com.iosphone.app.telecom.Messaging.open(ctx, first) })
                    }
                    add(MenuItem(labels.select, icon = Icons.Filled.Check) { selection.start(c.id) })
                },
            )
        }
    }
}

@Composable
private fun MoreCard(rest: List<Contact>, expanded: Boolean, width: Dp, onClick: () -> Unit) {
    val colors = Ios.colors
    val height = width * 1.5f
    val miniWidth = (width - 6.dp) / 2
    val miniHeight = (height - 6.dp) / 2
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.width(width).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (line in 0..1) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (column in 0..1) {
                        val c = rest.getOrNull(line * 2 + column)
                        Box(
                            Modifier.size(miniWidth, miniHeight).clip(shape).background(cardFill(colors.dark)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (c != null) Avatar(c.name, c.thumbUri, miniWidth * 0.7f)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        BasicText(
            stringResource(if (expanded) R.string.show_less else R.string.show_all),
            style = IosType.footnote.copy(color = colors.secondaryLabel),
            maxLines = 1,
        )
    }
}

@Composable
private fun ClipNumberRow(number: String, onSave: () -> Unit, onDismiss: () -> Unit) {
    val colors = Ios.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.card).liquidRim(RoundedCornerShape(20.dp), colors.dark, 0.6f)
            .iosRow(onSave)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(stringResource(R.string.clip_number_title), style = IosType.footnote.copy(color = colors.secondaryLabel))
            BasicText(PhoneFormat.format(number), style = IosType.body.copy(color = colors.label).ltr(), maxLines = 1)
        }
        BasicText(stringResource(R.string.clip_save), style = IosType.body.copy(color = colors.tint, fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.width(12.dp))
        Image(
            Icons.Filled.Close,
            null,
            Modifier.size(20.dp).clip(CircleShape).clickable(onClick = onDismiss),
            colorFilter = ColorFilter.tint(colors.secondaryLabel),
        )
    }
}

@Composable
private fun SectionHeader(letter: String) {
    val colors = Ios.colors
    Box(
        Modifier.fillMaxWidth().height(30.dp).background(colors.background).padding(start = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(
            letter,
            style = IosType.body.copy(color = colors.secondaryLabel, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

@androidx.compose.runtime.Immutable
private class RowLabels(val select: String, val call: String, val message: String)

@Composable
fun ContactRow(
    c: Contact,
    endInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
    selecting: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = Ios.colors
    val lastFirst = AppSettings.nameFormat == 1
    val text = remember(c.name, c.given, c.family, lastFirst) {
        buildAnnotatedString {
            val (given, family) = splitName(c)
            when {
                given.isEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(family) }
                lastFirst -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(family) }
                    append(" " + given)
                }
                else -> {
                    append(given + " ")
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(family) }
                }
            }
        }
    }
    Column(modifier.fillMaxWidth().iosRow(onLongClick, onClick)) {
        Row(
            Modifier.fillMaxWidth().height(68.dp).padding(start = 0.dp, end = 12.dp + endInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                if (selecting) SelectionDot(selected)
            }
            Avatar(c.name, c.thumbUri, 50.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    text,
                    style = IosType.body.copy(color = colors.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold).autoDir(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (AppSettings.showNumbers && c.phones.isNotEmpty()) {
                    BasicText(
                        PhoneFormat.format(c.phones.first().number),
                        style = IosType.footnote.copy(color = colors.secondaryLabel).ltr(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Image(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(colors.secondaryLabel.copy(alpha = 0.6f)),
            )
        }
        Hairline(88.dp, endInset)
    }
}

@Composable
private fun SelectionDot(selected: Boolean) {
    val colors = Ios.colors
    val fill by animateColorAsState(if (selected) colors.tint else Color.Transparent, tween(140), label = "dotFill")
    Box(
        Modifier
            .requiredSize(24.dp)
            .clip(CircleShape)
            .background(fill)
            .border(1.5.dp, if (selected) colors.tint else colors.secondaryLabel, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Image(Icons.Filled.Check, null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(Color.White))
        }
    }
}

@Composable
private fun SideIndex(
    letters: List<String>,
    onSelect: (String) -> Unit,
    onActive: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Ios.colors
    val view = LocalView.current
    val density = LocalDensity.current
    val waveSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    val currentLetters by rememberUpdatedState(letters)
    val currentSelect by rememberUpdatedState(onSelect)
    val currentActive by rememberUpdatedState(onActive)
    var fingerY by remember { mutableFloatStateOf(0f) }
    var active by remember { mutableStateOf(false) }
    var lastIndex by remember { mutableStateOf(-1) }
    val activation = animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "indexWave",
    )

    BoxWithConstraints(modifier.fillMaxHeight().width(IndexWidth)) {
        val availPx = with(density) { maxHeight.toPx() }
        val minSlot = with(density) { 13.dp.toPx() }
        val maxSlot = with(density) { 19.dp.toPx() }
        val slotPx = (availPx / letters.size).coerceIn(minSlot, maxSlot)
        val topPx = ((availPx - slotPx * letters.size) / 2f).coerceAtLeast(0f)
        val waveShift = with(density) { 34.dp.toPx() }
        val slotDp = with(density) { slotPx.toDp() }

        fun pick(y: Float) {
            fingerY = y
            val list = currentLetters
            val idx = ((y - topPx) / slotPx).toInt().coerceIn(0, maxOf(list.size - 1, 0))
            if (idx != lastIndex) {
                lastIndex = idx
                val tick = if (android.os.Build.VERSION.SDK_INT >= 34) {
                    HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                } else {
                    HapticFeedbackConstants.CLOCK_TICK
                }
                view.performHapticFeedback(tick)
                currentActive(list[idx])
                currentSelect(list[idx])
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(topPx, slotPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        active = true
                        lastIndex = -1
                        pick(down.position.y)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            pick(change.position.y)
                        }
                        active = false
                        lastIndex = -1
                        currentActive(null)
                    }
                },
        ) {
            Column(Modifier.padding(top = with(density) { topPx.toDp() })) {
                letters.forEachIndexed { i, letter ->
                    Box(
                        Modifier
                            .height(slotDp)
                            .width(IndexWidth)
                            .graphicsLayer {
                                val a = activation.value
                                if (a > 0.001f) {
                                    val center = topPx + slotPx * (i + 0.5f)
                                    val d = (center - fingerY) / slotPx
                                    val bump = exp(-(d * d) / 5f) * a
                                    translationX = waveSign * bump * waveShift
                                    scaleX = 1f + 0.7f * bump
                                    scaleY = 1f + 0.7f * bump
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            letter,
                            style = IosType.caption.copy(
                                color = colors.tint,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        }
    }
}
