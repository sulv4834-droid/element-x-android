/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.ui.tema

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.libraries.designsystem.theme.components.Button
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.ModalBottomSheet
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.tema.TemaTask
import io.element.android.libraries.matrix.api.tema.TemaTasks
import io.element.android.libraries.matrix.ui.R
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val TaskGreen = Color(0xFF3DD68C)
private val TaskRed = Color(0xFFE5484D)
private val TaskBlue = Color(0xFF7CA7FF)
private val FireOrange = Color(0xFFFF6B35)

/** What the task sheet gives back when «Создать» / «Сохранить» is pressed. */
data class TemaTaskDraft(
    val title: String,
    val descHtml: String,
    val date: String?,
    val time: String?,
    val remindMinutes: Int?,
    val hot: Boolean,
)

private val dayFormat get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

private fun today(): String = dayFormat.format(System.currentTimeMillis())

/** "Сегодня", "Завтра", "Вчера" or "19 дек." */
@Composable
private fun dayShort(date: String?): String {
    if (date == null) return stringResource(R.string.screen_tema_task_no_date)
    val parsed = runCatching { dayFormat.parse(date) }.getOrNull() ?: return date
    val todayStart = dayFormat.parse(today())?.time ?: 0L
    return when (((parsed.time - todayStart) / 86_400_000.0).let { Math.round(it) }) {
        0L -> stringResource(R.string.screen_tema_task_today)
        1L -> stringResource(R.string.screen_tema_task_tomorrow)
        -1L -> stringResource(R.string.screen_tema_task_yesterday)
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(parsed)
    }
}

/** "сб, 19 декабря" */
private fun dayHeader(date: String): String {
    val parsed = runCatching { dayFormat.parse(date) }.getOrNull() ?: return date
    return SimpleDateFormat("EE, d MMMM", Locale.getDefault()).format(parsed)
}

