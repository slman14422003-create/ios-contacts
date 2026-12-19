package com.iosphone.app.ui.common

import androidx.compose.runtime.derivedStateOf
import com.iosuite.core.BackVelocity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.getValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.iosphone.app.ui.contacts.ContactDetailScreen
import com.iosphone.app.ui.contacts.ContactEditorScreen
import com.iosphone.app.ui.contacts.DuplicatesScreen
import com.iosphone.app.ui.contacts.GroupScreen
import com.iosphone.app.ui.contacts.GroupsScreen
import com.iosphone.app.ui.contacts.SourcesScreen
import com.iosphone.app.ui.contacts.SettingsScreen

sealed interface Route {
    data class ContactDetail(val id: Long) : Route
    data object Settings : Route
    data object Duplicates : Route
    data object Groups : Route
    data object Sources : Route
    data class Group(val id: Long) : Route
    data class Editor(
        val id: Long?,
        val number: String?,
        val name: String? = null,
        val email: String? = null,
        val company: String? = null,
        val note: String? = null,
        val jobTitle: String? = null,
        val address: String? = null,
    ) : Route
}

class Nav {
    val stack = mutableStateListOf<Route>()
    var returnOnEmpty by mutableStateOf(false)
    val progress = Animatable(0f)
    var onEmpty: (() -> Unit)? = null

    fun push(route: Route) {
        stack.add(route)
    }

    fun pop() {
        if (stack.isEmpty()) return
        // The last page was opened by another app of the suite: closing it hands the screen back to that app. The page
        // stays exactly as it is (removing it would slide it away and reveal this app's own base screen for a moment,
        // before the caller shows up) and the window's pop animation does the whole transition.
        if (stack.size == 1 && returnOnEmpty) {
            val handBack = onEmpty
            if (handBack != null) {
                returnOnEmpty = false
                handBack()
                return
            }
        }
        stack.removeAt(stack.lastIndex)
        if (stack.isEmpty() && returnOnEmpty) {
            returnOnEmpty = false
            onEmpty?.invoke()
        }
    }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("Nav missing") }

private data class Page(val route: Route?, val depth: Int)

@Composable
fun RouteLayer(nav: Nav, modifier: Modifier = Modifier) {
    val page = Page(nav.stack.lastOrNull(), nav.stack.size)
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val holder = remember { arrayOfNulls<Page>(1) }
    if (page.route != null) holder[0] = page
    val shown = holder[0]
    val progress = nav.progress
    var widthPx by remember { mutableStateOf(1) }
    val backScope = rememberCoroutineScope()
    val open = page.route != null
    val interactive = open && page.depth == 1 && !nav.returnOnEmpty
    LaunchedEffect(open) { progress.animateTo(if (open) 1f else 0f, Motion.pushF()) }
    val visible by remember { derivedStateOf { progress.value > 0.001f } }
    BackHandler(enabled = open && !interactive) { nav.pop() }
    PredictiveBackHandler(enabled = interactive) { events ->
        val bv = BackVelocity(1f - progress.value)
        try {
            events.collect { e ->
                val p = e.progress.coerceIn(0f, 1f)
                bv.update(p)
                progress.snapTo(1f - p)
            }
            backScope.launch { progress.animateTo(0f, Motion.pushF(), initialVelocity = -bv.value.coerceIn(0f, 8f)) }
            nav.pop()
        } catch (c: CancellationException) {
            val v = -bv.value.coerceIn(-8f, 0f)
            backScope.launch { progress.animateTo(1f, Motion.pushF(), initialVelocity = v) }
        }
    }
    if (shown == null || (!open && !visible)) return
    AnimatedContent(
        targetState = shown,
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .graphicsLayer { translationX = (1f - progress.value) * widthPx * sign },
        transitionSpec = {
            val forward = targetState.depth >= initialState.depth
            if (forward) {
                (slideInHorizontally(Motion.pushOffset()) { it * sign } togetherWith
                    slideOutHorizontally(Motion.pushOffset()) { -it * sign / 3 }).also { it.targetContentZIndex = 1f }
            } else {
                (slideInHorizontally(Motion.pushOffset()) { -it * sign / 3 } togetherWith
                    slideOutHorizontally(Motion.pushOffset()) { it * sign }).also { it.targetContentZIndex = -1f }
            }
        },
        label = "route",
    ) { p ->
        val route = p.route
        if (route != null) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                when (route) {
                    is Route.ContactDetail -> ContactDetailScreen(route.id)
                    is Route.Settings -> SettingsScreen()
                    is Route.Duplicates -> DuplicatesScreen()
                    is Route.Groups -> GroupsScreen()
                    is Route.Sources -> SourcesScreen()
                    is Route.Group -> GroupScreen(route.id)
                    is Route.Editor -> ContactEditorScreen(
                        route.id,
                        route.number,
                        route.name,
                        route.email,
                        route.company,
                        route.note,
                        route.jobTitle,
                        route.address,
                    )
                }
            }
        } else {
            Box(Modifier.fillMaxSize())
        }
    }
}
