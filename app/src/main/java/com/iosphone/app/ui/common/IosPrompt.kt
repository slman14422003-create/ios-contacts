package com.iosphone.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.iosphone.app.R
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import com.iosphone.app.ui.theme.autoDir
import java.text.DateFormatSymbols
import java.util.Calendar

object IosPrompt {
    sealed interface Spec
    class Text(val title: String, val initial: String, val allowEmpty: Boolean, val onDone: (String) -> Unit) : Spec
    class Choice(val title: String?, val items: List<String>, val onPick: (Int) -> Unit) : Spec
    class Multi(val title: String, val items: List<String>, val onDone: (BooleanArray) -> Unit) : Spec
    class Date(val year: Int, val month: Int, val day: Int, val onDone: (Int, Int, Int) -> Unit) : Spec

    var current by mutableStateOf<Spec?>(null)

    fun dismiss() {
        current = null
    }
}

@Composable
fun IosPromptHost() {
    val spec = IosPrompt.current ?: return
    DisposableEffect(spec) {
        ScreenBlur.count++
        onDispose { ScreenBlur.count-- }
    }
    val props = DialogProperties(usePlatformDefaultWidth = false)
    Dialog(onDismissRequest = { IosPrompt.dismiss() }, properties = props) {
        when (spec) {
            is IosPrompt.Text -> TextCard(spec)
            is IosPrompt.Choice -> ChoiceSheet(spec)
            is IosPrompt.Multi -> MultiCard(spec)
            is IosPrompt.Date -> DateCard(spec)
        }
    }
}

private val CardShape = RoundedCornerShape(26.dp)

@Composable
private fun Scrim(alignment: Alignment, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { IosPrompt.dismiss() } },
        contentAlignment = alignment,
    ) { content() }
}

@Composable
private fun ButtonBar(
    cancel: String,
    confirm: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
) {
    val colors = Ios.colors
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.separator))
    Row(Modifier.fillMaxWidth().height(52.dp)) {
        Box(
            Modifier.weight(1f).fillMaxSize().iosRow { IosPrompt.dismiss() },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(cancel, style = IosType.body.copy(color = colors.tint, fontSize = 17.sp))
        }
        Box(Modifier.width(0.5.dp).fillMaxSize().background(colors.separator))
        Box(
            Modifier.weight(1f).fillMaxSize().iosRow { if (confirmEnabled) onConfirm() },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                confirm,
                style = IosType.headline.copy(
                    color = if (confirmEnabled) colors.tint else colors.secondaryLabel,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
private fun TextCard(spec: IosPrompt.Text) {
    val colors = Ios.colors
    var value by remember { mutableStateOf(TextFieldValue(spec.initial, TextRange(spec.initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val commit = {
        val text = value.text.trim()
        if (text.isNotEmpty() || spec.allowEmpty) {
            IosPrompt.dismiss()
            spec.onDone(text)
        }
    }
    Scrim(Alignment.TopCenter) {
        Column(
            Modifier
                .padding(top = 140.dp)
                .width(300.dp)
                .menuSurface(CardShape)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    spec.title,
                    style = IosType.headline.copy(color = colors.label, textAlign = TextAlign.Center).autoDir(),
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .background(colors.fill, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        textStyle = IosType.body.copy(color = colors.label).autoDir(),
                        cursorBrush = SolidColor(colors.tint),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { commit() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
            }
            ButtonBar(
                cancel = stringResource(R.string.cancel),
                confirm = stringResource(R.string.done),
                confirmEnabled = spec.allowEmpty || value.text.isNotBlank(),
                onConfirm = commit,
            )
        }
    }
}

@Composable
private fun ChoiceSheet(spec: IosPrompt.Choice) {
    val colors = Ios.colors
    Scrim(Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .menuSurface(CardShape)
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                if (spec.title != null) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                        BasicText(
                            spec.title,
                            style = IosType.footnote.copy(
                                color = colors.secondaryLabel,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            ).autoDir(),
                        )
                    }
                }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    spec.items.forEachIndexed { index, item ->
                        if (index > 0 || spec.title != null) {
                            Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.separator))
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .iosRow {
                                    IosPrompt.dismiss()
                                    spec.onPick(index)
                                }
                                .padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                item,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = IosType.body.copy(color = colors.tint, fontSize = 20.sp, textAlign = TextAlign.Center).autoDir(),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .menuSurface(CardShape)
                    .iosRow { IosPrompt.dismiss() },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    stringResource(R.string.cancel),
                    style = IosType.headline.copy(color = colors.tint, fontSize = 20.sp),
                )
            }
        }
    }
}

@Composable
private fun MultiCard(spec: IosPrompt.Multi) {
    val colors = Ios.colors
    val checked = remember(spec) { mutableStateListOf<Boolean>().apply { repeat(spec.items.size) { add(false) } } }
    val any = checked.any { it }
    Scrim(Alignment.Center) {
        Column(
            Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .menuSurface(CardShape)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), contentAlignment = Alignment.Center) {
                BasicText(
                    spec.title,
                    style = IosType.headline.copy(color = colors.label, textAlign = TextAlign.Center).autoDir(),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                itemsIndexed(spec.items) { index, item ->
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.separator))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .iosRow { checked[index] = !checked[index] }
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            item,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = IosType.body.copy(color = colors.label).autoDir(),
                            modifier = Modifier.weight(1f),
                        )
                        if (checked[index]) {
                            Image(Icons.Filled.Check, contentDescription = null, colorFilter = ColorFilter.tint(colors.tint), modifier = Modifier.width(22.dp).height(22.dp))
                        }
                    }
                }
            }
            ButtonBar(
                cancel = stringResource(R.string.cancel),
                confirm = stringResource(R.string.done),
                confirmEnabled = any,
                onConfirm = {
                    val result = BooleanArray(checked.size) { checked[it] }
                    IosPrompt.dismiss()
                    spec.onDone(result)
                },
            )
        }
    }
}

