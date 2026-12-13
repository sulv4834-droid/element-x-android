/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.features.messages.impl.R
import io.element.android.libraries.designsystem.theme.components.Button
import io.element.android.libraries.designsystem.theme.components.ModalBottomSheet
import io.element.android.libraries.designsystem.theme.components.Text
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * TEMA "Добавить уведомление", like the prototype: rich text (Ж / К / З on selected text), when to send
 * (date and time, or a quick chip) and who sees it (only me / everyone in the chat).
 * [onAdd] gets the plain text, the HTML text, the time and whether it is only for me.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemaReminderSheet(
    onAdd: (plain: String, html: String, atMillis: Long, onlyMe: Boolean) -> Unit,
    onDismiss: () -> Unit,
    editing: io.element.android.libraries.preferences.api.store.ScheduledMessage? = null,
) {
    val context = LocalContext.current
    var value by remember {
        mutableStateOf(TextFieldValue(editing?.let { TemaMarkup.fromHtml(it.reminderHtml) ?: it.text }.orEmpty()))
    }
    var atMillis by remember { mutableLongStateOf(editing?.atMillis ?: (System.currentTimeMillis() + 86_400_000L)) }
    var onlyMe by remember { mutableStateOf(editing?.onlyMe ?: true) }
    val emptyText = stringResource(R.string.screen_tema_reminder_empty)
    val pastText = stringResource(R.string.screen_tema_reminder_past)

    // Opens fully expanded, so the keyboard never covers the text field (no half-open state to pull up by hand).
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, scrollable = false, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
        ) {
            Text(
                text = stringResource(if (editing != null) R.string.screen_tema_reminder_edit_title else R.string.screen_tema_reminder_title),
                style = ElementTheme.typography.fontHeadingSmMedium,
                color = ElementTheme.colors.textPrimary,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            // The formatting bar appears while some text is selected.
            if (!value.selection.collapsed) {
                Row(
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElementTheme.colors.bgSubtleSecondary),
                ) {
                    FormatButton("Ж", SpanStyle(fontWeight = FontWeight.Bold)) { value = value.wrapSelection(BOLD) }
                    FormatButton("К", SpanStyle(fontStyle = FontStyle.Italic)) { value = value.wrapSelection(ITALIC) }
                    FormatButton("З", SpanStyle(textDecoration = TextDecoration.LineThrough)) { value = value.wrapSelection(STRIKE) }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElementTheme.colors.bgSubtleSecondary)
                    .padding(12.dp),
            ) {
                if (value.text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.screen_tema_reminder_text_hint),
                        style = ElementTheme.typography.fontBodyLgRegular,
                        color = ElementTheme.colors.textSecondary,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = { value = it },
                    textStyle = ElementTheme.typography.fontBodyLgRegular.copy(color = ElementTheme.colors.textPrimary),
                    cursorBrush = SolidColor(ElementTheme.colors.textPrimary),
                    visualTransformation = TemaMarkupTransformation(ElementTheme.colors.textSecondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp, max = 156.dp),
                )
            }
            Hint(stringResource(R.string.screen_tema_reminder_format_hint))

            Caption(stringResource(R.string.screen_tema_reminder_when))
            Text(
                text = SimpleDateFormat("d MMMM yyyy, HH:mm", Locale.getDefault()).format(atMillis),
                style = ElementTheme.typography.fontBodyLgRegular,
                color = ElementTheme.colors.textPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElementTheme.colors.bgSubtleSecondary)
                    .clickable {
                        val cal = Calendar.getInstance().apply { timeInMillis = atMillis }
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                cal.set(y, m, d)
                                TimePickerDialog(
                                    context,
                                    { _, h, min ->
                                        cal.set(Calendar.HOUR_OF_DAY, h)
                                        cal.set(Calendar.MINUTE, min)
                                        cal.set(Calendar.SECOND, 0)
                                        atMillis = cal.timeInMillis
                                    },
                                    cal.get(Calendar.HOUR_OF_DAY),
                                    cal.get(Calendar.MINUTE),
                                    true,
                                ).show()
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH),
                        ).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            )
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Chip(stringResource(R.string.screen_tema_reminder_in_1min)) { atMillis = System.currentTimeMillis() + 60_000L }
                Chip(stringResource(R.string.screen_tema_reminder_in_1h)) { atMillis = System.currentTimeMillis() + 3_600_000L }
                Chip(stringResource(R.string.screen_tema_reminder_in_1d)) { atMillis = System.currentTimeMillis() + 86_400_000L }
            }

            Caption(stringResource(R.string.screen_tema_reminder_who))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElementTheme.colors.bgSubtleSecondary)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Segment(stringResource(R.string.screen_tema_reminder_only_me), selected = onlyMe, modifier = Modifier.weight(1f)) { onlyMe = true }
                Segment(stringResource(R.string.screen_tema_reminder_everyone), selected = !onlyMe, modifier = Modifier.weight(1f)) { onlyMe = false }
            }
            Spacer(Modifier.size(8.dp))
            Hint(
                stringResource(
                    if (onlyMe) R.string.screen_tema_reminder_only_me_hint else R.string.screen_tema_reminder_everyone_hint
                )
            )
            Button(
                text = stringResource(if (editing != null) R.string.screen_tema_reminder_save else R.string.screen_tema_reminder_add),
                onClick = {
                    val plain = TemaMarkup.toPlain(value.text).trim()
                    when {
                        plain.isEmpty() -> Toast.makeText(context, emptyText, Toast.LENGTH_SHORT).show()
                        atMillis <= System.currentTimeMillis() -> Toast.makeText(context, pastText, Toast.LENGTH_SHORT).show()
                        else -> onAdd(plain, TemaMarkup.toHtml(value.text.trim()), atMillis, onlyMe)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text = text,
        style = ElementTheme.typography.fontBodySmMedium,
        color = ElementTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = ElementTheme.typography.fontBodySmRegular,
        color = ElementTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
    )
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = ElementTheme.typography.fontBodyMdMedium,
        color = ElementTheme.colors.textPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(ElementTheme.colors.bgSubtleSecondary)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun Segment(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text = text,
        style = if (selected) ElementTheme.typography.fontBodyLgMedium else ElementTheme.typography.fontBodyLgRegular,
        color = if (selected) androidx.compose.ui.graphics.Color.White else ElementTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) ElementTheme.colors.bgAccentRest else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
    )
}

