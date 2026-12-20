/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.libraries.designsystem.components.dialogs.ListDialog
import io.element.android.libraries.designsystem.components.dialogs.ListOption
import io.element.android.libraries.designsystem.components.dialogs.SingleSelectionDialog
import io.element.android.libraries.designsystem.components.dialogs.TextFieldDialog
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.IconButton
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.preferences.api.store.PrivateNote
import io.element.android.libraries.preferences.api.store.QuickReply
import kotlinx.collections.immutable.toImmutableList
import java.util.Calendar

/**
 * TEMA additions to the message composer, provided by the messages node.
 */
data class TemaComposerExtras(
    val quickReplies: List<QuickReply> = emptyList(),
    val onScheduleClick: () -> Unit = {},
    val onNoteClick: () -> Unit = {},
    val onSendSticker: (String) -> Unit = {},
    val onHighlightsClick: () -> Unit = {},
    val hiddenModeEnabled: Boolean = false,
    val onHiddenModeChange: (Boolean) -> Unit = {},
    /** Lifetime of the messages sent in this chat, in seconds, or null when disappearing messages are off. */
    val disappearingSeconds: Long? = null,
    val onDisappearingChange: (Long?) -> Unit = {},
    val onCircleClick: () -> Unit = {},
    /** Pending scheduled reminders of this chat, shown in a thin strip under the header. */
    val reminders: List<io.element.android.libraries.preferences.api.store.ScheduledMessage> = emptyList(),
    val onCancelReminder: (String) -> Unit = {},
    val onEditReminder: (io.element.android.libraries.preferences.api.store.ScheduledMessage) -> Unit = {},
    val onQuickRepliesClick: () -> Unit = {},
    /** TEMA tasks: only in a 1:1 chat. */
    val isDm: Boolean = false,
    val onTaskClick: () -> Unit = {},
    /** The pinned, open tasks of this chat, nearest first. */
    val tasks: List<io.element.android.libraries.matrix.api.tema.TemaTask> = emptyList(),
    val myUserId: String = "",
    val taskOtherName: String? = null,
    val onOpenTask: (io.element.android.libraries.matrix.api.tema.TemaTask) -> Unit = {},
    val onUnpinTask: (io.element.android.libraries.matrix.api.tema.TemaTask) -> Unit = {},
    /** TEMA appeals: the kind and status strip of an appeal to the makers of TEMA. */
    val appealStrip: (@androidx.compose.runtime.Composable () -> Unit)? = null,
)

val LocalTemaComposerExtras = staticCompositionLocalOf { TemaComposerExtras() }

val TEMA_STICKERS = listOf(
    "😀", "😂", "🥲", "😍", "😎", "🤔", "😴", "😡", "🥳", "👍", "👎", "🙏",
    "👏", "💪", "🔥", "❤️", "💔", "🎉", "😱", "🤝", "🐱", "🍕", "☕", "🚀",
)

private data class ScheduleOption(val onlyMe: Boolean, val atMillis: () -> Long, val labelRes: Int)

private fun tomorrowAt(hour: Int): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
}.timeInMillis

private val scheduleOptions = listOf(
    ScheduleOption(false, { System.currentTimeMillis() + 10 * 60_000L }, R.string.screen_tema_schedule_send_10min),
    ScheduleOption(false, { System.currentTimeMillis() + 60 * 60_000L }, R.string.screen_tema_schedule_send_1h),
    ScheduleOption(false, { tomorrowAt(9) }, R.string.screen_tema_schedule_send_tomorrow),
    ScheduleOption(true, { System.currentTimeMillis() + 60_000L }, R.string.screen_tema_schedule_remind_1min),
    ScheduleOption(true, { System.currentTimeMillis() + 60 * 60_000L }, R.string.screen_tema_schedule_remind_1h),
    ScheduleOption(true, { tomorrowAt(9) }, R.string.screen_tema_schedule_remind_tomorrow),
)

/**
 * First asks for the text, then for when and to whom.
 */
@Composable
fun ScheduleMessageDialogs(
    onSchedule: (text: String, atMillis: Long, onlyMe: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf<String?>(null) }
    val currentText = text
    if (currentText == null) {
        TextFieldDialog(
            title = stringResource(R.string.screen_tema_schedule_title),
            content = stringResource(R.string.screen_tema_schedule_text_hint),
            value = "",
            placeholder = null,
            minLines = 3,
            validation = { !it.isNullOrBlank() },
            onSubmit = { text = it.trim() },
            onDismissRequest = onDismiss,
        )
    } else {
        val labels = scheduleOptions.map { stringResource(it.labelRes) }
        SingleSelectionDialog(
            title = stringResource(R.string.screen_tema_schedule_when),
            options = labels.map { ListOption(title = it) }.toImmutableList(),
            initialSelection = 0,
            onSelectOption = { index ->
                val option = scheduleOptions[index]
                onSchedule(currentText, option.atMillis(), option.onlyMe)
            },
            onDismissRequest = onDismiss,
        )
    }
}

@Composable
fun PrivateNotesDialog(
    notes: List<PrivateNote>,
    onAddNote: (String) -> Unit,
    onDeleteNote: (PrivateNote) -> Unit,
    onDismiss: () -> Unit,
) {
    var showAdd by remember { mutableStateOf(notes.isEmpty()) }
    val context = LocalContext.current
    if (showAdd) {
        TextFieldDialog(
            title = stringResource(R.string.screen_tema_notes_add),
            content = stringResource(R.string.screen_tema_notes_hint),
            value = "",
            placeholder = null,
            minLines = 3,
            validation = { !it.isNullOrBlank() },
            onSubmit = {
                onAddNote(it.trim())
                showAdd = false
            },
            onDismissRequest = { if (notes.isEmpty()) onDismiss() else showAdd = false },
        )
    } else {
        ListDialog(
            title = stringResource(R.string.screen_tema_notes_title),
            subtitle = stringResource(R.string.screen_tema_notes_hint),
            submitText = stringResource(R.string.screen_tema_notes_add),
            onSubmit = { showAdd = true },
            onDismissRequest = onDismiss,
        ) {
            notes.forEach { note ->
                item(key = note.id) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = note.text + "\n" + DateUtils.formatDateTime(
                                context,
                                note.createdAtMillis,
                                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                            ),
                            style = ElementTheme.typography.fontBodyMdRegular,
                            color = ElementTheme.colors.textPrimary,
                            modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = { onDeleteNote(note) }) {
                            Icon(imageVector = CompoundIcons.Delete(), contentDescription = stringResource(R.string.screen_tema_notes_delete))
                        }
                    }
                }
            }
        }
    }
}
