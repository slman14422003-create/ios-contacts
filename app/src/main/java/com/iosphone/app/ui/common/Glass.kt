package com.iosphone.app.ui.common

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.iosphone.app.data.AppSettings
import com.iosphone.app.ui.theme.Ios
import com.iosuite.core.elasticPress
import com.iosuite.core.liquidRim
import com.iosphone.app.ui.theme.IosType
import com.iosphone.app.ui.theme.autoDir
import com.iosphone.app.ui.theme.ltr

/**
 * Liquid Glass rim light: a bright specular edge on the top-left and bottom-right corners that fades through the
 * middle, a faint inner sheen on the upper half and a hairline. Drawn behind the content, cached per size.
 */
fun Modifier.liquidEdge(shape: Shape, strength: Float = 1f): Modifier = composed {
    this.liquidRim(shape, Ios.colors.dark, strength)
}

/** iOS 27 "Liquid Glass" slider: 0 = clear, 1 = fully tinted. The default (0.45) keeps the original tint. */
private fun clarityFactor(): Float = 0.35f + AppSettings.glassClarity * 1.45f

private fun Color.withClarity(): Color = copy(alpha = (alpha * clarityFactor()).coerceIn(0f, 0.97f))

fun Modifier.glass(shape: Shape): Modifier = composed {
    val c = Ios.colors
    this
        .shadow(
            elevation = 16.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (c.dark) 0.35f else 0.08f),
            spotColor = Color.Black.copy(alpha = if (c.dark) 0.5f else 0.18f),
        )
        .clip(shape)
        .background(c.glass.withClarity())
        .liquidEdge(shape)
}

/** Counts open menus; PhoneContent blurs and dims the whole screen while it is above zero. */
object ScreenBlur {
    var count by mutableIntStateOf(0)
}

fun Modifier.menuSurface(shape: Shape): Modifier = composed {
    val c = Ios.colors
    this
        .shadow(
            elevation = 24.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (c.dark) 0.5f else 0.12f),
            spotColor = Color.Black.copy(alpha = if (c.dark) 0.6f else 0.22f),
        )
        .clip(shape)
        .background(if (c.dark) Color(0xC7303034) else Color(0xCCF7F7F9))
        .liquidEdge(shape, 0.8f)
}

/** Set only for UI that sits *above* a BlurTarget (e.g. the bottom bar). When null, glass falls back to a translucent fill. */
val LocalBlurTarget = staticCompositionLocalOf<com.iosuite.core.glass.GlassSource?> { null }

/**
 * iOS-style glass surface. With a [LocalBlurTarget] it blurs whatever is scrolling underneath
 * using BlurView; otherwise it draws the plain translucent fill.
 */
@Composable
fun GlassBox(
    shape: Shape,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    blurRadius: Float = 26f,
    overlay: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = Ios.colors
    val target = LocalBlurTarget.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val corner = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val ground = c.background.toArgb()
    Box(
        modifier = modifier
            .shadow(
                elevation = 8.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (c.dark) 0.35f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (c.dark) 0.5f else 0.18f),
            )
            .clip(shape)
            .onSizeChanged { size ->
                corner.floatValue = glassCorner(shape, size.width, size.height, density, direction)
            },
        contentAlignment = contentAlignment,
    ) {
        if (target != null) {
            val tint = (overlay ?: c.blurTint.withClarity()).toArgb()
            androidx.compose.runtime.SideEffect { target.setBackgroundColor(ground) }
            AndroidView(
                factory = { ctx -> com.iosuite.core.glass.GlassView(ctx).also { v -> v.source = target } },
                update = { v ->
                    v.tint = tint
                    v.blurDp = blurRadius / 6.5f
                    v.corner = corner.floatValue
                },
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Box(Modifier.matchParentSize().background(overlay ?: c.glass.withClarity()))
        }
        if (target == null) Box(Modifier.matchParentSize().liquidEdge(shape))
        content()
    }
}

fun Modifier.iosRow(onClick: () -> Unit): Modifier = iosRow(null, onClick)

fun Modifier.iosRow(onLongClick: (() -> Unit)?, onClick: () -> Unit): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val tint = Ios.colors.fill
    val longPress: ((androidx.compose.ui.geometry.Offset) -> Unit)? =
        onLongClick?.let { cb -> { _: androidx.compose.ui.geometry.Offset -> cb() } }
    this
        .drawBehind { if (pressed) drawRect(tint) }
        .pointerInput(onClick, onLongClick) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                },
                onLongPress = longPress,
                onTap = { onClick() },
            )
        }
}

fun Modifier.pressable(enabled: Boolean = true, pressedScale: Float = 0.95f, onClick: () -> Unit): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    // Apple's interactive spring: the press-in starts on the touch-down frame, the release settles with almost no overshoot.
    val s = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = Motion.press(),
        label = "press",
    )
    this
        .graphicsLayer {
            scaleX = s.value
            scaleY = s.value
        }
        .pointerInput(enabled, onClick) {
            if (enabled) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onClick() },
                )
            }
        }
}

