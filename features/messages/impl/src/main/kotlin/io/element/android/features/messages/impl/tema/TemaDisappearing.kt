/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.unit.sp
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
    return TemaExpiry.expiresAt(document.html())
}

/** For a TEMA reminder ("Уведомление"): [TemaReminder.FOR_ALL] or [TemaReminder.ONLY_ME]; null for any other message. */
fun TimelineItemEventContent.temaReminder(): String? {
    val document = (this as? TimelineItemTextBasedContent)?.htmlDocument ?: return null
    return TemaReminder.kind(document.html())
}

/** True for a «ВЫПОЛНИТЕ ЗАДАЧУ:» message: only the person the task is for sees it, not the one whose phone sent it. */
fun TimelineItemEventContent.temaIsTaskNote(): Boolean {
    val document = (this as? TimelineItemTextBasedContent)?.htmlDocument ?: return false
    return TemaExpiry.readMark(document.html(), io.element.android.libraries.matrix.api.tema.TemaTasks.NOTE_MARK) != null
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

/** Thin bar above the composer while disappearing messages are on; its cross turns them off. */
@Composable
fun TemaDisappearingBanner(
    seconds: Long?,
    onTurnOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (seconds == null) return
    val yellow = temaYellow()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0x24FFA028))
            .padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = CompoundIcons.Time(),
            contentDescription = null,
            tint = yellow,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.screen_tema_vanish_banner, TemaExpiry.longLabel(seconds)),
            style = ElementTheme.typography.fontBodySmMedium,
            color = yellow,
            modifier = Modifier.weight(1f),
        )
        // Only the cross turns disappearing messages off; the rest of the bar is a hint.
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onTurnOff),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = CompoundIcons.Close(),
                contentDescription = stringResource(R.string.screen_tema_vanish_off),
                tint = yellow,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** The TEMA yellow of the hidden / disappearing bars: brighter on dark themes, deeper on light ones to stay readable. */
@Composable
fun temaYellow(): Color = if (ElementTheme.isLightTheme) Color(0xFFC27400) else Color(0xFFFFB547)

/** Bar above the composer while hidden-message mode is on, with a "Выключить" button. */
@Composable
fun TemaHiddenModeBar(
    enabled: Boolean,
    onTurnOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    val yellow = temaYellow()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0x24FFA028))
            .padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = CompoundIcons.VisibilityOff(),
            contentDescription = null,
            tint = yellow,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.screen_tema_hidden_bar),
            style = ElementTheme.typography.fontBodySmMedium,
            color = yellow,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.screen_tema_hidden_bar_off),
            style = ElementTheme.typography.fontBodySmMedium,
            color = yellow,
            modifier = Modifier
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                .border(1.dp, yellow.copy(alpha = 0.7f), androidx.compose.foundation.shape.RoundedCornerShape(50))
                .clickable(onClick = onTurnOff)
                .padding(horizontal = 11.dp, vertical = 5.dp),
        )
    }
}

/** For a forwarded message: the name of its first author, or null. */
fun TimelineItemEventContent.temaForwardedFrom(): String? {
    val document = (this as? TimelineItemTextBasedContent)?.htmlDocument ?: return null
    return TemaExpiry.readMark(document.html(), "fwd")
}

/** True for a message sent in hidden-message mode: only its sender sees it. */
fun TimelineItemEventContent.temaIsHiddenMessage(): Boolean {
    val document = (this as? TimelineItemTextBasedContent)?.htmlDocument ?: return false
    return TemaExpiry.readMark(document.html(), TemaExpiry.HIDDEN_MARK) != null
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
        modifier = modifier.widthIn(min = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(13.dp)
                .clip(CircleShape)
                .background(Color(0x33FF3C6E))
                .padding(2.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFFFF9A00), Color(0xFFFF2D78)))),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = ElementTheme.typography.fontBodyXsMedium.copy(fontSize = 9.sp),
            color = Color(0xFFFF6A5A),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The text of a chat-wide setting message, or null if this content is not one. */
fun TimelineItemEventContent.temaTimerNoticeText(): String? {
    val text = this as? TimelineItemTextBasedContent ?: return null
    if (TemaExpiry.timerSetting(text.htmlDocument?.html()) != null) return text.plainText
    // Older setting messages, also when their marker did not survive: recognised by their text.
    val plain = text.plainText.trimStart()
    val isOldSetting = plain.startsWith("⏱ Исчезающие сообщения включены") ||
        plain.startsWith("⏱ Исчезающие сообщения выключены") ||
        plain.startsWith("⏱ Disappearing messages are on") ||
        plain.startsWith("⏱ Disappearing messages are off")
    return if (isOldSetting) text.plainText else null
}