@Composable
private fun FormatButton(label: String, style: SpanStyle, onClick: () -> Unit) {
    Text(
        text = AnnotatedString(label, spanStyle = style),
        style = ElementTheme.typography.fontBodyLgRegular,
        color = ElementTheme.colors.textPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

private const val BOLD = "**"
private const val ITALIC = "__"
private const val STRIKE = "~~"

private fun TextFieldValue.wrapSelection(marker: String): TextFieldValue {
    val start = selection.min
    val end = selection.max
    if (start == end) return this
    val newText = text.substring(0, start) + marker + text.substring(start, end) + marker + text.substring(end)
    return copy(text = newText, selection = TextRange(end + 2 * marker.length))
}

/** The light markup of the reminder field: **bold**, __italic__, ~~strikethrough~~. */
object TemaMarkup {
    private val bold = Regex("""\*\*(.+?)\*\*""", RegexOption.DOT_MATCHES_ALL)
    private val italic = Regex("""__(.+?)__""", RegexOption.DOT_MATCHES_ALL)
    private val strike = Regex("""~~(.+?)~~""", RegexOption.DOT_MATCHES_ALL)

    /** The field markup of a reminder's HTML (b / i / del / br), or null. */
    fun fromHtml(html: String?): String? {
        if (html == null) return null
        return html
            .replace(Regex("""<span[^>]*>\s*</span>"""), "")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</?(b|strong)>"), "**")
            .replace(Regex("(?i)</?(i|em)>"), "__")
            .replace(Regex("(?i)</?(del|s|strike)>"), "~~")
            .replace(Regex("<[^>]+>"), "")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")
    }

    fun toPlain(text: String): String = text.replace(bold, "$1").replace(italic, "$1").replace(strike, "$1")

    fun toHtml(text: String): String {
        val escaped = buildString {
            for (c in text) {
                when (c) {
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '&' -> append("&amp;")
                    '"' -> append("&quot;")
                    else -> append(c)
                }
            }
        }
        return escaped
            .replace(bold, "<b>$1</b>")
            .replace(italic, "<i>$1</i>")
            .replace(strike, "<del>$1</del>")
            .replace("\n", "<br>")
    }

    internal fun ranges(text: String): List<Triple<IntRange, Int, SpanStyle>> = buildList {
        bold.findAll(text).forEach { add(Triple(it.range, 2, SpanStyle(fontWeight = FontWeight.Bold))) }
        italic.findAll(text).forEach { add(Triple(it.range, 2, SpanStyle(fontStyle = FontStyle.Italic))) }
        strike.findAll(text).forEach { add(Triple(it.range, 2, SpanStyle(textDecoration = TextDecoration.LineThrough))) }
    }
}

/** Shows the marked text bold / italic / struck through, and the markers themselves small and faint. */
private class TemaMarkupTransformation(private val markerColor: androidx.compose.ui.graphics.Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = buildAnnotatedString {
            append(raw)
            TemaMarkup.ranges(raw).forEach { (range, markerLength, style) ->
                addStyle(style, range.first + markerLength, range.last + 1 - markerLength)
                addStyle(SpanStyle(color = markerColor.copy(alpha = 0.5f)), range.first, range.first + markerLength)
                addStyle(SpanStyle(color = markerColor.copy(alpha = 0.5f)), range.last + 1 - markerLength, range.last + 1)
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

private val ReminderOrange = androidx.compose.ui.graphics.Color(0xFFFFB547)

/**
 * Thin strip under the chat header, like the prototype: the nearest pending reminder (time, text, an eye when only I see it,
 * ✕ to cancel). With several, a "+N ⌄" button opens the list of all of them, nearest first.
 */
@Composable
fun TemaReminderStrip(
    reminders: List<io.element.android.libraries.preferences.api.store.ScheduledMessage>,
    onCancel: (String) -> Unit,
    onEdit: (io.element.android.libraries.preferences.api.store.ScheduledMessage) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (reminders.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val shown = if (expanded && reminders.size > 1) reminders else reminders.take(1)
    val format = remember { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()) }
    Column(modifier = modifier.fillMaxWidth()) {
        shown.forEachIndexed { index, reminder ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Color(0x1FFFA028))
                    // A tap on the reminder opens it for editing.
                    .clickable { onEdit(reminder) }
                    .padding(start = 12.dp, end = 4.dp, top = 1.dp, bottom = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                io.element.android.libraries.designsystem.theme.components.Icon(
                    imageVector = io.element.android.compound.tokens.generated.CompoundIcons.Notifications(),
                    contentDescription = null,
                    tint = ReminderOrange,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = format.format(reminder.atMillis),
                    style = ElementTheme.typography.fontBodySmMedium.copy(fontWeight = FontWeight.Bold),
                    color = ReminderOrange,
                    maxLines = 1,
                )
                Text(
                    text = reminder.text,
                    style = ElementTheme.typography.fontBodySmRegular,
                    color = ElementTheme.colors.textPrimary.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (reminder.onlyMe) {
                    io.element.android.libraries.designsystem.theme.components.Icon(
                        imageVector = io.element.android.compound.tokens.generated.CompoundIcons.VisibilityOff(),
                        contentDescription = stringResource(R.string.screen_tema_reminder_label_me),
                        tint = ReminderOrange,
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (index == 0 && reminders.size > 1) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(androidx.compose.ui.graphics.Color(0x2EFFA028))
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "+${reminders.size - 1}",
                            style = ElementTheme.typography.fontBodyXsMedium.copy(fontWeight = FontWeight.Bold),
                            color = ReminderOrange,
                        )
                        io.element.android.libraries.designsystem.theme.components.Icon(
                            imageVector = if (expanded) {
                                io.element.android.compound.tokens.generated.CompoundIcons.ChevronUp()
                            } else {
                                io.element.android.compound.tokens.generated.CompoundIcons.ChevronDown()
                            },
                            contentDescription = null,
                            tint = ReminderOrange,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onCancel(reminder.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    io.element.android.libraries.designsystem.theme.components.Icon(
                        imageVector = io.element.android.compound.tokens.generated.CompoundIcons.Close(),
                        contentDescription = stringResource(R.string.screen_tema_reminder_cancel),
                        tint = ElementTheme.colors.iconSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(androidx.compose.ui.graphics.Color(0x2EFFA028))
            )
        }
    }
}
