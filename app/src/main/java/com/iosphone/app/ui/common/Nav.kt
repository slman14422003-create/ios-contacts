package com.iosphone.app.ui.common

import androidx.activity.compose.BackHandler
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
    var returnOnEmpty = false
    var onEmpty: (() -> Unit)? = null

    fun push(route: Route) {
        stack.add(route)
    }

    fun pop() {
        if (stack.isEmpty()) return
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
    BackHandler(enabled = page.route != null) { nav.pop() }
    AnimatedContent(
        targetState = page,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            val forward = targetState.depth >= initialState.depth
            val slideIn = slideInHorizontally(tween(ms, easing = ease)) { it * sign }
            val slideOut = slideOutHorizontally(tween(ms, easing = ease)) { it * sign }
            val parallaxIn = slideInHorizontally(tween(ms, easing = ease)) { -it * sign / 3 } + fadeIn(tween(ms))
            val parallaxOut = slideOutHorizontally(tween(ms, easing = ease)) { -it * sign / 3 } + fadeOut(tween(ms))
            when {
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
