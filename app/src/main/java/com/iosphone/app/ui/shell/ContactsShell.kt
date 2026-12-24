package com.iosphone.app.ui.shell

import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.spring
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.lifecycle.ViewModel
import com.iosphone.app.ui.common.ScreenBlur
import com.iosuite.core.Tier
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.iosphone.app.ui.common.Motion
import androidx.compose.ui.platform.LocalContext
import com.iosphone.app.ContactIntents
import com.iosphone.app.ContactsRequest
import com.iosphone.app.R
import com.iosphone.app.data.Contact
import com.iosphone.app.ui.common.Route
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.iosphone.app.data.AppData
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.data.rememberAppData
import com.iosphone.app.ui.common.EdgeScrims
import com.iosphone.app.ui.common.GlassSearchField
import com.iosphone.app.ui.common.LocalNav
import com.iosphone.app.ui.common.Nav
import com.iosphone.app.ui.common.RequestPermissionsOnce
import com.iosphone.app.ui.common.RouteLayer
import com.iosphone.app.ui.contacts.ContactSelection
import com.iosphone.app.ui.contacts.ContactsScreen
import com.iosphone.app.ui.contacts.SelectionBar
import com.iosphone.app.ui.theme.Ios
import kotlinx.coroutines.launch

class ContactsViewModel : ViewModel() {
    var query by mutableStateOf("")
    val selection = ContactSelection()
    val nav = Nav()
}

@Composable
fun ContactsContent(
    vm: ContactsViewModel,
    request: ContactsRequest? = null,
    onRequestHandled: () -> Unit = {},
    onPick: ((Contact) -> Unit)? = null,
    returnToCaller: Boolean = false,
    onClose: () -> Unit = {},
) {
    val colors = Ios.colors
    val context = LocalContext.current
    val data = rememberAppData()
    val nav = vm.nav
    SideEffect {
        nav.returnOnEmpty = returnToCaller
        nav.onEmpty = onClose
    }
    val lowTier = Tier.low(context)
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val query = vm.query
    val selection = vm.selection
    val canRead = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    val canWrite = context.checkSelfPermission(Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
    val tick = data.version + data.resumeCount
    val importScope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(request, data.loaded, data.contacts, canRead, canWrite, tick) {
        val r = request ?: return@LaunchedEffect
        when (r) {
            is ContactsRequest.New -> {
                nav.stack.clear()
                nav.push(Route.Editor(null, r.number, r.name, r.email, r.company, r.note, r.jobTitle, r.address))
                onRequestHandled()
            }
            is ContactsRequest.Open -> {
                val quick = ContactIntents.quickId(r.uri)
                if (quick != null) {
                    if (nav.stack.lastOrNull() != Route.ContactDetail(quick)) {
                        nav.stack.clear()
                        nav.push(Route.ContactDetail(quick))
                    }
                    onRequestHandled()
                } else if (canRead && data.loaded) {
                    val id = ContactIntents.resolveContactId(context, r.uri)
                    nav.stack.clear()
                    if (id != null) nav.push(Route.ContactDetail(id))
                    onRequestHandled()
                }
            }
            is ContactsRequest.Edit -> if (canRead && data.loaded) {
                val id = ContactIntents.resolveContactId(context, r.uri)
                nav.stack.clear()
                if (id != null) nav.push(Route.Editor(id, null))
                onRequestHandled()
            }
            is ContactsRequest.InsertOrEdit -> if (canRead && data.loaded) {
                val existing = r.number?.let { data.contactFor(it) }
                nav.stack.clear()
                nav.push(
                    if (existing != null) Route.Editor(existing.id, null)
                    else Route.Editor(null, r.number, r.name, r.email, r.company, r.note, r.jobTitle, r.address),
                )
                onRequestHandled()
            }
            is ContactsRequest.ImportVcard -> if (canWrite) {
                // Mark the request done first and import outside this effect: importing changes data.contacts, which
                // restarts the effect, and a restart would cancel the import half way and then run it a second time.
                onRequestHandled()
                val title = context.getString(R.string.import_contacts)
                com.iosphone.app.ui.common.IosPrompt.current = com.iosphone.app.ui.common.IosPrompt.Choice(title, listOf(title)) {
                    importScope.launch {
                        val count = ContactIntents.importVcard(context, r.uri)
                        val text = if (count > 0) context.getString(R.string.vcard_imported, count) else context.getString(R.string.vcard_failed)
                        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                        data.invalidateContacts()
                    }
                }
            }
        }
        Unit
    }
    CompositionLocalProvider(LocalAppData provides data, LocalNav provides nav) {
        RequestPermissionsOnce()
        com.iosphone.app.ui.common.IosPromptHost()
        Box(Modifier.fillMaxSize().background(colors.background)) {
            val menuOpen = ScreenBlur.count > 0
            val menuBlur by animateFloatAsState(if (menuOpen) Motion.MenuBlur else 0f, tween(Motion.MenuMs, easing = Motion.MenuEase), label = "menuBlur")
            val menuDim by animateFloatAsState(if (menuOpen) Motion.MenuDim else 0f, tween(Motion.MenuMs, easing = Motion.MenuEase), label = "menuDim")
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val r = if (lowTier) 0f else Math.round(menuBlur / 10f) * 10f
                    renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Clamp) else null
                },
            ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        translationX = -nav.progress.value * size.width * Motion.Parallax * sign
                    },
                ) { ContactsScreen(query, onPick, selection) }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = nav.progress.value * Motion.PushDim }.background(Color.Black))
                RouteLayer(nav)
            }
            val top = nav.stack.lastOrNull()
            val ownsBars = top is Route.ContactDetail || top is Route.Editor
            val lastOwned = remember { booleanArrayOf(false) }
            if (top != null) lastOwned[0] = ownsBars
            EdgeScrims(
                base = if (nav.stack.isNotEmpty() && !colors.dark) colors.grouped else colors.background,
                alpha = { if (ownsBars) 0f else if (top == null && lastOwned[0]) 1f - nav.progress.value else 1f },
            )
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = menuDim / Motion.MenuDim }.background(Color.Black.copy(alpha = Motion.MenuDim)))
        }
    }
}

@Composable
fun ContactsChrome(vm: ContactsViewModel) {
    CompositionLocalProvider(LocalAppData provides AppData.shared, LocalNav provides vm.nav) {
        AnimatedVisibility(
            visible = vm.nav.stack.isEmpty(),
            enter = fadeIn(tween(180)) + slideInVertically(spring(dampingRatio = 1f, stiffness = Motion.PushStiffness, visibilityThreshold = IntOffset(1, 1))) { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(spring(dampingRatio = 1f, stiffness = Motion.PushStiffness, visibilityThreshold = IntOffset(1, 1))) { it / 2 },
        ) {
            Crossfade(targetState = vm.selection.active, label = "bottomBar") { selecting ->
                if (selecting) {
                    SelectionBar(vm.selection)
                } else {
                    androidx.compose.foundation.layout.Row(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                    ) {
                        GlassSearchField(
                            value = vm.query,
                            onChange = { vm.query = it },
                            modifier = Modifier.weight(1f),
                            height = 62.dp,
                        )
                        com.iosphone.app.ui.common.GlassIconButton(
                            Icons.Filled.Add,
                            onClick = { vm.nav.push(Route.Editor(null, null)) },
                            size = 62.dp,
                            iconSize = 26.dp,
                            tint = Ios.colors.tint,
                        )
                    }
                }
            }
        }
    }
}
