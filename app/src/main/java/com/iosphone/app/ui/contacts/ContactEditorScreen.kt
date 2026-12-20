package com.iosphone.app.ui.contacts

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.graphics.BitmapFactory
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.view.HapticFeedbackConstants
import android.widget.EditText
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.AppSettings
import com.iosphone.app.data.Contact
import com.iosphone.app.data.ContactAddress
import com.iosphone.app.data.ContactEmail
import com.iosphone.app.data.ContactEvent
import com.iosphone.app.data.ContactPhone
import com.iosphone.app.data.ContactPhotos
import com.iosphone.app.data.ContactSource
import com.iosphone.app.data.ContactsRepository
import com.iosphone.app.data.ContactsWriter
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.data.PhoneLabels
import com.iosphone.app.ui.common.Avatar
import com.iosphone.app.ui.common.ConfirmSheet
import com.iosphone.app.ui.common.GlassMenu
import com.iosphone.app.ui.common.GlassTextButton
import com.iosphone.app.ui.common.liquidEdge
import com.iosphone.app.ui.common.LocalNav
import com.iosphone.app.ui.common.MenuItem
import com.iosphone.app.ui.common.pressable
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Kind { Phone, Email, Address, Event }

private const val CustomType = 0

private fun typesOf(kind: Kind): List<Int> = when (kind) {
    Kind.Phone -> PhoneLabels.types
    Kind.Email -> listOf(Email.TYPE_HOME, Email.TYPE_WORK, Email.TYPE_MOBILE, Email.TYPE_OTHER)
    Kind.Address -> listOf(StructuredPostal.TYPE_HOME, StructuredPostal.TYPE_WORK, StructuredPostal.TYPE_OTHER)
    Kind.Event -> listOf(Event.TYPE_BIRTHDAY, Event.TYPE_ANNIVERSARY, Event.TYPE_OTHER)
}

private fun defaultType(kind: Kind): Int = when (kind) {
    Kind.Phone -> Phone.TYPE_MOBILE
    Kind.Email -> Email.TYPE_HOME
    Kind.Address -> StructuredPostal.TYPE_HOME
    Kind.Event -> Event.TYPE_BIRTHDAY
}

private fun otherType(kind: Kind): Int = when (kind) {
    Kind.Phone -> Phone.TYPE_OTHER
    Kind.Email -> Email.TYPE_OTHER
    Kind.Address -> StructuredPostal.TYPE_OTHER
    Kind.Event -> Event.TYPE_OTHER
}

private fun typeLabel(context: android.content.Context, kind: Kind, type: Int, custom: String): String {
    val res = context.resources
    return when (kind) {
        Kind.Phone -> Phone.getTypeLabel(res, type, custom)
        Kind.Email -> Email.getTypeLabel(res, type, custom)
        Kind.Address -> StructuredPostal.getTypeLabel(res, type, custom)
        Kind.Event -> Event.getTypeLabel(res, type, custom)
    }.toString().lowercase()
}

private class FieldEntry(val id: Int, initialType: Int, initialCustom: String, initialValue: String, startVisible: Boolean) {
    var type by mutableIntStateOf(initialType)
    var custom by mutableStateOf(initialCustom)
    var value by mutableStateOf(initialValue)
    val state = MutableTransitionState(startVisible).apply { targetState = true }
    val alive: Boolean get() = state.targetState
}

private val CardShape = RoundedCornerShape(com.iosuite.core.IosDesign.CardRadius)

private fun askCustomLabel(context: android.content.Context, title: String, current: String, onDone: (String) -> Unit) {
    val input = EditText(context).apply {
        setText(current)
        setSingleLine(true)
    }
    AlertDialog.Builder(context)
        .setTitle(title)
        .setView(input)
        .setPositiveButton(android.R.string.ok) { _, _ -> onDone(input.text.toString().trim()) }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}