/**
 * The task sheet, like Temur's planner: «Новая задача» / «Задача», 🔥 for urgent, the title, the description
 * (Ж / К / З behind «A»), then the date, the time, 🔔 when to remind, and «Создать» / «Сохранить».
 * An existing task also has its tick and, in a chat, «Открепить от чата» / «Закрепить в чате».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemaTaskSheet(
    task: TemaTask?,
    subtitle: String,
    onSave: (TemaTaskDraft) -> Unit,
    onDoneChange: (Boolean) -> Unit,
    onPinChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(task?.title.orEmpty()) }
    var desc by remember { mutableStateOf(TextFieldValue(TaskMarkup.fromHtml(task?.descHtml))) }
    var date by remember { mutableStateOf(if (task == null) today() else task.date) }
    var time by remember { mutableStateOf(task?.time) }
    var remind by remember { mutableStateOf(task?.remindMinutes) }
    var hot by remember { mutableStateOf(task?.hot ?: false) }
    var showFormat by remember { mutableStateOf(false) }
    var showRemind by remember { mutableStateOf(false) }
    val emptyText = stringResource(R.string.screen_tema_task_empty)
    val pastText = stringResource(R.string.screen_tema_task_past)
    val needTimeText = stringResource(R.string.screen_tema_task_need_time)

    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, scrollable = false, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(if (task == null) R.string.screen_tema_task_new else R.string.screen_tema_task_title),
                    style = ElementTheme.typography.fontBodyLgMedium,
                    color = ElementTheme.colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (hot) FireOrange.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { hot = !hot },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "🔥",
                        style = ElementTheme.typography.fontBodyLgRegular.copy(fontSize = 20.sp),
                        color = if (hot) Color.Unspecified else ElementTheme.colors.textSecondary.copy(alpha = 0.4f),
                    )
                }
            }
            Text(
                text = subtitle,
                style = ElementTheme.typography.fontBodySmRegular,
                color = ElementTheme.colors.textSecondary,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (task != null) {
                    TaskCheck(checked = task.done, hot = task.hot, onClick = { onDoneChange(!task.done) })
                    Spacer(Modifier.width(10.dp))
                }
                Box(modifier = Modifier.weight(1f)) {
                    if (title.isEmpty()) {
                        Text(
                            text = stringResource(R.string.screen_tema_task_name_hint),
                            style = ElementTheme.typography.fontHeadingMdBold,
                            color = ElementTheme.colors.textSecondary,
                        )
                    }
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it.replace("\n", " ") },
                        textStyle = ElementTheme.typography.fontHeadingMdBold.copy(color = ElementTheme.colors.textPrimary),
                        cursorBrush = SolidColor(ElementTheme.colors.textPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (showFormat) {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FormatChip("Ж", FontWeight.Bold, null, null) { desc = desc.wrap("**") }
                    FormatChip("К", null, FontStyle.Italic, null) { desc = desc.wrap("__") }
                    FormatChip("З", null, null, TextDecoration.LineThrough) { desc = desc.wrap("~~") }
                }
            }
            Box(modifier = Modifier.padding(top = 10.dp)) {
                if (desc.text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.screen_tema_task_desc_hint),
                        style = ElementTheme.typography.fontBodyLgRegular,
                        color = ElementTheme.colors.textSecondary,
                    )
                }
                BasicTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    textStyle = ElementTheme.typography.fontBodyLgRegular.copy(color = ElementTheme.colors.textPrimary),
                    cursorBrush = SolidColor(ElementTheme.colors.textPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp, max = 160.dp),
                )
            }
            // Date · time · 🔔 · A
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolButton(
                    icon = { Icon(CompoundIcons.Calendar(), null, tint = ElementTheme.colors.iconPrimary, modifier = Modifier.size(20.dp)) },
                    label = dayShort(date),
                    onClear = if (date != null) {
                        {
                            date = null
                            time = null
                            remind = null
                        }
                    } else {
                        null
                    },
                ) {
                    val cal = Calendar.getInstance()
                    date?.let { d -> dayFormat.parse(d)?.let { cal.time = it } }
                    DatePickerDialog(
                        context,
                        { _, y, m, d -> date = "%04d-%02d-%02d".format(y, m + 1, d) },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH),
                    ).show()
                }
                ToolButton(
                    icon = { Icon(CompoundIcons.Time(), null, tint = ElementTheme.colors.iconPrimary, modifier = Modifier.size(20.dp)) },
                    label = time ?: stringResource(R.string.screen_tema_task_time),
                    onClear = if (time != null) {
                        {
                            time = null
                            remind = null
                        }
                    } else {
                        null
                    },
                ) {
                    val parts = time?.split(":")
                    TimePickerDialog(
                        context,
                        { _, h, min ->
                            // A time with no reminder chosen yet: «ВЫПОЛНИТЕ ЗАДАЧУ:» comes on time, unless 🔔 says otherwise.
                            if (time == null && remind == null) remind = 0
                            time = "%02d:%02d".format(h, min)
                            if (date == null) date = today()
                        },
                        parts?.getOrNull(0)?.toIntOrNull() ?: 12,
                        parts?.getOrNull(1)?.toIntOrNull() ?: 0,
                        true,
                    ).show()
                }
                ToolButton(
                    icon = {
                        Icon(
                            CompoundIcons.Notifications(),
                            null,
                            tint = if (remind != null) ElementTheme.colors.iconAccentPrimary else ElementTheme.colors.iconSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    label = remind?.let { remindLabel(it) },
                    onClear = null,
                    dimmed = time == null,
                ) {
                    if (time == null) {
                        Toast.makeText(context, needTimeText, Toast.LENGTH_SHORT).show()
                    } else {
                        showRemind = !showRemind
                    }
                }
                ToolButton(
                    icon = {
                        Text(
                            text = "A",
                            style = ElementTheme.typography.fontBodyLgMedium.copy(textDecoration = TextDecoration.Underline),
                            color = if (showFormat) ElementTheme.colors.textActionAccent else ElementTheme.colors.textPrimary,
                        )
                    },
                    label = null,
                    onClear = null,
                ) { showFormat = !showFormat }
            }
            if (showRemind) {
                Text(
                    text = stringResource(R.string.screen_tema_task_remind_hint),
                    style = ElementTheme.typography.fontBodySmRegular,
                    color = ElementTheme.colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf<Int?>(null, 0, 15, 60, 1440).forEach { option ->
                        val label = option?.let { remindLabel(it) } ?: stringResource(R.string.screen_tema_task_remind_none)
                        Pill(text = label, selected = remind == option) {
                            remind = option
                            showRemind = false
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(1.dp)
                    .background(ElementTheme.colors.borderInteractiveSecondary.copy(alpha = 0.4f))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (task?.roomId != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPinChange(!task.pinned) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(CompoundIcons.Pin(), null, tint = ElementTheme.colors.iconSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (task.pinned) R.string.screen_tema_task_unpin else R.string.screen_tema_task_pin),
                            style = ElementTheme.typography.fontBodyMdRegular,
                            color = ElementTheme.colors.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    text = stringResource(if (task == null) R.string.screen_tema_task_create else R.string.screen_tema_task_save),
                    enabled = title.isNotBlank(),
                    onClick = {
                        val due = date?.let { d -> runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse("$d ${time ?: "23:59"}")?.time }.getOrNull() }
                        when {
                            title.isBlank() -> Toast.makeText(context, emptyText, Toast.LENGTH_SHORT).show()
                            task == null && time != null && due != null && due < System.currentTimeMillis() ->
                                Toast.makeText(context, pastText, Toast.LENGTH_SHORT).show()
                            else -> onSave(
                                TemaTaskDraft(
                                    title = title.trim(),
                                    descHtml = TaskMarkup.toHtml(desc.text.trim()),
                                    date = date,
                                    time = time,
                                    remindMinutes = if (time != null) remind else null,
                                    hot = hot,
                                )
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun remindLabel(minutes: Int): String = when (minutes) {
    0 -> stringResource(R.string.screen_tema_task_remind_at)
    15 -> stringResource(R.string.screen_tema_task_remind_15m)
    60 -> stringResource(R.string.screen_tema_task_remind_1h)
    else -> stringResource(R.string.screen_tema_task_remind_1d)
}

@Composable
private fun ToolButton(
    icon: @Composable () -> Unit,
    label: String?,
    onClear: (() -> Unit)?,
    dimmed: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.background(Color.Transparent)) { icon() }
        if (label != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = ElementTheme.typography.fontBodyMdRegular,
                color = if (dimmed) ElementTheme.colors.textSecondary else ElementTheme.colors.textPrimary,
                maxLines = 1,
            )
        }
        if (onClear != null) {
            Text(
                text = "✕",
                style = ElementTheme.typography.fontBodySmRegular,
                color = ElementTheme.colors.textSecondary,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClear)
                    .padding(4.dp),
            )
        }
    }
}

@Composable
private fun FormatChip(label: String, weight: FontWeight?, style: FontStyle?, decoration: TextDecoration?, onClick: () -> Unit) {
    Text(
        text = label,
        style = ElementTheme.typography.fontBodyLgRegular.copy(fontWeight = weight, fontStyle = style, textDecoration = decoration),
        color = ElementTheme.colors.textPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(ElementTheme.colors.bgSubtleSecondary)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        style = ElementTheme.typography.fontBodyMdMedium,
        color = if (selected) Color.White else ElementTheme.colors.textPrimary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) ElementTheme.colors.bgAccentRest else ElementTheme.colors.bgSubtleSecondary)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun TaskCheck(checked: Boolean, hot: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (checked) Color(0xFF22A06B) else Color.Transparent)
            .border(2.dp, if (checked) Color(0xFF22A06B) else if (hot) TaskRed else ElementTheme.colors.iconPrimary, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(CompoundIcons.Check(), null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

private fun TextFieldValue.wrap(marker: String): TextFieldValue {
    val start = selection.min
    val end = selection.max
    if (start == end) return this
    val newText = text.substring(0, start) + marker + text.substring(start, end) + marker + text.substring(end)
    return copy(text = newText, selection = TextRange(end + 2 * marker.length))
}

/** **bold**, __italic__, ~~strikethrough~~ ↔ HTML, as in the reminder sheet. */
private object TaskMarkup {
    private val bold = Regex("""\*\*(.+?)\*\*""", RegexOption.DOT_MATCHES_ALL)
    private val italic = Regex("""__(.+?)__""", RegexOption.DOT_MATCHES_ALL)
    private val strike = Regex("""~~(.+?)~~""", RegexOption.DOT_MATCHES_ALL)

