/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.features.messages.impl.timeline.model.event.TimelineItemEventContent
import io.element.android.features.messages.impl.timeline.model.event.TimelineItemTextBasedContent
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.matrix.api.tema.TemaExpiry
import io.element.android.libraries.matrix.api.tema.TemaReminder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Disappearing messages: the lifetime chosen for the open chat, or null when they are off.
 * The messages screen keeps it in sync with the stored setting of the room; the composer reads it when sending.
 */
object TemaDisappearing {
    val lifetimeSeconds = MutableStateFlow<Long?>(null)

    /** The chat's setting to carry invisibly in each sent message: (seconds, 0 = off; changedAtMillis). Null if never set. */
    val setting = MutableStateFlow<Pair<Long, Long>?>(null)
}

/** The time at which this message disappears, or null if it does not. */
fun TimelineItemEventContent.temaExpiresAt(): Long? {
    val document = (this as? TimelineItemTextBasedContent)?.htmlDocument ?: return null
    return document.selectFirst("span[${TemaExpiry.ATTRIBUTE}]")?.attr(TemaExpiry.ATTRIBUTE)?.toLongOrNull()
}

/** For a TEMA reminder ("Уведомление"): [TemaReminder.FOR_ALL] or [TemaReminder.ONLY_ME]; null for any other message. */
fun TimelineItemEventContent.temaReminder(): String? {
    val document = (this as? TimelineItemTextBasedContent)?.htmlDocument ?: return null
    return document.selectFirst("span[${TemaReminder.ATTRIBUTE}]")?.attr(TemaReminder.ATTRIBUTE)
}

/** The current time, updated every second while [active]. */
@Composable
fun rememberTemaNow(active: Boolean, intervalMillis: Long = 1_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active, intervalMillis) {
        while (active) {
            now = System.currentTimeMillis()
            delay(intervalMillis)
        }
    }
    return now
}

/** The lifetimes offered, in the order they are shown, with "off" first. */
private val pickerOptions: List<Long?> = listOf<Long?>(null) + TemaExpiry.LIFETIMES_SECONDS

/** Card of the "+" menu: Off · 5m · 15m · 1h · 3h · 24h. */
@Composable
fun TemaDisappearingPicker(
    selectedSeconds: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ElementTheme.colors.bgSubtleSecondary)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = CompoundIcons.Time(),
                contentDescription = null,
                tint = ElementTheme.colors.iconPrimary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    text = stringResource(R.string.screen_tema_vanish_title),
                    style = ElementTheme.typography.fontBodyLgRegular,
                    color = ElementTheme.colors.textPrimary,
                )
                Text(
                    text = stringResource(R.string.screen_tema_vanish_subtitle),
                    style = ElementTheme.typography.fontBodySmRegular,
                    color = ElementTheme.colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.size(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            pickerOptions.forEach { option ->
                val selected = option == selectedSeconds
                Text(
                    text = option?.let { TemaExpiry.shortLabel(it) } ?: stringResource(R.string.screen_tema_vanish_off),
                    style = ElementTheme.typography.fontBodySmMedium,
                    color = if (selected) Color.White else ElementTheme.colors.textPrimary,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) ElementTheme.colors.bgAccentRest else ElementTheme.colors.bgCanvasDefault)
                        .clickable { onSelect(option) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                )
            }
        }
    }
}

/** Thin bar above the composer while disappearing messages are on; tap it to turn them off. */
@Composable
fun TemaDisappearingBanner(
    seconds: Long?,
    onTurnOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (seconds == null) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onTurnOff)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = CompoundIcons.Time(),
            contentDescription = null,
            tint = ElementTheme.colors.iconAccentPrimary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.screen_tema_vanish_banner, TemaExpiry.longLabel(seconds)),
            style = ElementTheme.typography.fontBodySmMedium,
            color = ElementTheme.colors.textActionAccent,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = CompoundIcons.Close(),
            contentDescription = stringResource(R.string.screen_tema_vanish_off),
            tint = ElementTheme.colors.iconSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * Beside a disappearing message (left of my own, right of others'): a bright round dot and, under it,
 * how long is left — "45 с", "14 мин", "3 ч". Like the prototype, updated every second.
 */
@Composable
fun TemaVanishIndicator(
    expiresAt: Long,
    modifier: Modifier = Modifier,
) {
    val now = rememberTemaNow(active = true)
    val seconds = ((expiresAt - now + 999) / 1000).coerceAtLeast(0)
    val label = when {
        seconds < 60 -> "$seconds с"
        seconds < 3_600 -> "${(seconds + 59) / 60} мин"
        else -> "${(seconds + 3_599) / 3_600} ч"
    }
    Column(
        modifier = modifier.width(34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0x38FF3C6E))
                .padding(3.dp)
                .shadow(elevation = 4.dp, shape = CircleShape, ambientColor = Color(0x80FF3C6E), spotColor = Color(0x80FF3C6E))
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFFFF9A00), Color(0xFFFF2D78)))),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = ElementTheme.typography.fontBodyXsMedium,
            color = Color(0xFFFF6A5A),
            maxLines = 1,
        )
    }
}

/** The text of a chat-wide setting message, or null if this content is not one. */
fun TimelineItemEventContent.temaTimerNoticeText(): String? {
    val text = this as? TimelineItemTextBasedContent ?: return null
    if (text.htmlDocument?.selectFirst("span[${TemaExpiry.TIMER_ATTRIBUTE}]") != null) return text.plainText
    // Older setting messages, also when their marker did not survive: recognised by their text.
    val plain = text.plainText.trimStart()
    val isOldSetting = plain.startsWith("⏱ Исчезающие сообщения включены") ||
        plain.startsWith("⏱ Исчезающие сообщения выключены") ||
        plain.startsWith("⏱ Disappearing messages are on") ||
        plain.startsWith("⏱ Disappearing messages are off")
    return if (isOldSetting) text.plainText else null
}
