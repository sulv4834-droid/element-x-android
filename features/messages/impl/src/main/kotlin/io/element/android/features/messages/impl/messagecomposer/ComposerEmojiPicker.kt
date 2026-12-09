/*
 * Copyright (c) 2026 Element Creations Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.messagecomposer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import io.element.android.compound.theme.ElementTheme
import io.element.android.features.messages.impl.R
import io.element.android.features.messages.impl.tema.LocalTemaComposerExtras
import io.element.android.features.messages.impl.tema.TEMA_STICKERS
import io.element.android.libraries.designsystem.theme.components.Text
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.CircularProgressIndicator
import io.element.android.libraries.emoji.api.picker.EmojiPickerRenderer
import io.element.android.libraries.emoji.api.picker.NoOpEmojiPickerRenderer
import kotlinx.collections.immutable.persistentSetOf

/**
 * Height of the emoji picker shown beneath the composer while the soft-keyboard height remains unknown for the
 * current orientation, i.e. until the keyboard has appeared once. It shrinks on small screens to keep
 * the composer visible. Once the keyboard height is known, the picker occupies exactly that space.
 */
private val ComposerEmojiPickerMaxHeight = 300.dp

/**
 * Smallest keyboard space the picker will occupy. Below that threshold, e.g. with a floating keyboard,
 * the picker falls back to [ComposerEmojiPickerMaxHeight].
 */
private val ComposerEmojiPickerMinHeight = 160.dp

/**
 * Height in pixels of the emoji picker, or 0 while it is hidden. The picker claims exactly the space of the last soft keyboard
 * seen in this orientation, so the composer stays put when one replaces the other. Until a keyboard has been seen, it takes
 * half of [availableHeightPx], capped at [ComposerEmojiPickerMaxHeight].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberComposerEmojiPickerHeightPx(isShown: Boolean, availableHeightPx: Int): Int {
    val density = LocalDensity.current
    val orientation = LocalConfiguration.current.orientation
    // Navigation-bar area included, as reported by the IME insets.
    var keyboardHeightPx by rememberSaveable(orientation) { mutableIntStateOf(0) }
    val imeTargetBottomPx = WindowInsets.imeAnimationTarget.getBottom(density)
    LaunchedEffect(imeTargetBottomPx) {
        if (imeTargetBottomPx > 0) {
            keyboardHeightPx = imeTargetBottomPx
        }
    }
    val systemBarsBottomPx = WindowInsets.systemBars.getBottom(density)
    if (!isShown) return 0
    val keyboardSpacePx = keyboardHeightPx - systemBarsBottomPx
    return if (keyboardSpacePx >= with(density) { ComposerEmojiPickerMinHeight.roundToPx() }) {
        keyboardSpacePx
    } else {
        (availableHeightPx / 2).coerceAtMost(with(density) { ComposerEmojiPickerMaxHeight.roundToPx() })
    }
}

/**
 * Emoji picker shown below the composer, replacing the soft keyboard. Tapping an emoji inserts it
 * into the composer at the cursor and leaves the picker open. The [height] must be fixed: the
 * composer container measures the intrinsic height of its content.
 */
@Composable
internal fun ComposerEmojiPicker(
    state: MessageComposerState,
    emojiPickerRenderer: EmojiPickerRenderer,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val sheetState = state.emojiPickerState
    if (sheetState == ComposerEmojiPickerState.Hidden) return
    BackHandler {
        state.eventSink(MessageComposerEvent.DismissEmojiPicker)
    }
    // TEMA: like WhatsApp, emoji and stickers live in the same panel, with two tabs at the top.
    var showStickers by rememberSaveable { mutableStateOf(false) }
    val extras = LocalTemaComposerExtras.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PickerTab(text = stringResource(R.string.screen_tema_picker_emoji), selected = !showStickers, onClick = { showStickers = false })
            PickerTab(text = stringResource(R.string.screen_tema_picker_stickers), selected = showStickers, onClick = { showStickers = true })
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            if (showStickers) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(8.dp),
                ) {
                    items(TEMA_STICKERS) { sticker ->
                        Text(
                            text = sticker,
                            style = TextStyle(fontSize = 48.sp),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    extras.onSendSticker(sticker)
                                    state.eventSink(MessageComposerEvent.DismissEmojiPicker)
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            } else {
                when (sheetState) {
                    is ComposerEmojiPickerState.Shown -> emojiPickerRenderer.Render(
                        state = sheetState.state,
                        onSelectEmoji = { emoji -> state.eventSink(MessageComposerEvent.InsertEmoji(emoji.unicode)) },
                        selectedEmojis = persistentSetOf(),
                        modifier = Modifier.fillMaxSize(),
                        onBackspace = { state.eventSink(MessageComposerEvent.DeleteBackward) },
                    )
                    ComposerEmojiPickerState.Hidden,
                    ComposerEmojiPickerState.Loading -> CircularProgressIndicator()
                }
            }
        }
    }
}

@Composable
private fun PickerTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        style = ElementTheme.typography.fontBodyMdMedium,
        color = if (selected) ElementTheme.colors.textPrimary else ElementTheme.colors.textSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) ElementTheme.colors.bgSubtleSecondary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@PreviewsDayNight
@Composable
internal fun ComposerEmojiPickerPreview() = ElementPreview {
    ComposerEmojiPicker(
        state = aMessageComposerState(emojiPickerState = ComposerEmojiPickerState.Loading),
        emojiPickerRenderer = NoOpEmojiPickerRenderer,
        height = ComposerEmojiPickerMaxHeight,
    )
}

/**
 * The `composerEmojiPicker` slot of the messages screens, shared by the room and thread timelines.
 */
internal fun composerEmojiPickerContent(
    state: MessageComposerState,
    emojiPickerRenderer: EmojiPickerRenderer,
): @Composable (height: Dp) -> Unit = { height ->
    ComposerEmojiPicker(
        state = state,
        emojiPickerRenderer = emojiPickerRenderer,
        height = height,
    )
}