    fun fromHtml(html: String?): String {
        if (html.isNullOrEmpty()) return ""
        return html
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</?(b|strong)>"), "**")
            .replace(Regex("(?i)</?(i|em)>"), "__")
            .replace(Regex("(?i)</?(del|s|strike)>"), "~~")
            .replace(Regex("<[^>]+>"), "")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")
    }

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

    fun toPlain(html: String): String = fromHtml(html).replace(bold, "$1").replace(italic, "$1").replace(strike, "$1")
}

/** One line of plain text from the task's HTML description. */
fun TemaTask.descPlain(): String = TaskMarkup.toPlain(descHtml).replace("\n", " ").trim()

/**
 * Strip under the chat header, like the reminders: the nearest pinned task (when, title, for whom), «+N» for the
 * others, ✕ to unpin it from the chat. A tap opens the task.
 */
@Composable
fun TemaTaskStrip(
    tasks: List<TemaTask>,
    myUserId: String,
    otherName: String?,
    onOpen: (TemaTask) -> Unit,
    onUnpin: (TemaTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tasks.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val shown = if (expanded && tasks.size > 1) tasks else tasks.take(1)
    Column(modifier = modifier.fillMaxWidth()) {
        shown.forEachIndexed { index, task ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x2122A06B))
                    .clickable { onOpen(task) }
                    .padding(start = 12.dp, end = 4.dp, top = 1.dp, bottom = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(CompoundIcons.CheckCircle(), null, tint = TaskGreen, modifier = Modifier.size(13.dp))
                Text(
                    text = if (task.date != null) dayShort(task.date) + (task.time?.let { " $it" }.orEmpty()) else stringResource(R.string.screen_tema_task_title),
                    style = ElementTheme.typography.fontBodySmMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (task.isOverdue()) TaskRed else TaskGreen,
                    maxLines = 1,
                )
                Text(
                    text = (if (task.hot) "🔥 " else "") + task.title,
                    style = ElementTheme.typography.fontBodySmRegular,
                    color = ElementTheme.colors.textPrimary.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (task.to == myUserId) stringResource(R.string.screen_tema_task_for_you) else otherName.orEmpty(),
                    style = ElementTheme.typography.fontBodyXsRegular,
                    color = ElementTheme.colors.textSecondary,
                    maxLines = 1,
                )
                if (index == 0 && tasks.size > 1) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x2E22A06B))
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "+${tasks.size - 1}",
                            style = ElementTheme.typography.fontBodyXsMedium.copy(fontWeight = FontWeight.Bold),
                            color = TaskGreen,
                        )
                        Icon(
                            imageVector = if (expanded) CompoundIcons.ChevronUp() else CompoundIcons.ChevronDown(),
                            contentDescription = null,
                            tint = TaskGreen,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable { onUnpin(task) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CompoundIcons.Close(),
                        contentDescription = stringResource(R.string.screen_tema_task_unpin),
                        tint = ElementTheme.colors.iconSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0x3322A06B))
            )
        }
    }
}

