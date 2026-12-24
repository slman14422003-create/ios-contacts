package com.iosphone.app.ui.contacts

import com.iosuite.core.liquidRim
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.Contact
import com.iosphone.app.data.ContactsWriter
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.domain.Duplicates
import com.iosphone.app.ui.common.Avatar
import com.iosphone.app.ui.common.Hairline
import com.iosphone.app.ui.common.LocalNav
import com.iosphone.app.ui.common.SettingsScaffold
import com.iosphone.app.ui.common.pressable
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import com.iosphone.app.ui.theme.autoDir
import com.iosphone.app.ui.theme.ltr
import com.iosphone.app.util.PhoneFormat
import kotlinx.coroutines.launch

@Composable
fun DuplicatesScreen() {
    val colors = Ios.colors
    val data = LocalAppData.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val groups = remember(data.contacts) { Duplicates.find(data.contacts) }
    var busy by remember { mutableStateOf(false) }

    SettingsScaffold(stringResource(R.string.duplicates_title), onBack = { nav.pop() }) {
        if (groups.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 96.dp, start = 32.dp, end = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    stringResource(R.string.no_duplicates),
                    style = IosType.title3.copy(color = colors.label, textAlign = TextAlign.Center),
                )
                Spacer(Modifier.height(8.dp))
                BasicText(
                    stringResource(R.string.duplicates_hint),
                    style = IosType.callout.copy(color = colors.secondaryLabel, textAlign = TextAlign.Center),
                )
            }
        } else {
            Box(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .height(50.dp)
                    .alpha(if (busy) 0.5f else 1f)
                    .pressable(enabled = !busy) {
                        scope.launch {
                            busy = true
                            var merged = 0
                            for (group in groups) {
                                if (ContactsWriter.merge(context, group.map { it.id })) merged++
                            }
                            data.invalidateContacts()
                            busy = false
                            Toast.makeText(context, context.getString(R.string.merged_n, merged), Toast.LENGTH_SHORT).show()
                        }
                    }
                    .clip(RoundedCornerShape(25.dp))
                    .background(colors.tint),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    stringResource(R.string.merge_all, groups.size),
                    style = IosType.headline.copy(color = Color.White),
                )
            }
            Spacer(Modifier.height(10.dp))
            BasicText(
                stringResource(R.string.duplicates_hint),
                style = IosType.footnote.copy(color = colors.secondaryLabel),
                modifier = Modifier.padding(horizontal = 32.dp),
            )
            Spacer(Modifier.height(20.dp))
            for (group in groups) {
                key(group.first().id) {
                    DuplicateCard(group, enabled = !busy) {
                        scope.launch {
                            busy = true
                            ContactsWriter.merge(context, group.map { it.id })
                            data.invalidateContacts()
                            busy = false
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun DuplicateCard(group: List<Contact>, enabled: Boolean, onMerge: () -> Unit) {
    val colors = Ios.colors
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(com.iosuite.core.IosDesign.CardRadius)).background(colors.card).liquidRim(RoundedCornerShape(com.iosuite.core.IosDesign.CardRadius), colors.dark, 0.6f)) {
        group.forEachIndexed { index, c ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(c.name, c.thumbUri, 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(
                        c.name,
                        style = IosType.body.copy(color = colors.label).autoDir(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val phone = c.phones.firstOrNull()
                    if (phone != null) {
                        BasicText(
                            PhoneFormat.format(phone.number),
                            style = IosType.footnote.copy(color = colors.secondaryLabel).ltr(),
                            maxLines = 1,
                        )
                    }
                }
            }
            if (index < group.lastIndex) Hairline(66.dp)
        }
        Hairline(0.dp)
        Box(Modifier.alpha(if (enabled) 1f else 0.5f)) {
            ActionRow(stringResource(R.string.merge)) { if (enabled) onMerge() }
        }
    }
}
