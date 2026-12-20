package com.iosphone.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import kotlin.math.max
import kotlin.math.roundToInt

object SettingsTint {
    val Blue = Color(0xFF007AFF)
    val Green = Color(0xFF34C759)
    val Orange = Color(0xFFFF9500)
    val Purple = Color(0xFFAF52DE)
    val Indigo = Color(0xFF5856D6)
    val Teal = Color(0xFF30B0C7)
    val Pink = Color(0xFFFF2D55)
    val Yellow = Color(0xFFFFB800)
    val Gray = Color(0xFF8E8E93)
    val Red = Color(0xFFFF3B30)
}

@Composable
fun SettingsScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = Ios.colors
    val bg = if (colors.dark) colors.background else colors.grouped
    Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, onClick = onBack, iconSize = 28.dp)
        }
        BasicText(
            title,
            style = IosType.title1.copy(color = colors.label, fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
        )
        content()
        Spacer(Modifier.height(32.dp))
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
fun SettingsGroup(
    header: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Ios.colors
    if (header != null) {
        BasicText(
            header.uppercase(),
            style = IosType.footnote.copy(color = colors.secondaryLabel),
            modifier = Modifier.padding(start = 32.dp, end = 32.dp, bottom = 7.dp),
        )
    }
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(com.iosuite.core.IosDesign.CardRadius)).background(colors.card),
        content = content,
    )
    if (footer != null) {
        BasicText(
            footer,
            style = IosType.footnote.copy(color = colors.secondaryLabel),
            modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp),
        )
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
fun SettingsIconTile(icon: ImageVector, color: Color) {
    Box(
        Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Image(icon, null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(Color.White))
    }
}

@Composable
fun SettingsRow(
    title: String,
    icon: ImageVector,
    iconColor: Color,
    value: String? = null,
    chevron: Boolean = true,
    last: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = Ios.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp).iosRow(onClick).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsIconTile(icon, iconColor)
            Spacer(Modifier.width(14.dp))
            if (value != null) {
                // The title keeps its own width; a long value (an e-mail address) shrinks and ends with "..." instead of
                // squeezing the title into one letter per line.
                BasicText(title, style = IosType.body.copy(color = colors.label), modifier = Modifier.widthIn(max = 210.dp))
                Spacer(Modifier.width(12.dp))
                BasicText(
                    value,
                    style = IosType.body.copy(color = colors.secondaryLabel, textAlign = androidx.compose.ui.text.style.TextAlign.End),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
            } else {
                BasicText(title, style = IosType.body.copy(color = colors.label), modifier = Modifier.weight(1f))
            }
            if (chevron) {
                Image(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    null,
                    Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(colors.secondaryLabel),
                )
            }
        }
        if (!last) Hairline(60.dp)
    }
}

@Composable
fun SettingsPickerRow(
    title: String,
    icon: ImageVector,
    iconColor: Color,
    options: List<String>,
    selected: Int,
    last: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        SettingsRow(title, icon, iconColor, value = options.getOrNull(selected), last = last) { open = true }
        GlassMenu(
            expanded = open,
            onDismiss = { open = false },
            items = options.mapIndexed { i, label -> MenuItem(label, checked = i == selected, onClick = { onSelect(i) }) },
            alignment = Alignment.TopEnd,
            offsetY = 44.dp,
            width = 220.dp,
        )
    }
}

@Composable
fun SettingsToggleRow(
    title: String,
    icon: ImageVector,
    iconColor: Color,
    checked: Boolean,
    last: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    val colors = Ios.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsIconTile(icon, iconColor)
            Spacer(Modifier.width(14.dp))
            BasicText(title, style = IosType.body.copy(color = colors.label), modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            IosSwitch(checked, onChange)
        }
        if (!last) Hairline(60.dp)
    }
}

@Composable
fun IosSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = Ios.colors
    val t by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "switchKnob",
    )
    val off = if (colors.dark) Color(0x5C787880) else Color(0x29787880)
    val track by animateColorAsState(if (checked) colors.green else off, tween(200), label = "switchTrack")
    Box(
        Modifier
            .width(51.dp)
            .height(31.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(track)
            .pointerInput(checked) { detectTapGestures { onChange(!checked) } }
            .padding(2.dp),
    ) {
        Box(
            Modifier
                .offset(x = (20f * t).dp)
                .size(27.dp)
                .shadow(3.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

@Composable
fun IosSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = Ios.colors
    Row(
        Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(10.dp)).background(colors.fill).padding(2.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val pill = if (colors.dark) Color(0xFF636366) else Color.White
            val bg by animateColorAsState(if (on) pill else Color.Transparent, tween(160), label = "segment")
            Box(
                Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .pointerInput(i) { detectTapGestures { onSelect(i) } },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    label,
                    style = IosType.footnote.copy(
                        color = colors.label,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                )
            }
        }
    }
}

@Composable
fun IosSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val colors = Ios.colors
    val density = LocalDensity.current
    val latest = rememberUpdatedState(onChange)
    var width by remember { mutableIntStateOf(1) }
    val thumb = 28.dp
    val thumbPx = with(density) { thumb.toPx() }
    Box(
        modifier
            .height(32.dp)
            .onSizeChanged { width = max(1, it.width) }
            .pointerInput(Unit) {
                detectTapGestures { o -> latest.value((o.x / width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latest.value((change.position.x / width).coerceIn(0f, 1f))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(colors.fill))
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(colors.tint))
        Box(
            Modifier
                .offset { IntOffset(((width - thumbPx) * value.coerceIn(0f, 1f)).roundToInt(), 0) }
                .size(thumb)
                .shadow(4.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}