private const val WheelRowDp = 40
private const val WheelRows = 5

@Composable
private fun Wheel(
    items: List<String>,
    index: Int,
    onIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Ios.colors
    val padded = remember(items) { listOf("", "") + items + listOf("", "") }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = index.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val fling = rememberSnapFlingBehavior(state)
    val rowPx = with(LocalDensity.current) { WheelRowDp.dp.toPx() }
    var centered by remember { mutableIntStateOf(index) }
    LaunchedEffect(state, items.size) {
        snapshotFlow {
            val first = state.firstVisibleItemIndex
            val bump = if (state.firstVisibleItemScrollOffset > rowPx / 2f) 1 else 0
            (first + bump).coerceIn(0, (items.size - 1).coerceAtLeast(0))
        }.collect { centered = it }
    }
    LaunchedEffect(state, items.size) {
        snapshotFlow { state.isScrollInProgress }.collect { moving ->
            if (!moving) onIndex(centered)
        }
    }
    LaunchedEffect(items.size) {
        val limit = (items.size - 1).coerceAtLeast(0)
        if (state.firstVisibleItemIndex > limit) state.scrollToItem(limit)
    }
    Box(modifier.height((WheelRowDp * WheelRows).dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(WheelRowDp.dp)
                .background(colors.fill, RoundedCornerShape(10.dp)),
        )
        LazyColumn(Modifier.fillMaxSize(), state = state, flingBehavior = fling) {
            itemsIndexed(padded) { i, label ->
                val selected = i - 2 == centered
                Box(Modifier.fillMaxWidth().height(WheelRowDp.dp), contentAlignment = Alignment.Center) {
                    BasicText(
                        label,
                        maxLines = 1,
                        style = IosType.body.copy(
                            color = if (selected) colors.label else colors.secondaryLabel,
                            fontSize = if (selected) 21.sp else 19.sp,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            }
        }
    }
}

private fun daysIn(year: Int, month: Int): Int {
    val cal = Calendar.getInstance()
    cal.clear()
    cal.set(year, month, 1)
    return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
}

@Composable
private fun DateCard(spec: IosPrompt.Date) {
    val colors = Ios.colors
    val thisYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val firstYear = 1900
    val years = remember { (firstYear..thisYear + 20).map { it.toString() } }
    val months = remember { DateFormatSymbols.getInstance().months.take(12).toList() }
    var year by remember { mutableIntStateOf(spec.year.coerceIn(firstYear, thisYear + 20)) }
    var month by remember { mutableIntStateOf(spec.month.coerceIn(0, 11)) }
    var day by remember { mutableIntStateOf(spec.day) }
    val count = daysIn(year, month)
    val days = remember(count) { (1..count).map { it.toString() } }
    val shownDay = day.coerceIn(1, count)
    Scrim(Alignment.Center) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .menuSurface(CardShape)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp)) {
                Wheel(days, shownDay - 1, { day = it + 1 }, Modifier.weight(0.7f))
                Wheel(months, month, { month = it }, Modifier.weight(1.5f))
                Wheel(years, year - firstYear, { year = it + firstYear }, Modifier.weight(1f))
            }
            ButtonBar(
                cancel = stringResource(R.string.cancel),
                confirm = stringResource(R.string.done),
                confirmEnabled = true,
                onConfirm = {
                    IosPrompt.dismiss()
                    spec.onDone(year, month, shownDay)
                },
            )
        }
    }
}