private fun pickDate(context: android.content.Context, current: String, onPicked: (String) -> Unit) {
    val cal = Calendar.getInstance()
    val m = Regex("""(\d{4})-(\d{2})-(\d{2})""").matchEntire(current.trim())
    if (m != null) {
        cal.set(m.groupValues[1].toInt(), m.groupValues[2].toInt() - 1, m.groupValues[3].toInt())
    }
    DatePickerDialog(
        context,
        { _, y, mo, d -> onPicked("%04d-%02d-%02d".format(y, mo + 1, d)) },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH),
    ).show()
}

/** Date as the user should read it: yyyy-MM-dd becomes a localised date, --MM-dd (no year) a day and month. */
fun eventDateText(date: String): String {
    val full = Regex("""(\d{4})-(\d{2})-(\d{2})""").matchEntire(date.trim())
    val noYear = Regex("""--(\d{2})-(\d{2})""").matchEntire(date.trim())
    val cal = Calendar.getInstance()
    return when {
        full != null -> {
            cal.set(full.groupValues[1].toInt(), full.groupValues[2].toInt() - 1, full.groupValues[3].toInt())
            java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG).format(cal.time)
        }
        noYear != null -> {
            cal.set(2000, noYear.groupValues[1].toInt() - 1, noYear.groupValues[2].toInt())
            java.text.SimpleDateFormat("d MMMM", java.util.Locale.getDefault()).format(cal.time)
        }
        else -> date
    }
}

@Composable
fun ContactEditorScreen(
    id: Long?,
    presetNumber: String?,
    presetName: String? = null,
    presetEmail: String? = null,
    presetCompany: String? = null,
    presetNote: String? = null,
    presetTitle: String? = null,
    presetAddress: String? = null,
) {
    val colors = Ios.colors
    val context = LocalContext.current
    val data = LocalAppData.current
    val nav = LocalNav.current
    // A contact the list hides (for example one without a number while "Phone Numbers Only" is on) is read from the
    // provider; otherwise the editor would believe it is a new contact and save a duplicate.
    var loaded by remember(id) { mutableStateOf(id?.let { data.contactById(it) }) }
    var missing by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (id != null && loaded == null) {
            val c = runCatching { ContactsRepository.loadOne(context, id) }.getOrNull()
            if (c == null) missing = true else loaded = c
        }
    }
    if (missing) LaunchedEffect(Unit) { nav.pop() }
    if (id != null && loaded == null) {
        Box(Modifier.fillMaxSize().background(detailPalette().backdrop))
        return
    }
    EditorForm(loaded, presetNumber, presetName, presetEmail, presetCompany, presetNote, presetTitle, presetAddress)
}

