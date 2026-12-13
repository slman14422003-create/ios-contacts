package com.iosphone.app.ui.common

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
    /** How far the back gesture has dragged the top page away (0..1); the base screen's parallax and dim follow it. */
    var backProgress by mutableFloatStateOf(0f)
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
    val ms = Motion.PushMs
    val ease = Motion.PushEase
    // Back gesture on the first page above the base screen: the page follows the finger (like the iOS edge swipe),
    // can be cancelled, and on release finishes the slide itself. Deeper pages keep the normal animated pop.
    val drag = remember { Animatable(0f) }
    var skipNextAnimation by remember { mutableStateOf(false) }
    var widthPx by remember { mutableStateOf(1) }
    val backScope = rememberCoroutineScope()
    // When closing this page returns to the app that opened it (Phone -> Contacts), the screen under it is not where the
    // user is going, so it must never be revealed: that case keeps the plain pop, which hands over to the caller.
    val interactive = page.route != null && page.depth == 1 && !nav.returnOnEmpty
    LaunchedEffect(drag) { snapshotFlow { drag.value }.collect { nav.backProgress = it } }
    // A new page opened while the last gesture was still settling starts from a clean state.
    LaunchedEffect(page.depth) { if (page.depth > 0 && drag.value != 0f) drag.snapTo(0f) }
    BackHandler(enabled = page.route != null && !interactive) { nav.pop() }
    PredictiveBackHandler(enabled = interactive) { events ->
        try {
            events.collect { e -> drag.snapTo(e.progress.coerceIn(0f, 1f)) }
            drag.animateTo(1f, tween(((1f - drag.value) * ms).toInt().coerceAtLeast(140), easing = ease))
            skipNextAnimation = true
            nav.pop()
            // The base screen keeps following the gesture (progress stays at 1) until its own slide-back has finished.
            backScope.launch {
                delay(ms + 60L)
                if (nav.stack.isEmpty()) drag.snapTo(0f)
            }
        } catch (c: CancellationException) {
            backScope.launch { drag.animateTo(0f, tween((drag.value * ms).toInt().coerceAtLeast(140), easing = ease)) }
        }
    }
    AnimatedContent(
        targetState = page,
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .graphicsLayer { translationX = drag.value * widthPx * sign },
        transitionSpec = {
            val skip = skipNextAnimation && targetState.route == null
            if (skip) skipNextAnimation = false
            val forward = targetState.depth >= initialState.depth
            val slideIn = slideInHorizontally(tween(ms, easing = ease)) { it * sign }
            val slideOut = slideOutHorizontally(tween(ms, easing = ease)) { it * sign }
            val parallaxIn = slideInHorizontally(tween(ms, easing = ease)) { -it * sign / 3 } + fadeIn(tween(ms))
            val parallaxOut = slideOutHorizontally(tween(ms, easing = ease)) { -it * sign / 3 } + fadeOut(tween(ms))
            when {
                skip -> EnterTransition.None togetherWith ExitTransition.None
                initialState.route == null -> (slideIn togetherWith fadeOut(tween(ms))).also { it.targetContentZIndex = 1f }
                targetState.route == null -> (fadeIn(tween(ms)) togetherWith slideOut).also { it.targetContentZIndex = -1f }
                forward -> (slideIn togetherWith parallaxOut).also { it.targetContentZIndex = 1f }
                else -> (parallaxIn togetherWith slideOut).also { it.targetContentZIndex = -1f }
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
