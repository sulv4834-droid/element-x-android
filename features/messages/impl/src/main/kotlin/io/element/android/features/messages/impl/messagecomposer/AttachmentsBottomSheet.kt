/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.messagecomposer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import io.element.android.libraries.designsystem.theme.components.Icon
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.features.messages.impl.tema.LocalTemaComposerExtras
import io.element.android.features.messages.impl.tema.TEMA_STICKERS
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import io.element.android.compound.theme.ElementTheme
import io.element.android.libraries.androidutils.ui.hideKeyboard
import io.element.android.libraries.designsystem.components.list.ListItemContent
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.IconSource
import io.element.android.libraries.designsystem.theme.components.ListItem
import io.element.android.libraries.designsystem.theme.components.ModalBottomSheet
import io.element.android.libraries.designsystem.theme.components.Text

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AttachmentsBottomSheet(
    state: MessageComposerState,
    onSendLocationClick: () -> Unit,
    onCreatePollClick: () -> Unit,
    enableTextFormatting: Boolean,
    modifier: Modifier = Modifier,
) {
    val localView = LocalView.current
    var isVisible by rememberSaveable { mutableStateOf(state.showAttachmentSourcePicker) }

    BackHandler(enabled = isVisible) {
        isVisible = false
    }

    LaunchedEffect(state.showAttachmentSourcePicker) {
        isVisible = if (state.showAttachmentSourcePicker) {
            // We need to use this instead of `LocalFocusManager.clearFocus()` to hide the keyboard when focus is on an Android View
            localView.hideKeyboard()
            true
        } else {
            false
        }
    }
    // Send 'DismissAttachmentMenu' event when the bottomsheet was just hidden
    LaunchedEffect(isVisible) {
        if (!isVisible) {
            state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
        }
    }

    if (isVisible) {
        ModalBottomSheet(
            modifier = modifier,
            sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
            onDismissRequest = { isVisible = false },
            scrollable = false,
        ) {
            AttachmentSourcePickerMenu(
                state = state,
                enableTextFormatting = enableTextFormatting,
                onSendLocationClick = onSendLocationClick,
                onCreatePollClick = onCreatePollClick,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttachmentSourcePickerMenu(
    state: MessageComposerState,
    onSendLocationClick: () -> Unit,
    onCreatePollClick: () -> Unit,
    enableTextFormatting: Boolean,
) {
    val extras = LocalTemaComposerExtras.current
    var expanded by remember { mutableStateOf<String?>(null) }
    fun dismissThen(action: () -> Unit) {
        state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
        action()
    }
    val tiles = buildList {
        add(AttachTile(CompoundIcons.TakePhoto(), R.string.screen_tema_attach_camera) { state.eventSink(MessageComposerEvent.PickAttachmentSource.PhotoFromCamera) })
        add(AttachTile(CompoundIcons.VideoCall(), R.string.screen_tema_attach_video) { state.eventSink(MessageComposerEvent.PickAttachmentSource.VideoFromCamera) })
        add(AttachTile(CompoundIcons.Image(), R.string.screen_tema_attach_gallery) { state.eventSink(MessageComposerEvent.PickAttachmentSource.FromGallery) })
        add(AttachTile(CompoundIcons.Attachment(), R.string.screen_tema_attach_file) { state.eventSink(MessageComposerEvent.PickAttachmentSource.FromFiles) })
        if (state.canShareLocation) {
            add(
                AttachTile(CompoundIcons.LocationPin(), R.string.screen_tema_attach_location) {
                    state.eventSink(MessageComposerEvent.PickAttachmentSource.Location)
                    onSendLocationClick()
                }
            )
        }
        add(
            AttachTile(CompoundIcons.Polls(), R.string.screen_tema_attach_poll) {
                state.eventSink(MessageComposerEvent.PickAttachmentSource.Poll)
                onCreatePollClick()
            }
        )
        add(AttachTile(CompoundIcons.Reply(), R.string.screen_tema_attach_quick, selected = expanded == "quick") { expanded = if (expanded == "quick") null else "quick" })
        add(AttachTile(CompoundIcons.Sticker(), R.string.screen_tema_attach_stickers, selected = expanded == "stickers") {
            expanded = if (expanded == "stickers") null else "stickers"
        })
        add(
            AttachTile(CompoundIcons.VisibilityOff(), R.string.screen_tema_attach_hidden) {
                dismissThen { state.eventSink(MessageComposerEvent.InsertEmoji("/spoiler ")) }
            }
        )
        add(AttachTile(CompoundIcons.Time(), R.string.screen_tema_attach_later) { dismissThen(extras.onScheduleClick) })
        add(AttachTile(CompoundIcons.Favourite(), R.string.screen_tema_attach_highlights) { dismissThen(extras.onHighlightsClick) })
        add(AttachTile(CompoundIcons.Lock(), R.string.screen_tema_attach_notes) { dismissThen(extras.onNoteClick) })
        if (enableTextFormatting) {
            add(AttachTile(CompoundIcons.TextFormatting(), R.string.screen_tema_attach_format) { state.eventSink(MessageComposerEvent.ToggleTextFormatting(enabled = true)) })
        }
    }
    Column(
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        tiles.chunked(4).forEach { rowTiles ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowTiles.forEach { tile ->
                    AttachTileView(tile, modifier = Modifier.weight(1f))
                }
                repeat(4 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        when (expanded) {
            "quick" -> Column(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ElementTheme.colors.bgSubtleSecondary)
            ) {
                extras.quickReplies.forEach { reply ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                state.eventSink(MessageComposerEvent.InsertEmoji(reply.text))
                                state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "/" + reply.key,
                            style = ElementTheme.typography.fontBodyMdMedium,
                            color = ElementTheme.colors.textActionAccent,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = reply.text,
                            style = ElementTheme.typography.fontBodyMdRegular,
                            color = ElementTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            "stickers" -> FlowRow(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ElementTheme.colors.bgSubtleSecondary)
                    .padding(6.dp)
            ) {
                TEMA_STICKERS.forEach { sticker ->
                    Text(
                        text = sticker,
                        style = TextStyle(fontSize = 30.sp),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                extras.onSendSticker(sticker)
                                state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
                            }
                            .wrapContentSize(Alignment.Center),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private class AttachTile(
    val icon: ImageVector,
    val labelRes: Int,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun AttachTileView(tile: AttachTile, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = tile.onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (tile.selected) ElementTheme.colors.bgAccentRest else ElementTheme.colors.bgAccentSubtle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = tile.icon,
                contentDescription = null,
                tint = if (tile.selected) Color.White else ElementTheme.colors.iconAccentPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(tile.labelRes),
            style = ElementTheme.typography.fontBodySmMedium,
            color = ElementTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@PreviewsDayNight
@Composable
internal fun AttachmentsBottomSheetPreview() = ElementPreview(fillMaxSize = true) {
    AttachmentsBottomSheet(
        state = aMessageComposerState(
            canShareLocation = true,
            showAttachmentSourcePicker = true,
        ),
        onSendLocationClick = {},
        onCreatePollClick = {},
        enableTextFormatting = true,
    )
}

@PreviewsDayNight
@Composable
internal fun TemaAttachmentMenuPreview() = ElementPreview {
    AttachmentSourcePickerMenu(
        state = aMessageComposerState(
            canShareLocation = true,
            showAttachmentSourcePicker = true,
        ),
        onSendLocationClick = {},
        onCreatePollClick = {},
        enableTextFormatting = true,
    )
}
