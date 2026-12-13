/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.libraries.designsystem.components.dialogs.ListDialog
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.IconButton
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.preferences.api.store.MessageHighlight
import kotlinx.coroutines.flow.MutableStateFlow

const val TEMA_DEFAULT_HIGHLIGHT = 5

/** A request, from the long-press menu, to highlight a message. */
data class TemaHighlightRequest(val eventId: String, val preview: String)

/** Bridges the long-press action of the presenter to the color picker of the messages screen. */
object TemaHighlightRequests {
    val request = MutableStateFlow<TemaHighlightRequest?>(null)

    /** Event ids highlighted in the open chat, so the menu can offer «Remove highlight». */
    val current = MutableStateFlow<Set<String>>(emptySet())

    /** Turns the glow of [event] on, or off if it is already highlighted. */
    fun toggle(event: io.element.android.features.messages.impl.timeline.model.TimelineItem.Event) {
        val eventId = event.eventId ?: return
        val preview = (event.content as? io.element.android.features.messages.impl.timeline.model.event.TimelineItemTextBasedContent)?.body
            ?: (event.content as? io.element.android.features.messages.impl.timeline.model.event.TimelineItemEventContentWithAttachment)?.caption
            ?: ""
        request.value = TemaHighlightRequest(eventId.value, preview.take(140))
    }
}

/** TEMA: a swipe to the right on a message forwards it; the messages screen opens the forward picker. */
object TemaSwipeForward {
    val requests = kotlinx.coroutines.flow.MutableSharedFlow<io.element.android.libraries.matrix.api.core.EventId>(extraBufferCapacity = 4)
}

/** TEMA: a long press in the empty space beside a message starts picking messages, with that one checked. */
object TemaSideSelect {
    val requests = kotlinx.coroutines.flow.MutableSharedFlow<io.element.android.libraries.matrix.api.core.EventId>(extraBufferCapacity = 4)
}

/** Glow color around the bubble of a highlighted message, null when it is not highlighted. */
val LocalTemaBubbleGlow = staticCompositionLocalOf<Color?> { null }

/** True inside the colored bubble of an own message, where secondary content is drawn in white. */
val LocalTemaMineBubble = staticCompositionLocalOf { false }

/** The background color of the bubble being drawn, so small elements inside it (like the speed chip) can match it. */
val LocalTemaBubbleColor = compositionLocalOf<androidx.compose.ui.graphics.Color?> { null }

/** Highlighted messages of the current room: event id to color index. */
val LocalTemaHighlights = staticCompositionLocalOf<Map<String, Int>> { emptyMap() }

val TEMA_HIGHLIGHT_COLORS = listOf(
    Color(0xFFFACC15),
    Color(0xFF4ADE80),
    Color(0xFF60A5FA),
    Color(0xFFF87171),
    Color(0xFFC084FC),
    // Orange glow, the default of the long-press action, as in the prototype.
    Color(0xFFFF8A1E),
)

private val colorNames = listOf(
    R.string.screen_tema_highlight_yellow,
    R.string.screen_tema_highlight_green,
    R.string.screen_tema_highlight_blue,
    R.string.screen_tema_highlight_red,
    R.string.screen_tema_highlight_purple,
    R.string.screen_tema_highlight_orange,
)

fun highlightColor(index: Int): Color = TEMA_HIGHLIGHT_COLORS[index.coerceIn(TEMA_HIGHLIGHT_COLORS.indices)]

/** Tints the whole row of a highlighted message, with a strong stripe on the start edge. */
fun Modifier.temaHighlight(colorIndex: Int?): Modifier {
    if (colorIndex == null) return this
    val color = highlightColor(colorIndex)
    return drawBehind {
        drawRect(color.copy(alpha = 0.14f))
        drawRect(color, size = Size(4.dp.toPx(), size.height))
    }
}

@Composable
private fun ColorDot(color: Color) {
    Box(
        Modifier
            .size(20.dp)
            .background(color, CircleShape)
    )
}

/** Lets the user pick a color for a message, or remove its highlight. */
@Composable
fun HighlightColorDialog(
    preview: String,
    isHighlighted: Boolean,
    onPick: (Int) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    ListDialog(
        title = stringResource(R.string.screen_tema_highlight_action),
        subtitle = preview.ifBlank { null },
        submitText = stringResource(if (isHighlighted) R.string.screen_tema_highlight_remove else R.string.screen_tema_highlight_cancel),
        onSubmit = { if (isHighlighted) onRemove() else onDismiss() },
        onDismissRequest = onDismiss,
    ) {
        TEMA_HIGHLIGHT_COLORS.forEachIndexed { index, color ->
            item(key = index) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(index) }
                        .padding(vertical = 10.dp),
                ) {
                    ColorDot(color)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = stringResource(colorNames[index]),
                        style = ElementTheme.typography.fontBodyLgRegular,
                        color = ElementTheme.colors.textPrimary,
                    )
                }
            }
        }
    }
}

/** The list of the highlighted messages of the room. Tapping one jumps to it. */
@Composable
fun HighlightsListDialog(
    highlights: List<MessageHighlight>,
    onOpen: (MessageHighlight) -> Unit,
    onRemove: (MessageHighlight) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    ListDialog(
        title = stringResource(R.string.screen_tema_highlights_title),
        subtitle = stringResource(if (highlights.isEmpty()) R.string.screen_tema_highlights_empty else R.string.screen_tema_highlights_hint),
        submitText = stringResource(R.string.screen_tema_highlight_cancel),
        onSubmit = onDismiss,
        onDismissRequest = onDismiss,
    ) {
        highlights.sortedByDescending { it.createdAtMillis }.forEach { highlight ->
            item(key = highlight.eventId) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(highlight) }
                        .temaHighlight(highlight.colorIndex)
                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    Text(
                        text = highlight.preview.ifBlank { "…" } + "\n" + DateUtils.formatDateTime(
                            context,
                            highlight.createdAtMillis,
                            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                        ),
                        maxLines = 4,
                        style = ElementTheme.typography.fontBodyMdRegular,
                        color = ElementTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onRemove(highlight) }) {
                        Icon(imageVector = CompoundIcons.Close(), contentDescription = stringResource(R.string.screen_tema_highlight_remove))
                    }
                }
            }
        }
    }
}