/** Interactive Liquid Glass press: the glass swells under the finger, lights up and settles back with a soft bounce. */
@Composable
internal fun rememberGlassPress(): Triple<MutableInteractionSource, androidx.compose.runtime.State<Float>, androidx.compose.runtime.State<Float>> {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) 1.1f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
        label = "glassScale",
    )
    val lit = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 700f),
        label = "glassLit",
    )
    return Triple(source, scale, lit)
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    tint: Color? = null,
    enabled: Boolean = true,
    overlay: Color? = null,
) {
    val colors = Ios.colors
    val (source, scale, lit) = rememberGlassPress()
    GlassBox(
        shape = CircleShape,
        overlay = overlay,
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .elasticPress(swell = 0f, stretch = 0.07f, reach = 3.dp)
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = lit.value * (if (colors.dark) 0.16f else 0.45f) }.background(Color.White))
        Image(icon, null, Modifier.size(iconSize), colorFilter = ColorFilter.tint(tint ?: colors.label))
    }
}

/** Same glass button with any content. */
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = Ios.colors
    val (source, scale, lit) = rememberGlassPress()
    GlassBox(
        shape = CircleShape,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .elasticPress(swell = 0f, stretch = 0.07f, reach = 3.dp)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = lit.value * (if (colors.dark) 0.16f else 0.45f) }.background(Color.White))
        content()
    }
}

@Composable
fun GlassTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color? = null,
    bold: Boolean = false,
    height: Dp = 44.dp,
    overlay: Color? = null,
) {
    val colors = Ios.colors
    val (source, scale, lit) = rememberGlassPress()
    GlassBox(
        shape = RoundedCornerShape(height / 2),
        overlay = overlay,
        modifier = modifier
            .height(height)
            .widthIn(min = 44.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .elasticPress(swell = 0f, stretch = 0.07f, reach = 3.dp)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = lit.value * (if (colors.dark) 0.16f else 0.45f) }.background(Color.White))
        BasicText(
            text,
            style = (if (bold) IosType.headline else IosType.body).copy(color = accent ?: colors.label),
            modifier = Modifier.padding(horizontal = 18.dp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

class MenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val checked: Boolean = false,
    val destructive: Boolean = false,
    val subtitle: String? = null,
    val onClick: () -> Unit,
)

@Composable
fun GlassMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<MenuItem>,
    alignment: Alignment = Alignment.TopEnd,
    offsetY: Dp = 52.dp,
    width: Dp = 250.dp,
    positionProvider: androidx.compose.ui.window.PopupPositionProvider? = null,
) {
    DisposableEffect(expanded) {
        if (expanded) ScreenBlur.count++
        onDispose { if (expanded) ScreenBlur.count-- }
    }
    if (!expanded) return
    val colors = Ios.colors
    val density = LocalDensity.current
    val offset = with(density) { IntOffset(0, offsetY.roundToPx()) }
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val origin = when {
        positionProvider != null -> TransformOrigin(0.5f, 0.5f)
        alignment == Alignment.BottomCenter -> TransformOrigin(0.5f, 1f)
        else -> TransformOrigin(if (rtl) 0f else 1f, 0f)
    }
    val body: @Composable () -> Unit = {
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(140)) + scaleIn(
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                initialScale = 0.8f,
                transformOrigin = origin,
            ),
            exit = fadeOut(tween(90)),
        ) {
            Column(Modifier.width(width).menuSurface(RoundedCornerShape(24.dp)).padding(vertical = 8.dp)) {
                items.forEachIndexed { index, item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(if (item.subtitle != null) 60.dp else 46.dp)
                            .pressable(pressedScale = 0.98f) {
                                onDismiss()
                                item.onClick()
                            }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                            if (item.checked) {
                                Image(Icons.Filled.Check, null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(colors.label))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        if (item.subtitle != null) {
                            Column(Modifier.weight(1f)) {
                                BasicText(
                                    item.label,
                                    style = IosType.body.copy(color = if (item.destructive) colors.red else colors.label).ltr(),
                                    maxLines = 1,
                                )
                                BasicText(
                                    item.subtitle,
                                    style = IosType.footnote.copy(color = colors.secondaryLabel).autoDir(),
                                    maxLines = 1,
                                )
                            }
                        } else {
                            BasicText(
                                item.label,
                                style = IosType.body.copy(color = if (item.destructive) colors.red else colors.label).autoDir(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (item.icon != null) {
                            Image(
                                item.icon,
                                null,
                                Modifier.size(20.dp),
                                colorFilter = ColorFilter.tint(if (item.destructive) colors.red else colors.label),
                            )
                        }
                    }
                    if (index < items.lastIndex) {
                        Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(0.5.dp).background(colors.separator))
                    }
                }
            }
        }
    }
    if (positionProvider != null) {
        Popup(
            popupPositionProvider = positionProvider,
            onDismissRequest = onDismiss,
            properties = PopupProperties(focusable = true),
            content = body,
        )
    } else {
        Popup(
            alignment = alignment,
            offset = offset,
            onDismissRequest = onDismiss,
            properties = PopupProperties(focusable = true),
            content = body,
        )
    }
}

private fun glassCorner(shape: Shape, width: Int, height: Int, density: androidx.compose.ui.unit.Density, direction: LayoutDirection): Float {
    if (width <= 0 || height <= 0) return 0f
    val outline = shape.createOutline(androidx.compose.ui.geometry.Size(width.toFloat(), height.toFloat()), direction, density)
    return when (outline) {
        is androidx.compose.ui.graphics.Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
        is androidx.compose.ui.graphics.Outline.Rectangle -> 0f
        else -> minOf(width, height) / 2f
    }
}
