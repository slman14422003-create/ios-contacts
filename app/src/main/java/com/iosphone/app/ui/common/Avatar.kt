package com.iosphone.app.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.iosphone.app.ui.theme.Ios
import com.iosuite.core.AvatarPhotoImage
import com.iosuite.core.rememberAvatarPhoto

fun initialsOf(name: String): String {
    val words = name.trim().split(' ').filter { it.isNotEmpty() }
    val letters = words.mapNotNull { w -> w.firstOrNull { it.isLetter() } }
    return when {
        letters.isEmpty() -> ""
        letters.size == 1 -> letters[0].uppercaseChar().toString()
        else -> "" + letters.first().uppercaseChar() + letters.last().uppercaseChar()
    }
}

/**
 * Contact avatar. The photo comes from the suite-wide loader (core/AvatarPhotos):
 *  - a photo that is cached is on screen in the first frame (no initials flash while scrolling back);
 *  - a photo that is still loading shows the best smaller version blurred, or just the plain gradient, and comes into
 *    focus when the sharp one arrives, so nothing is ever drawn twice;
 *  - initials / silhouette are only used when there is no photo at all or it cannot be read.
 */
@Composable
fun Avatar(name: String, photoUri: String?, size: Dp, modifier: Modifier = Modifier, shape: Shape = CircleShape) {
    val colors = Ios.colors
    val px = with(LocalDensity.current) { size.roundToPx() }
    val avatarBrush = remember(colors.avatarTop, colors.avatarBottom) {
        Brush.verticalGradient(listOf(colors.avatarTop, colors.avatarBottom))
    }
    val initials = remember(name) { initialsOf(name) }
    val photo = rememberAvatarPhoto(photoUri, px)
    val entry = photo.entry
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(avatarBrush),
        contentAlignment = Alignment.Center,
    ) {
        if (entry != null) {
            AvatarPhotoImage(entry, photoUri, px, Modifier.size(size))
        } else if (photoUri == null || photo.failed) {
            if (initials.isEmpty()) {
                Image(
                    Icons.Filled.Person,
                    null,
                    Modifier.size(size * 0.6f),
                    colorFilter = ColorFilter.tint(Color.White),
                )
            } else {
                BasicText(
                    initials,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = (size.value * 0.4f).sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
    }
}
