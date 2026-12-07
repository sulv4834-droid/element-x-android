/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.preferences.impl.callhistory

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.preferences.impl.R
import io.element.android.libraries.designsystem.components.list.ListItemContent
import io.element.android.libraries.designsystem.components.preferences.PreferencePage
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.HorizontalDivider
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.IconSource
import io.element.android.libraries.designsystem.theme.components.ListItem
import io.element.android.libraries.designsystem.theme.components.ListItemStyle
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.preferences.api.store.CallHistoryEntry

private val avatarColors = listOf(
    Color(0xFF5B7CFA),
    Color(0xFFF2994A),
    Color(0xFF2DBE8C),
    Color(0xFFE0607E),
    Color(0xFF8E6CF0),
    Color(0xFF20A4C9),
)

@Composable
fun CallHistoryView(
    entries: List<CallHistoryEntry>,
    onBackClick: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PreferencePage(
        title = stringResource(R.string.screen_tema_call_history_title),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        CallHistoryEntries(entries = entries, onClearClick = onClearClick)
    }
}

/**
 * The call history as a standalone scrollable list, for instance for a tab of the home screen.
 */
@Composable
fun CallHistoryList(
    entries: List<CallHistoryEntry>,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        CallHistoryEntries(entries = entries, onClearClick = onClearClick)
        Spacer(modifier = Modifier.height(96.dp))
    }
}

@Composable
private fun ColumnScope.CallHistoryEntries(
    entries: List<CallHistoryEntry>,
    onClearClick: () -> Unit,
) {
    if (entries.isEmpty()) {
        Text(
            text = stringResource(R.string.screen_tema_call_history_empty),
            style = ElementTheme.typography.fontBodyLgRegular,
            color = ElementTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 64.dp),
        )
    } else {
        entries.forEach { entry -> CallHistoryItem(entry) }
        HorizontalDivider()
        ListItem(
            content = { Text(stringResource(R.string.screen_tema_call_history_clear)) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Delete())),
            style = ListItemStyle.Destructive,
            onClick = onClearClick,
        )
    }
}

@Composable
private fun CallHistoryItem(entry: CallHistoryEntry) {
    val context = LocalContext.current
    val name = entry.roomName ?: entry.roomId
    val isMissedOrDeclined = entry.kind == CallHistoryEntry.Kind.Missed || entry.kind == CallHistoryEntry.Kind.Declined
    val kindText = stringResource(
        when (entry.kind) {
            CallHistoryEntry.Kind.Outgoing -> R.string.screen_tema_call_history_outgoing
            CallHistoryEntry.Kind.Answered -> R.string.screen_tema_call_history_incoming
            CallHistoryEntry.Kind.Declined -> R.string.screen_tema_call_history_declined
            CallHistoryEntry.Kind.Missed -> R.string.screen_tema_call_history_missed
        }
    )
    val typeText = stringResource(if (entry.isAudioOnly) R.string.screen_tema_call_history_audio else R.string.screen_tema_call_history_video)
    val duration = entry.durationSeconds?.let { " · " + DateUtils.formatElapsedTime(it) }.orEmpty()
    val time = DateUtils.formatDateTime(
        context,
        entry.startedAtMillis,
        DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
    )
    ListItem(
        leadingContent = ListItemContent.Custom {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(avatarColors[Math.floorMod(entry.roomId.hashCode(), avatarColors.size)]),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name.trimStart('@', '!', '#').take(1).uppercase(),
                    style = ElementTheme.typography.fontBodyLgMedium,
                    color = Color.White,
                )
            }
        },
        content = {
            Text(
                text = name,
                color = if (isMissedOrDeclined) ElementTheme.colors.textCriticalPrimary else ElementTheme.colors.textPrimary,
            )
        },
        supportingContent = { Text("$kindText · $typeText$duration\n$time") },
        trailingContent = ListItemContent.Custom {
            Icon(
                imageVector = when {
                    !entry.isAudioOnly -> CompoundIcons.VideoCallSolid()
                    entry.kind == CallHistoryEntry.Kind.Missed -> CompoundIcons.VoiceCallMissedSolid()
                    entry.kind == CallHistoryEntry.Kind.Declined -> CompoundIcons.VoiceCallDeclinedSolid()
                    entry.kind == CallHistoryEntry.Kind.Outgoing -> CompoundIcons.VoiceCallOutgoingSolid()
                    else -> CompoundIcons.VoiceCallSolid()
                },
                contentDescription = null,
                tint = if (isMissedOrDeclined) ElementTheme.colors.iconCriticalPrimary else ElementTheme.colors.iconAccentPrimary,
            )
        },
    )
}

@PreviewsDayNight
@Composable
internal fun CallHistoryViewPreview() = ElementPreview {
    val now = 1_765_000_000_000L
    CallHistoryView(
        entries = listOf(
            CallHistoryEntry("!a:server", "Темур", CallHistoryEntry.Kind.Outgoing, false, now, 161),
            CallHistoryEntry("!b:server", "Мама", CallHistoryEntry.Kind.Missed, true, now - 5_400_000),
            CallHistoryEntry("!c:server", "Аяна", CallHistoryEntry.Kind.Answered, true, now - 14_000_000, 725),
            CallHistoryEntry("!d:server", "Данияр", CallHistoryEntry.Kind.Declined, false, now - 90_000_000),
            CallHistoryEntry("!e:server", "Семья", CallHistoryEntry.Kind.Answered, false, now - 100_000_000, 1510),
        ),
        onBackClick = {},
        onClearClick = {},
    )
}
