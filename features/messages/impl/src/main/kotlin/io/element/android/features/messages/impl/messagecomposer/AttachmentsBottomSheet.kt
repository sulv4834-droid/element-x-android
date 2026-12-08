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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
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
    var expanded2 by remember { mutableStateOf<String?>(null) }
    fun dismissThen(action: () -> Unit) {
        state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
        action()
    }
    Column(
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp)
            .padding(bottom = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.screen_tema_attach_title),
            style = ElementTheme.typography.fontBodyMdMedium,
            color = ElementTheme.colors.textSecondary,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
        )
        MenuRow(CompoundIcons.Attachment(), R.string.screen_tema_attach_photo, expanded = expanded == "attach") {
            expanded = if (expanded == "attach") null else "attach"
        }
        if (expanded == "attach") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AttachChip(CompoundIcons.Image(), R.string.screen_tema_attach_gallery) {
                    state.eventSink(MessageComposerEvent.PickAttachmentSource.FromGallery)
                }
                AttachChip(CompoundIcons.TakePhoto(), R.string.screen_tema_attach_camera_short) {
                    state.eventSink(MessageComposerEvent.PickAttachmentSource.PhotoFromCamera)
                }
                AttachChip(CompoundIcons.Document(), R.string.screen_tema_attach_file) {
                    state.eventSink(MessageComposerEvent.PickAttachmentSource.FromFiles)
                }
                if (state.canShareLocation) {
                    AttachChip(CompoundIcons.LocationPin(), R.string.screen_tema_attach_location_short) {
                        state.eventSink(MessageComposerEvent.PickAttachmentSource.Location)
                        onSendLocationClick()
                    }
                }
                AttachChip(CompoundIcons.Sticker(), R.string.screen_tema_attach_stickers, selected = expanded2 == "stickers") {
                    expanded2 = if (expanded2 == "stickers") null else "stickers"
                }
            }
            if (expanded2 == "stickers") {
                FlowRow(modifier = Modifier.padding(start = 12.dp, end = 8.dp)) {
                    TEMA_STICKERS.forEach { sticker ->
                        Text(
                            text = sticker,
                            style = TextStyle(fontSize = 30.sp),
                            modifier = Modifier
                                .size(50.dp)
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
        }
        MenuRow(CompoundIcons.Polls(), R.string.screen_tema_attach_poll) {
            state.eventSink(MessageComposerEvent.PickAttachmentSource.Poll)
            onCreatePollClick()
        }
        MenuRow(CompoundIcons.Notifications(), R.string.screen_tema_attach_later) { dismissThen(extras.onScheduleClick) }
        MenuRow(CompoundIcons.ListBulleted(), R.string.screen_tema_attach_quick) {
            expanded = if (expanded == "quick") null else "quick"
        }
        if (expanded == "quick") {
            extras.quickReplies.forEach { reply ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            state.eventSink(MessageComposerEvent.InsertEmoji(reply.text))
                            state.eventSink(MessageComposerEvent.DismissAttachmentMenu)
                        }
                        .padding(start = 56.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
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
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ElementTheme.colors.bgSubtleSecondary)
                .clickable { extras.onHiddenModeChange(!extras.hiddenModeEnabled) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = CompoundIcons.VisibilityOff(),
                contentDescription = null,
                tint = ElementTheme.colors.iconPrimary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.screen_tema_hidden_mode_title),
                    style = ElementTheme.typography.fontBodyLgRegular,
                    color = ElementTheme.colors.textPrimary,
                )
                Text(
                    text = stringResource(R.string.screen_tema_hidden_mode_subtitle),
                    style = ElementTheme.typography.fontBodySmRegular,
                    color = ElementTheme.colors.textSecondary,
                )
            }
            Spacer(Modifier.width(12.dp))
            io.element.android.libraries.designsystem.theme.components.Switch(
                checked = extras.hiddenModeEnabled,
                onCheckedChange = { extras.onHiddenModeChange(it) },
            )
        }
    }
}

@Composable
private fun AttachChip(icon: ImageVector, labelRes: Int, selected: Boolean = false, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (selected) ElementTheme.colors.bgAccentRest else ElementTheme.colors.bgSubtleSecondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else ElementTheme.colors.iconPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(labelRes),
            style = ElementTheme.typography.fontBodyXsMedium,
            color = ElementTheme.colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun MenuRow(icon: ImageVector, labelRes: Int, expanded: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ElementTheme.colors.iconPrimary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = stringResource(labelRes),
            style = ElementTheme.typography.fontBodyLgRegular,
            color = ElementTheme.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (expanded) {
            Icon(
                imageVector = CompoundIcons.ChevronUp(),
                contentDescription = null,
                tint = ElementTheme.colors.iconSecondary,
            )
        }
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
