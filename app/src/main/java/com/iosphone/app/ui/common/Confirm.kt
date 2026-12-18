package com.iosphone.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType

/** iOS action sheet: a destructive action and a separate Cancel card. */
@Composable
fun ConfirmSheet(
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmColor: androidx.compose.ui.graphics.Color? = null,
) {
    val colors = Ios.colors
    DisposableEffect(Unit) {
        ScreenBlur.count++
        onDispose { ScreenBlur.count-- }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .menuSurface(RoundedCornerShape(22.dp))
                        .pointerInput(Unit) { detectTapGestures { } },
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BasicText(
                            title,
                            style = IosType.footnote.copy(
                                color = colors.secondaryLabel,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            ),
                        )
                        Spacer(Modifier.height(4.dp))
                        BasicText(
                            message,
                            style = IosType.footnote.copy(color = colors.secondaryLabel, textAlign = TextAlign.Center),
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.separator))
                    Box(
                        Modifier.fillMaxWidth().height(58.dp).iosRow(onConfirm),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(confirmLabel, style = IosType.body.copy(color = confirmColor ?: colors.red, fontSize = 20.sp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .menuSurface(RoundedCornerShape(22.dp))
                        .iosRow(onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        cancelLabel,
                        style = IosType.headline.copy(color = colors.tint, fontSize = 20.sp),
                    )
                }
            }
        }
    }
}
