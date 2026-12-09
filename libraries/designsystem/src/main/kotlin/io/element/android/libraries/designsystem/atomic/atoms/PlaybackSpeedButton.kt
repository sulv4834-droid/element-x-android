/*
 * Copyright (c) 2025 Element Creations Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.designsystem.atomic.atoms

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.messageFromMeBackground

/**
 * The playback speed chip of a voice message.
 *
 * TEMA: at normal speed (1×) it almost disappears into the bubble, so it does not draw the eye; at any other speed it
 * becomes a solid chip with a soft orange glow that clearly shows the message plays faster or slower. The chip is a deeper shade of the bubble's
 * own color ([bubbleColor]), so it looks like part of the message whatever the bubble color is. Both states animate.
 */
@Composable
fun PlaybackSpeedButton(
    speed: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bubbleColor: Color? = null,
) {
    val speedText = when (speed) {
        0.5f -> "0.5×"
        1.0f -> "1×"
        1.5f -> "1.5×"
        2.0f -> "2×"
        else -> "$speed×"
    }
    val isActive = speed != 1.0f
    val chipColor = bubbleColor?.temaChipShade() ?: ElementTheme.colors.bgCanvasDefault
    val inactiveTextColor = if (bubbleColor != null) chipContentColor(bubbleColor).copy(alpha = 0.45f) else ElementTheme.colors.iconTertiary
    val activeTextColor = if (bubbleColor != null) chipContentColor(chipColor) else ElementTheme.colors.textPrimary
    val animationSpec = tween<Color>(durationMillis = 220)
    val background by animateColorAsState(
        targetValue = if (isActive) chipColor else chipColor.copy(alpha = 0f),
        animationSpec = animationSpec,
        label = "speed chip background",
    )
    val textColor by animateColorAsState(
        targetValue = if (isActive) activeTextColor else inactiveTextColor,
        animationSpec = animationSpec,
        label = "speed chip text",
    )
    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.08f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "speed chip scale",
    )
    val glow by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "speed chip glow",
    )
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            // TEMA: the same soft orange glow as a highlighted message, only while the speed is not 1×.
            .drawBehind {
                if (glow > 0f) {
                    val steps = 6
                    for (step in steps downTo 1) {
                        val spread = step * 1.5.dp.toPx()
                        drawRoundRect(
                            color = TemaSpeedGlow.copy(alpha = 0.09f * glow),
                            topLeft = Offset(-spread, -spread),
                            size = Size(size.width + spread * 2, size.height + spread * 2),
                            cornerRadius = CornerRadius(12.dp.toPx() + spread),
                        )
                    }
                }
            }
            .clip(shape)
            .background(color = background)
            .clickable(
                interactionSource = null,
                indication = ripple(focusRingShape = shape),
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = speedText,
            color = textColor,
            style = ElementTheme.typography.fontBodyXsMedium,
        )
    }
}

private val TemaSpeedGlow = Color(0xFFFFA555)

/** A deeper, a bit more saturated shade of the same hue: blue becomes darker blue, yellow becomes dark yellow. */
fun Color.temaChipShade(): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    hsv[1] = (hsv[1] * 1.15f + 0.05f).coerceAtMost(1f)
    hsv[2] = hsv[2] * 0.68f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** White on dark backgrounds, near-black on light ones. */
private fun chipContentColor(background: Color): Color =
    if (background.luminance() > 0.5f) Color(0xFF1B1B1F) else Color.White

@PreviewsDayNight
@Composable
internal fun PlaybackSpeedButtonPreview() = ElementPreview {
    Row(
        modifier = Modifier
            .background(ElementTheme.colors.messageFromMeBackground)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f).forEach { speed ->
            PlaybackSpeedButton(
                speed = speed,
                onClick = {},
                bubbleColor = ElementTheme.colors.messageFromMeBackground,
            )
        }
    }
}