@Composable
private fun EditorForm(
    existing: Contact?,
    presetNumber: String?,
    presetName: String?,
    presetEmail: String?,
    presetCompany: String?,
    presetNote: String?,
    presetTitle: String?,
    presetAddress: String?,
) {
    val colors = Ios.colors
    val context = LocalContext.current
    val view = LocalView.current
    val data = LocalAppData.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    // A card with no structured name (only a display name) shows that name in the first-name field.
    val noStructuredName = existing != null && existing.given.isEmpty() && existing.family.isEmpty()
    var prefix by rememberSaveable { mutableStateOf(existing?.prefix.orEmpty()) }
    var given by rememberSaveable { mutableStateOf(if (existing == null) presetName.orEmpty() else if (noStructuredName) existing.name else existing.given) }
    var middle by rememberSaveable { mutableStateOf(existing?.middle.orEmpty()) }
    var family by rememberSaveable { mutableStateOf(if (existing == null || noStructuredName) "" else existing.family) }
    var suffix by rememberSaveable { mutableStateOf(existing?.suffix.orEmpty()) }
    var nickname by rememberSaveable { mutableStateOf(existing?.nickname.orEmpty()) }
    var company by rememberSaveable { mutableStateOf(existing?.company ?: presetCompany.orEmpty()) }
    var jobTitle by rememberSaveable { mutableStateOf(existing?.jobTitle ?: presetTitle.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: presetNote.orEmpty()) }
    var moreName by rememberSaveable {
        mutableStateOf(prefix.isNotEmpty() || middle.isNotEmpty() || suffix.isNotEmpty() || nickname.isNotEmpty())
    }
    val counter = remember { intArrayOf(0) }
    val phones = remember {
        mutableStateListOf<FieldEntry>().apply {
            existing?.phones?.forEach { add(FieldEntry(counter[0]++, it.type, it.custom, it.number, true)) }
            if (isEmpty() && presetNumber != null) add(FieldEntry(counter[0]++, Phone.TYPE_MOBILE, "", presetNumber, true))
        }
    }
    val emails = remember {
        mutableStateListOf<FieldEntry>().apply {
            existing?.emails?.forEach { add(FieldEntry(counter[0]++, it.type, it.custom, it.address, true)) }
            if (isEmpty() && presetEmail != null) add(FieldEntry(counter[0]++, Email.TYPE_HOME, "", presetEmail, true))
        }
    }
    val addresses = remember {
        mutableStateListOf<FieldEntry>().apply {
            existing?.addresses?.forEach { add(FieldEntry(counter[0]++, it.type, it.custom, it.text, true)) }
            if (isEmpty() && presetAddress != null) add(FieldEntry(counter[0]++, StructuredPostal.TYPE_HOME, "", presetAddress, true))
        }
    }
    val events = remember {
        mutableStateListOf<FieldEntry>().apply {
            existing?.events?.forEach { add(FieldEntry(counter[0]++, it.type, it.custom, it.date, true)) }
        }
    }
    val websites = remember {
        mutableStateListOf<FieldEntry>().apply {
            existing?.websites?.forEach { add(FieldEntry(counter[0]++, 0, "", it, true)) }
        }
    }
    var focusId by remember { mutableStateOf(-1) }
    var saving by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var photoChange by remember { mutableStateOf<ContactsWriter.PhotoChange>(ContactsWriter.PhotoChange.Keep) }
    var photoBytes by remember { mutableStateOf<ByteArray?>(null) }
    val photoPreview = remember(photoBytes) {
        photoBytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = ContactPhotos.fromUri(context, uri)
                if (bytes != null) {
                    photoBytes = bytes
                    photoChange = ContactsWriter.PhotoChange.Replace(bytes)
                } else {
                    Toast.makeText(context, context.getString(R.string.photo_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val sources by produceState<List<ContactSource>>(emptyList()) { value = ContactsRepository.sources(context) }
    val groups by produceState<List<com.iosphone.app.data.ContactGroup>>(emptyList()) { value = ContactsRepository.groups(context) }
    var groupSel by remember { mutableStateOf(existing?.groupIds.orEmpty()) }
    var chosenSource by remember { mutableStateOf<ContactSource?>(null) }
    val source = chosenSource ?: sources.firstOrNull { it.key == AppSettings.defaultSource } ?: sources.firstOrNull { it.isDevice }
    var sourceMenu by remember { mutableStateOf(false) }

    val canSave = listOf(given, family, middle, nickname, company).any { it.isNotBlank() } ||
        phones.any { it.alive && it.value.isNotBlank() } || emails.any { it.alive && it.value.isNotBlank() }
    val pal = detailPalette()
    val failMsg = stringResource(R.string.save_failed)
    val title = if (existing == null) R.string.new_contact else R.string.edit_contact
    val scrolled by remember { derivedStateOf { scroll.value > 4 } }
    val headerLine by animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = tween(160),
        label = "headerLine",
    )
    val hasPhoto = photoChange !is ContactsWriter.PhotoChange.Remove &&
        (photoBytes != null || existing?.photoUri != null || existing?.thumbUri != null)

    fun tick() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun save() {
        if (!canSave || saving) return
        saving = true
        scope.launch {
            val livePhones = phones.filter { it.alive && it.value.isNotBlank() }
            val draft = ContactsWriter.Draft(
                prefix = prefix, given = given, middle = middle, family = family, suffix = suffix,
                nickname = nickname, company = company, jobTitle = jobTitle,
                phones = livePhones.map {
                    val custom = it.type == CustomType && it.custom.isNotBlank()
                    ContactPhone(it.value, "", if (custom || it.type != CustomType) it.type else Phone.TYPE_OTHER, if (custom) it.custom else "")
                },
                emails = emails.filter { it.alive && it.value.isNotBlank() }.map {
                    val custom = it.type == CustomType && it.custom.isNotBlank()
                    ContactEmail(it.value, "", if (custom || it.type != CustomType) it.type else Email.TYPE_OTHER, if (custom) it.custom else "")
                },
                addresses = addresses.filter { it.alive && it.value.isNotBlank() }.map {
                    val custom = it.type == CustomType && it.custom.isNotBlank()
                    ContactAddress(it.value, "", if (custom || it.type != CustomType) it.type else StructuredPostal.TYPE_OTHER, if (custom) it.custom else "")
                },
                events = events.filter { it.alive && it.value.isNotBlank() }.map {
                    val custom = it.type == CustomType && it.custom.isNotBlank()
                    ContactEvent(it.value, "", if (custom || it.type != CustomType) it.type else Event.TYPE_OTHER, if (custom) it.custom else "")
                },
                websites = websites.filter { it.alive && it.value.isNotBlank() }.map { it.value },
                note = note,
            )
            val ok = ContactsWriter.save(context, existing, draft, photoChange, source)
            if (ok && existing != null) {
                val editable = groups.filter { !it.readOnly }
                if (editable.isNotEmpty()) ContactsWriter.setGroupsFor(context, existing, groupSel, editable)
            }
            saving = false
            if (ok) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                data.invalidateContacts()
                nav.pop()
            } else {
                Toast.makeText(context, failMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(pal.backdrop).statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassTextButton(stringResource(R.string.cancel), onClick = { nav.pop() }, accent = pal.ink, height = 40.dp, overlay = pal.glass)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                BasicText(stringResource(title), style = IosType.headline.copy(color = pal.ink, textAlign = TextAlign.Center))
            }
            Box(Modifier.alpha(if (canSave && !saving) 1f else 0.4f)) {
                GlassTextButton(stringResource(R.string.done), onClick = { save() }, accent = pal.ink, bold = true, height = 40.dp, overlay = pal.glass)
            }
        }
        Box(Modifier.fillMaxWidth().alpha(headerLine)) { EditorLine(0.dp) }
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val bmp = photoPreview
                if (bmp != null) {
                    Box(Modifier.size(128.dp)) {
                        Box(Modifier.matchParentSize().clip(CircleShape)) {
                            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        Box(Modifier.matchParentSize().liquidEdge(CircleShape, 0.6f))
                    }
                } else {
                    DetailAvatar(
                        listOf(given, family).filter { it.isNotBlank() }.joinToString(" "),
                        if (hasPhoto) existing?.photoUri ?: existing?.thumbUri else null,
                        128.dp,
                        pal,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTextButton(
                        stringResource(if (hasPhoto) R.string.change_photo else R.string.add_photo),
                        onClick = { photoPicker.launch("image/*") },
                        accent = pal.ink,
                        height = 36.dp,
                        overlay = pal.glass,
                    )
                    if (hasPhoto) {
                        GlassTextButton(
                            stringResource(R.string.remove_photo),
                            onClick = {
                                photoBytes = null
                                photoChange = ContactsWriter.PhotoChange.Remove
                            },
                            accent = pal.ink,
                            height = 36.dp,
                            overlay = pal.glass,
                        )
                    }
                }
            }
            EditorCard {
                if (moreName) {
                    EditorField(stringResource(R.string.name_prefix), prefix, { prefix = it }, capitalize = true)
                    EditorLine()
                }
                EditorField(
                    stringResource(R.string.first_name),
                    given,
                    { given = it },
                    autoFocus = existing == null,
                    capitalize = true,
                )
                EditorLine()
                if (moreName) {
                    EditorField(stringResource(R.string.middle_name), middle, { middle = it }, capitalize = true)
                    EditorLine()
                }
                EditorField(stringResource(R.string.last_name), family, { family = it }, capitalize = true)
                EditorLine()
                if (moreName) {
                    EditorField(stringResource(R.string.name_suffix), suffix, { suffix = it }, capitalize = true)
                    EditorLine()
                    EditorField(stringResource(R.string.nickname), nickname, { nickname = it }, capitalize = true)
                    EditorLine()
                }
                EditorField(stringResource(R.string.company), company, { company = it }, capitalize = true)
                EditorLine()
                EditorField(stringResource(R.string.job_title), jobTitle, { jobTitle = it }, capitalize = true)
                if (!moreName) {
                    EditorLine()
                    AddRow(stringResource(R.string.add_name_fields)) {
                        tick()
                        moreName = true
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            EntryCard(
                Kind.Phone, phones, counter, { focusId }, { focusId = it },
                stringResource(R.string.phone), stringResource(R.string.add_phone), KeyboardType.Phone, ::tick,
            )
            Spacer(Modifier.height(18.dp))
            EntryCard(
                Kind.Email, emails, counter, { focusId }, { focusId = it },
                stringResource(R.string.email), stringResource(R.string.add_email), KeyboardType.Email, ::tick,
            )
            Spacer(Modifier.height(18.dp))
            EntryCard(
                Kind.Address, addresses, counter, { focusId }, { focusId = it },
                stringResource(R.string.address), stringResource(R.string.add_address), KeyboardType.Text, ::tick,
            )
            Spacer(Modifier.height(18.dp))
            EntryCard(
                Kind.Event, events, counter, { focusId }, { focusId = it },
                stringResource(R.string.event_date), stringResource(R.string.add_event), KeyboardType.Text, ::tick,
            )
            Spacer(Modifier.height(18.dp))
            WebsiteCard(websites, counter, { focusId }, { focusId = it }, ::tick)
            Spacer(Modifier.height(18.dp))
            EditorCard {
                EditorField(
                    stringResource(R.string.notes),
                    note,
                    { note = it },
                    singleLine = false,
                    minHeight = 110.dp,
                    capitalize = true,
                )
            }
            val editableGroups = groups.filter { !it.readOnly }
            if (existing != null && editableGroups.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                EditorCard {
                    editableGroups.forEachIndexed { index, g ->
                        Row(
                            Modifier.fillMaxWidth().height(50.dp)
                                .clickable { groupSel = if (g.id in groupSel) groupSel - g.id else groupSel + g.id }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(g.title, style = IosType.body.copy(color = pal.ink), modifier = Modifier.weight(1f))
                            if (g.id in groupSel) {
                                Image(Icons.Filled.Check, null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(pal.ink))
                            }
                        }
                        if (index < editableGroups.lastIndex) EditorLine()
                    }
                }
            }
            if (existing == null && sources.size > 1) {
                Spacer(Modifier.height(18.dp))
                EditorCard {
                    Box {
                        Row(
                            Modifier.fillMaxWidth().height(54.dp).clickable { sourceMenu = true }.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(stringResource(R.string.save_to), style = IosType.body.copy(color = pal.ink), modifier = Modifier.weight(1f))
                            BasicText(source?.let { sourceTitle(it) }.orEmpty(), style = IosType.body.copy(color = pal.ink.copy(alpha = 0.6f)), maxLines = 1)
                        }
                        GlassMenu(
                            expanded = sourceMenu,
                            onDismiss = { sourceMenu = false },
                            alignment = Alignment.TopEnd,
                            offsetY = 48.dp,
                            width = 250.dp,
                            items = sources.map { s -> MenuItem(sourceTitle(s), checked = s.key == source?.key) { chosenSource = s } },
                        )
                    }
                }
            }
            if (existing != null) {
                Spacer(Modifier.height(18.dp))
                EditorCard {
                    DetailActionRow(stringResource(R.string.delete_contact), pal, destructive = true) { confirmDelete = true }
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(72.dp))
        }
    }
    if (confirmDelete && existing != null) {
        ConfirmSheet(
            title = stringResource(R.string.delete_one_title),
            message = stringResource(R.string.delete_one_body),
            confirmLabel = stringResource(R.string.delete_contact),
            cancelLabel = stringResource(R.string.cancel),
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    ContactsWriter.delete(context, existing.id)
                    data.invalidateContacts(existing.id)
                    nav.pop()
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
fun sourceTitle(s: ContactSource): String =
    if (s.isDevice) stringResource(R.string.device_storage) else s.name.ifEmpty { s.type }

@Composable
private fun EntryCard(
    kind: Kind,
    list: MutableList<FieldEntry>,
    counter: IntArray,
    focusId: () -> Int,
    setFocus: (Int) -> Unit,
    fieldLabel: String,
    addLabel: String,
    keyboard: KeyboardType,
    tick: () -> Unit,
) {
    EditorCard {
        list.forEach { entry ->
            key(entry.id) {
                EntryRow(entry, onGone = { list.remove(entry) }) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RemoveDot {
                            tick()
                            entry.state.targetState = false
                        }
                        Spacer(Modifier.width(10.dp))
                        TypeChip(kind, entry)
                        if (kind == Kind.Event) {
                            val context = LocalContext.current
                            val pal = detailPalette()
                            Box(
                                Modifier.weight(1f).heightIn(min = 54.dp)
                                    .clickable { pickDate(context, entry.value) { entry.value = it } }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                BasicText(
                                    if (entry.value.isEmpty()) fieldLabel else eventDateText(entry.value),
                                    style = IosType.body.copy(color = if (entry.value.isEmpty()) pal.ink.copy(alpha = 0.5f) else pal.ink),
                                )
                            }
                        } else {
                            EditorField(
                                fieldLabel,
                                entry.value,
                                { entry.value = it },
                                Modifier.weight(1f),
                                keyboardType = keyboard,
                                autoFocus = entry.id == focusId(),
                            )
                        }
                    }
                }
            }
        }
        val context = LocalContext.current
        AddRow(addLabel) {
            tick()
            val e = FieldEntry(counter[0]++, defaultType(kind), "", "", false)
            setFocus(e.id)
            list.add(e)
            if (kind == Kind.Event) pickDate(context, "") { e.value = it }
        }
    }
}

@Composable
private fun WebsiteCard(
    list: MutableList<FieldEntry>,
    counter: IntArray,
    focusId: () -> Int,
    setFocus: (Int) -> Unit,
    tick: () -> Unit,
) {
    EditorCard {
        list.forEach { entry ->
            key(entry.id) {
                EntryRow(entry, onGone = { list.remove(entry) }) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RemoveDot {
                            tick()
                            entry.state.targetState = false
                        }
                        EditorField(
                            stringResource(R.string.website),
                            entry.value,
                            { entry.value = it },
                            Modifier.weight(1f),
                            keyboardType = KeyboardType.Uri,
                            autoFocus = entry.id == focusId(),
                        )
                    }
                }
            }
        }
        AddRow(stringResource(R.string.add_website)) {
            tick()
            val e = FieldEntry(counter[0]++, 0, "", "", false)
            setFocus(e.id)
            list.add(e)
        }
    }
}

@Composable
private fun TypeChip(kind: Kind, entry: FieldEntry) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val customTitle = stringResource(R.string.custom_label)
    val items = typesOf(kind).map { t -> t to typeLabel(context, kind, t, "") }
    Box {
        LabelChip(typeLabel(context, kind, entry.type, entry.custom).ifEmpty { typeLabel(context, kind, otherType(kind), "") }) { menu = true }
        GlassMenu(
            expanded = menu,
            onDismiss = { menu = false },
            alignment = Alignment.TopStart,
            offsetY = 36.dp,
            width = 190.dp,
            items = items.map { (t, text) -> MenuItem(text, checked = entry.type == t) { entry.type = t } } +
                MenuItem(customTitle, checked = entry.type == CustomType) {
                    askCustomLabel(context, customTitle, entry.custom) { label ->
                        if (label.isNotEmpty()) {
                            entry.custom = label
                            entry.type = CustomType
                        }
                    }
                },
        )
    }
}

@Composable
private fun EditorCard(content: @Composable ColumnScope.() -> Unit) {
    val pal = detailPalette()
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(CardShape)
            .background(pal.card)
            .animateContentSize(spring(dampingRatio = 1f, stiffness = 700f)),
        content = content,
    )
}

@Composable
private fun ColumnScope.EntryRow(entry: FieldEntry, onGone: () -> Unit, content: @Composable () -> Unit) {
    val gone = !entry.state.currentState && !entry.state.targetState
    LaunchedEffect(gone) {
        if (gone) {
            delay(30)
            onGone()
        }
    }
    AnimatedVisibility(
        visibleState = entry.state,
        enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(200)) + fadeOut(tween(140)),
    ) {
        Column {
            content()
            EditorLine(52.dp)
        }
    }
}

@Composable
private fun LabelChip(text: String, onClick: () -> Unit) {
    val pal = detailPalette()
    Row(
        Modifier
            .height(30.dp)
            .pressable(pressedScale = 0.94f, onClick = onClick)
            .clip(RoundedCornerShape(15.dp))
            .background(pal.ink.copy(alpha = 0.16f))
            .padding(start = 11.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text, style = IosType.callout.copy(color = pal.ink), maxLines = 1)
        Image(Icons.Filled.KeyboardArrowDown, null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(pal.ink))
    }
}

@Composable
private fun EditorField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minHeight: Dp = 54.dp,
    autoFocus: Boolean = false,
    capitalize: Boolean = false,
) {
    val pal = detailPalette()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    if (autoFocus) {
        LaunchedEffect(Unit) {
            delay(120)
            runCatching { focus.requestFocus() }
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            if (value.isNotEmpty() && singleLine) {
                BasicText(
                    label,
                    style = IosType.caption.copy(color = if (focused) pal.ink else pal.ink.copy(alpha = 0.6f)),
                    maxLines = 1,
                )
            }
            Box {
                if (value.isEmpty()) {
                    BasicText(label, style = IosType.body.copy(color = pal.ink.copy(alpha = 0.5f)))
                }
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = singleLine,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        capitalization = if (capitalize) KeyboardCapitalization.Words else KeyboardCapitalization.None,
                        imeAction = if (singleLine) ImeAction.Next else ImeAction.Default,
                    ),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    textStyle = IosType.body.copy(color = pal.ink),
                    cursorBrush = SolidColor(pal.ink),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .onFocusChanged { focused = it.isFocused },
                )
            }
        }
        if (focused && value.isNotEmpty() && singleLine) {
            Spacer(Modifier.width(8.dp))
            Image(
                Icons.Filled.Cancel,
                null,
                Modifier.size(20.dp).clickable { onChange("") },
                colorFilter = ColorFilter.tint(pal.ink.copy(alpha = 0.6f)),
            )
        }
    }
}

@Composable
private fun RemoveDot(onClick: () -> Unit) {
    val colors = Ios.colors
    Box(
        Modifier.size(24.dp).clip(CircleShape).background(colors.red).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(Icons.Filled.Remove, null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(Color.White))
    }
}

@Composable
private fun AddRow(text: String, onClick: () -> Unit) {
    val colors = Ios.colors
    val pal = detailPalette()
    Row(
        Modifier.fillMaxWidth().height(54.dp).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(colors.green),
            contentAlignment = Alignment.Center,
        ) {
            Image(Icons.Filled.Add, null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(Color.White))
        }
        Spacer(Modifier.width(12.dp))
        BasicText(text, style = IosType.body.copy(color = pal.ink))
    }
}


@Composable
private fun EditorLine(start: Dp = 16.dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(0.5.dp).background(detailPalette().line))
}