/** The chat's pinned, open tasks, nearest first. */
fun List<TemaTask>.pinnedIn(roomId: String): List<TemaTask> =
    filter { it.roomId == roomId && it.pinned && !it.done }.sortedBy { it.dueAtMillis ?: Long.MAX_VALUE }

/**
 * The «Задачи» tab: only my tasks (those set for me), from chats or personal, grouped by day.
 * Filters: Все · Просроченные · Выполненные. The «+» of the home screen opens a new personal task ([adding]).
 */
@Composable
fun TemaTasksTab(
    client: MatrixClient,
    adding: Boolean,
    onAddingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val me = client.sessionId.value
    val all by remember { TemaTasks.flow(me) }.collectAsState(initial = TemaTasks.current(me))
    var filter by remember { mutableIntStateOf(0) }
    var opened by remember { mutableStateOf<TemaTask?>(null) }
    LaunchedEffect(Unit) { TemaTasks.refresh(client) }
    val failedText = stringResource(R.string.screen_tema_task_failed)
    val doneText = stringResource(R.string.screen_tema_task_done)

    fun save(task: TemaTask) {
        scope.launch {
            TemaTasks.save(client, task).onFailure { Toast.makeText(context, failedText, Toast.LENGTH_SHORT).show() }
        }
    }

    val mine = all.filter { it.to == me }
    val overdue = mine.filter { it.isOverdue() }
    val list = when (filter) {
        1 -> overdue
        2 -> mine.filter { it.done }
        else -> mine.filter { !it.done }
    }.sortedBy { it.dueAtMillis ?: Long.MAX_VALUE }
    val todayText = today()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 170.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .padding(vertical = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(stringResource(R.string.screen_tema_task_filter_all), filter == 0) { filter = 0 }
                FilterChip(
                    stringResource(R.string.screen_tema_task_filter_overdue) + if (overdue.isNotEmpty()) " · ${overdue.size}" else "",
                    filter == 1,
                ) { filter = 1 }
                FilterChip(stringResource(R.string.screen_tema_task_filter_done), filter == 2) { filter = 2 }
            }
        }
        if (list.isEmpty()) {
            item {
                Text(
                    text = stringResource(
                        when (filter) {
                            1 -> R.string.screen_tema_task_empty_overdue
                            2 -> R.string.screen_tema_task_empty_done
                            else -> R.string.screen_tema_task_empty_all
                        }
                    ),
                    style = ElementTheme.typography.fontBodyMdRegular,
                    color = ElementTheme.colors.textSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp, start = 20.dp, end = 20.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        list.groupBy { it.date }.forEach { (day, tasks) ->
            item(key = "day-$day") {
                Text(
                    text = day?.let { dayHeader(it) } ?: stringResource(R.string.screen_tema_task_no_date),
                    style = ElementTheme.typography.fontBodyLgMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (day != null && day < todayText) TaskRed else ElementTheme.colors.textPrimary,
                    modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp),
                )
            }
            items(tasks, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    onOpen = { opened = task },
                    onDoneChange = { done ->
                        save(task.copy(done = done))
                        if (done) Toast.makeText(context, doneText, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }

    if (adding) {
        TemaTaskSheet(
            task = null,
            subtitle = stringResource(R.string.screen_tema_task_personal),
            onSave = { draft ->
                onAddingChange(false)
                save(
                    TemaTask(
                        id = TemaTasks.newId(),
                        roomId = null,
                        from = me,
                        to = me,
                        fromName = null,
                        title = draft.title,
                        descHtml = draft.descHtml,
                        date = draft.date,
                        time = draft.time,
                        remindMinutes = draft.remindMinutes,
                        hot = draft.hot,
                        done = false,
                        pinned = false,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
            },
            onDoneChange = {},
            onPinChange = {},
            onDismiss = { onAddingChange(false) },
        )
    }
    opened?.let { task ->
        TemaTaskSheet(
            task = task,
            subtitle = if (task.roomId == null) {
                stringResource(R.string.screen_tema_task_personal)
            } else {
                stringResource(R.string.screen_tema_task_from, task.fromName ?: task.from)
            },
            onSave = { draft ->
                opened = null
                save(
                    task.copy(
                        title = draft.title,
                        descHtml = draft.descHtml,
                        date = draft.date,
                        time = draft.time,
                        remindMinutes = draft.remindMinutes,
                        hot = draft.hot,
                    )
                )
            },
            onDoneChange = { done ->
                opened = null
                save(task.copy(done = done))
                if (done) Toast.makeText(context, doneText, Toast.LENGTH_SHORT).show()
            },
            onPinChange = { pinned ->
                opened = null
                save(task.copy(pinned = pinned))
            },
            onDismiss = { opened = null },
        )
    }
}

@Composable
private fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        style = ElementTheme.typography.fontBodyMdRegular,
        color = if (selected) Color.White else ElementTheme.colors.textPrimary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) ElementTheme.colors.bgAccentRest else Color.Transparent)
            .border(1.dp, if (selected) Color.Transparent else ElementTheme.colors.borderInteractiveSecondary, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun TaskCard(task: TemaTask, onOpen: () -> Unit, onDoneChange: (Boolean) -> Unit) {
    val isLight = ElementTheme.isLightTheme
    val background = when {
        task.hot -> if (isLight) Color(0xFFF2CBCB) else TaskRed.copy(alpha = 0.2f)
        else -> if (isLight) Color(0xFFBCD4E3) else Color(0x2B6096D2)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(background)
            .clickable(onClick = onOpen)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TaskCheck(checked = task.done, hot = task.hot, onClick = { onDoneChange(!task.done) })
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                style = ElementTheme.typography.fontBodyLgRegular.copy(
                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                ),
                color = ElementTheme.colors.textPrimary.copy(alpha = if (task.done) 0.6f else 1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val desc = task.descPlain()
            if (desc.isNotEmpty()) {
                Text(
                    text = desc,
                    style = ElementTheme.typography.fontBodySmRegular,
                    color = ElementTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            Text(
                text = if (task.roomId == null) {
                    stringResource(R.string.screen_tema_task_personal_short)
                } else {
                    "💬 " + stringResource(R.string.screen_tema_task_from, task.fromName ?: task.from)
                },
                style = ElementTheme.typography.fontBodyXsRegular,
                color = ElementTheme.colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
            val color = if (task.isOverdue()) TaskRed else if (isLight) Color(0xFF2F4F9E) else TaskBlue
            if (task.date != null) {
                Text(text = dayShort(task.date), style = ElementTheme.typography.fontBodySmRegular, color = color)
            }
            task.time?.let { Text(text = it, style = ElementTheme.typography.fontBodySmRegular, color = color) }
        }
    }
}
