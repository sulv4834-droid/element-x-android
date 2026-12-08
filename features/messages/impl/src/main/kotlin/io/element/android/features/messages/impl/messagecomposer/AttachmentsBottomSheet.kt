/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.messagecomposer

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

@Composable
private fun AttachmentSourcePickerMenu(
    state: MessageComposerState,
    onSendLocationClick: () -> Unit,
    onCreatePollClick: () -> Unit,
    enableTextFormatting: Boolean,
) {
    Column(
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
    ) {
        ListItem(
            onClick = { state.eventSink(MessageComposerEvent.PickAttachmentSource.PhotoFromCamera) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.TakePhoto())),
            content = { Text(stringResource(R.string.screen_room_attachment_source_camera_photo)) },
        )
        ListItem(
            onClick = { state.eventSink(MessageComposerEvent.PickAttachmentSource.VideoFromCamera) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.VideoCall())),
            content = { Text(stringResource(R.string.screen_room_attachment_source_camera_video)) },
        )
        ListItem(
            onClick = { state.eventSink(MessageComposerEvent.PickAttachmentSource.FromGallery) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Image())),
            content = { Text(stringResource(R.string.screen_room_attachment_source_gallery)) },
        )
        ListItem(
            onClick = { state.eventSink(MessageComposerEvent.PickAttachmentSource.FromFiles) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Attachment())),
            content = { Text(stringResource(R.string.screen_room_attachment_source_files)) },
        )
        if (state.canShareLocation) {
            ListItem(
                onClick = {
                    state.eventSink(MessageComposerEvent.PickAttachmentSource.Location)
                    onSendLocationClick()
                },
                leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.LocationPin())),
                content = { Text(stringResource(R.string.screen_room_attachment_source_location)) },
            )
        }
        ListItem(
            onClick = {
                state.eventSink(MessageComposerEvent.PickAttachmentSource.Poll)
                onCreatePollClick()
            },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Polls())),
            content = { Text(stringResource(R.string.screen_room_attachment_source_poll)) },
        )
        TemaComposerTools(state)
        if (enableTextFormatting) {
            ListItem(
                onClick = { state.eventSink(MessageComposerEvent.ToggleTextFormatting(enabled = true)) },
                leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.TextFormatting())),
                content = { Text(stringResource(R.string.screen_room_attachment_text_formatting)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemaComposerTools(state: MessageComposerState) {
    val extras = LocalTemaComposerExtras.current
    var expanded by remember { mutableStateOf<String?>(null) }
    ListItem(
        onClick = { expanded = if (expanded == "quick") null else "quick" },
        leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Reply())),
        content = { Text(stringResource(R.string.screen_tema_quick_replies)) },
    )
    if (expanded == "quick") {
        extras.quickReplies.forEach { reply ->
            ListItem(
                onClick = {
                    state.eventSink(MessageComposerEvent.InsertEmoji(reply.text))
                    state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
                },
                content = {
                    Text(
                        text = "/" + reply.key + " — " + reply.text,
                        style = ElementTheme.typography.fontBodyMdRegular,
                        color = ElementTheme.colors.textSecondary,
                        modifier = Modifier.padding(start = 40.dp),
                    )
                },
            )
        }
    }
    ListItem(
        onClick = { expanded = if (expanded == "stickers") null else "stickers" },
        leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Sticker())),
        content = { Text(stringResource(R.string.screen_tema_stickers)) },
    )
    if (expanded == "stickers") {
        FlowRow(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            TEMA_STICKERS.forEach { sticker ->
                Text(
                    text = sticker,
                    style = androidx.compose.ui.text.TextStyle(fontSize = 34.sp),
                    modifier = Modifier
                        .size(56.dp)
                        .clickable {
                            extras.onSendSticker(sticker)
                            state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
                        }
                        .wrapContentSize(Alignment.Center),
                )
            }
        }
    }
    ListItem(
        onClick = {
            state.eventSink(MessageComposerEvent.InsertEmoji("/spoiler "))
            state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
        },
        leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.VisibilityOff())),
        content = { Text(stringResource(R.string.screen_tema_hidden_text)) },
    )
    ListItem(
        onClick = {
            state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
            extras.onScheduleClick()
        },
        leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Time())),
        content = { Text(stringResource(R.string.screen_tema_schedule_title)) },
    )
    ListItem(
        onClick = {
            state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
            extras.onHighlightsClick()
        },
        leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Favourite())),
        content = { Text(stringResource(R.string.screen_tema_highlights_title)) },
    )
    ListItem(
        onClick = {
            state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
            extras.onNoteClick()
        },
        leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Lock())),
        content = { Text(stringResource(R.string.screen_tema_notes_title)) },
    )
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
