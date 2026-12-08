/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.preferences.api.store.PrivateNote
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.DateFormat
import java.util.Date

/**
 * Hidden-message mode: while it is on, what the user sends is kept as a private note
 * shown in the chat for them only, and nothing goes to the other people.
 */
object TemaHiddenMode {
    val enabled = MutableStateFlow(false)

    /** Texts the composer kept as notes, for the messages screen to save. */
    val notes = MutableSharedFlow<String>(extraBufferCapacity = 16)
}

/** The private notes of the room, drawn at the bottom of the timeline. */
data class TemaInlineNotes(
    val notes: List<PrivateNote> = emptyList(),
    val onNoteClick: (PrivateNote) -> Unit = {},
)

val LocalTemaInlineNotes = staticCompositionLocalOf { TemaInlineNotes() }

/** A private note in the timeline: a dashed-looking, outlined bubble on the end side. */
@Composable
fun TemaNoteBubble(note: PrivateNote, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ElementTheme.colors.bgAccentSubtle.copy(alpha = 0.6f))
                .border(1.dp, ElementTheme.colors.borderAccentSubtle, RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = CompoundIcons.VisibilityOff(),
                    contentDescription = null,
                    tint = ElementTheme.colors.iconAccentPrimary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.screen_tema_hidden_note_label),
                    style = ElementTheme.typography.fontBodyXsMedium,
                    color = ElementTheme.colors.textActionAccent,
                )
            }
            Text(
                text = note.text,
                style = ElementTheme.typography.fontBodyLgRegular,
                color = ElementTheme.colors.textPrimary,
            )
            Text(
                text = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(note.createdAtMillis)),
                style = ElementTheme.typography.fontBodyXsRegular,
                color = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}
