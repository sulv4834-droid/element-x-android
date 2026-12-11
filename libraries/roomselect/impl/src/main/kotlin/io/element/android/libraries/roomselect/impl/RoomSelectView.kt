/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.roomselect.impl

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.libraries.designsystem.theme.components.Button
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.roomselect.api.RoomSelectTemaSignals
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.libraries.designsystem.atomic.molecules.IconTitleSubtitleMolecule
import io.element.android.libraries.designsystem.components.BigIcon
import io.element.android.libraries.designsystem.components.TopAppBarScrollBehaviorLayout
import io.element.android.libraries.designsystem.components.avatar.Avatar
import io.element.android.libraries.designsystem.components.avatar.AvatarSize
import io.element.android.libraries.designsystem.components.avatar.AvatarType
import io.element.android.libraries.designsystem.components.button.BackButton
import io.element.android.libraries.designsystem.components.list.ListItemContent
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.HorizontalDivider
import io.element.android.libraries.designsystem.theme.components.ListItem
import io.element.android.libraries.designsystem.theme.components.ListSectionHeader
import io.element.android.libraries.designsystem.theme.components.Scaffold
import io.element.android.libraries.designsystem.theme.components.SearchBarResultState
import io.element.android.libraries.designsystem.theme.components.SearchField
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TextButton
import io.element.android.libraries.designsystem.theme.components.TopAppBar
import io.element.android.libraries.designsystem.utils.OnVisibleRangeChangeEffect
import io.element.android.libraries.designsystem.utils.lazyColumnContentPadding
import io.element.android.libraries.designsystem.utils.scaffoldScrollableContentInsets
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.ui.components.MatrixUserHeader
import io.element.android.libraries.matrix.ui.components.SelectedRoom
import io.element.android.libraries.matrix.ui.components.switchaccount.AccountSwitchSection
import io.element.android.libraries.matrix.ui.model.SelectRoomInfo
import io.element.android.libraries.matrix.ui.model.getAvatarData
import io.element.android.libraries.roomselect.api.RoomSelectMode
import io.element.android.libraries.ui.strings.CommonStrings
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/**
 * Ref: https://www.figma.com/design/kEAcfun9iSpszeUDvdKZ6b/ER-351--Multi-account-in-EX?node-id=195-38510
 */
@Suppress("MultipleEmitters") // False positive
@Composable
fun RoomSelectView(
    state: RoomSelectState,
    onDismiss: () -> Unit,
    onSubmit: (List<RoomId>) -> Unit,
    modifier: Modifier = Modifier,
) {
    fun onRoomRemoved(roomInfo: SelectRoomInfo) {
        state.eventSink(RoomSelectEvent.ToggleSelectedRoom(roomInfo))
    }

    @Composable
    fun SelectedRoomsHelper(
        selectedRooms: ImmutableList<SelectRoomInfo>,
        showVerticalSpace: Boolean,
    ) {
        if (selectedRooms.isNotEmpty()) {
            SelectedRooms(
                selectedRooms = selectedRooms,
                onRemoveRoom = ::onRoomRemoved,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else if (showVerticalSpace) {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // TEMA: in Forward mode a tap on a chat sends at once, unless some chats are already checked with their circle.
    val isForward = state.mode is RoomSelectMode.Forward
    var isSubmitted by remember { mutableStateOf(false) }
    fun submitOnce(roomIds: List<RoomId>) {
        if (isSubmitted || roomIds.isEmpty()) return
        isSubmitted = true
        onSubmit(roomIds)
    }

    var canHandleBack by remember { mutableStateOf(true) }
    fun onBackButton() {
        if (canHandleBack) {
            canHandleBack = false
            onDismiss()
        }
    }

    BackHandler(
        enabled = canHandleBack,
        onBack = ::onBackButton,
    )

    val searchQuery = state.displayedSearchQuery
    // Use a new list state when the selected account changes, so that the list of rooms is scrolled to the top
    val lazyListState = key(state.selectedAccount.userId) { rememberLazyListState() }
    // Scroll the list of rooms to the top when the search query changes
    LaunchedEffect(lazyListState, searchQuery) {
        lazyListState.scrollToItem(0)
    }
    // Hide the account switch section when the room list is scrolled up, and show it again as soon as it is scrolled down.
    // Use a new state when the selected account changes, so that the section is fully displayed again.
    val accountSwitchScrollBehavior = key(state.selectedAccount.userId) {
        TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())
    }
    // Collapse the account switch section when the user starts searching. It can be displayed again by scrolling down.
    val isSearching = searchQuery.isNotBlank()
    LaunchedEffect(isSearching) {
        if (isSearching) {
            val topAppBarState = accountSwitchScrollBehavior.state
            animate(
                initialValue = topAppBarState.heightOffset,
                targetValue = topAppBarState.heightOffsetLimit,
            ) { value, _ ->
                topAppBarState.heightOffset = value
            }
        }
    }
    OnVisibleRangeChangeEffect(lazyListState) { visibleRange ->
        // Keep an empty range empty: shifting both bounds independently would turn it into a range of one item.
        val roomListVisibleRange = if (visibleRange.isEmpty()) {
            visibleRange
        } else {
            val offset = if (state.suggestions.isEmpty()) 1 else state.suggestions.size + 2
            (visibleRange.first - offset).coerceAtLeast(0)..(visibleRange.last - offset).coerceAtLeast(0)
        }
        state.eventSink(RoomSelectEvent.UpdateVisibleRange(roomListVisibleRange))
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                titleStr = when (state.mode) {
                    is RoomSelectMode.Forward -> stringResource(CommonStrings.common_forward_to)
                    RoomSelectMode.Share -> stringResource(CommonStrings.common_send_to)
                },
                navigationIcon = {
                    BackButton(
                        enabled = canHandleBack,
                        onClick = ::onBackButton,
                    )
                },
                actions = {
                    if (!isForward) {
                        TextButton(
                            text = stringResource(CommonStrings.action_send),
                            enabled = state.selectedRooms.isNotEmpty(),
                            onClick = { onSubmit(state.selectedRooms.map { it.roomId }) }
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (isForward && state.selectedRooms.isNotEmpty()) {
                Button(
                    text = stringResource(R.string.screen_tema_forward_send_count, state.selectedRooms.size),
                    onClick = { submitOnce(state.selectedRooms.map { it.roomId }) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        },
        contentWindowInsets = scaffoldScrollableContentInsets,
    ) { paddingValues ->
        Column(
            Modifier
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues)
                .then(
                    // Only when the account switch section is displayed, else its unknown height would consume all the scroll events
                    if (state.showAccountSwitch) {
                        Modifier.nestedScroll(accountSwitchScrollBehavior.nestedScrollConnection)
                    } else {
                        Modifier
                    }
                )
        ) {
            SearchField(
                state = state.searchQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        WindowInsets.safeDrawing
                            .only(WindowInsetsSides.Horizontal)
                            .asPaddingValues()
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = stringResource(CommonStrings.action_search),
            )
            if (isForward) {
                SelectMoreMessagesRow(onClick = { RoomSelectTemaSignals.selectMore.tryEmit(Unit) })
            }
            if (state.showAccountSwitch) {
                // Keep this space outside the collapsing section, so that the section does not touch the search field when it is collapsing
                Spacer(modifier = Modifier.height(8.dp))
                TopAppBarScrollBehaviorLayout(scrollBehavior = accountSwitchScrollBehavior) {
                    Column {
                        MatrixUserHeader(
                            matrixUser = state.selectedAccount,
                        )
                        HorizontalDivider(
                            thickness = 8.dp,
                            color = ElementTheme.colors.bgSubtleSecondary,
                        )
                        AccountSwitchSection(
                            otherAccounts = state.otherAccounts,
                            isExpanded = state.isAccountListExpanded,
                            canAddAccount = false,
                            onToggleExpand = { state.eventSink(RoomSelectEvent.ToggleAccountListExpanded) },
                            onSelectAccount = { state.eventSink(RoomSelectEvent.SelectAccount(it)) },
                            onAddAccountClick = {},
                        )
                        HorizontalDivider(
                            thickness = 8.dp,
                            color = ElementTheme.colors.bgSubtleSecondary,
                        )
                    }
                }
            }
            SelectedRoomsHelper(
                selectedRooms = state.selectedRooms,
                // showVerticalSpace only if there is no other accounts
                showVerticalSpace = !state.showAccountSwitch,
            )
            when {
                state.hasRoomListError -> RoomListError()
                state.resultState is SearchBarResultState.NoResultsFound -> NoResultsView(searchQuery = state.displayedSearchQuery)
                else -> {
                    val rooms = (state.resultState as? SearchBarResultState.Results)?.results ?: persistentListOf()
                    LazyColumn(
                        state = lazyListState,
                        contentPadding = lazyColumnContentPadding,
                    ) {
                        if (state.suggestions.isNotEmpty()) {
                            item {
                                ListSectionHeader(
                                    title = stringResource(CommonStrings.common_suggestions),
                                    hasDivider = false,
                                )
                            }
                            roomSummaryItems(state = state, rooms = state.suggestions, keyPrefix = "suggestion_", onSendNow = { submitOnce(listOf(it)) })
                        }
                        if (rooms.isNotEmpty()) {
                            item {
                                val headerText = if (state.displayedSearchQuery.isBlank()) {
                                    if (isForward) stringResource(R.string.screen_tema_forward_recent) else stringResource(CommonStrings.common_header_rooms)
                                } else {
                                    stringResource(CommonStrings.common_results_for, state.displayedSearchQuery)
                                }
                                ListSectionHeader(
                                    title = headerText,
                                    hasDivider = false,
                                )
                            }
                            roomSummaryItems(state = state, rooms = rooms, onSendNow = { submitOnce(listOf(it)) })
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.roomSummaryItems(
    state: RoomSelectState,
    rooms: ImmutableList<SelectRoomInfo>,
    onSendNow: (RoomId) -> Unit,
    keyPrefix: String = "",
) {
    val isForward = state.mode is RoomSelectMode.Forward
    items(rooms, key = { "$keyPrefix${it.roomId.value}" }) { roomSummary ->
        val isSelected = state.selectedRooms.any { it.roomId == roomSummary.roomId }
        fun toggle() = state.eventSink(RoomSelectEvent.ToggleSelectedRoom(roomSummary))
        if (isForward) {
            RoomSummaryView(
                roomInfo = roomSummary,
                isSelected = isSelected,
                onSelection = {
                    // Nothing checked yet: send to this chat at once. Otherwise the tap checks or unchecks it.
                    if (state.selectedRooms.isEmpty()) onSendNow(roomSummary.roomId) else toggle()
                },
                canBeSelected = state.canSelectMoreRooms,
                trailing = ListItemContent.Custom {
                    SelectCircle(
                        isSelected = isSelected,
                        enabled = isSelected || state.canSelectMoreRooms,
                        onClick = ::toggle,
                    )
                },
            )
        } else {
            RoomSummaryView(
                roomInfo = roomSummary,
                isSelected = isSelected,
                onSelection = { state.eventSink(RoomSelectEvent.ToggleSelectedRoom(it)) },
                canBeSelected = state.canSelectMoreRooms,
            )
        }
    }
}

/** TEMA: the round check on the right of a chat in «Forward to»; a tap on it checks the chat without sending. */
@Composable
private fun SelectCircle(isSelected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .then(
                    if (isSelected) {
                        Modifier.background(ElementTheme.colors.bgAccentRest)
                    } else {
                        Modifier.border(2.dp, ElementTheme.colors.borderInteractivePrimary, CircleShape)
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isSelected) {
                Icon(
                    imageVector = CompoundIcons.Check(),
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** TEMA: under the search field of «Forward to»: back to the chat to check more messages. */
@Composable
private fun SelectMoreMessagesRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ElementTheme.colors.bgSubtleSecondary)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = CompoundIcons.CheckCircleSolid(),
            contentDescription = null,
            tint = ElementTheme.colors.iconAccentPrimary,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = stringResource(R.string.screen_tema_forward_select_more),
            style = ElementTheme.typography.fontBodyLgMedium,
            color = ElementTheme.colors.textActionAccent,
        )
    }
}

@Composable
private fun NoResultsView(
    searchQuery: String,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            // Scrollable, so that the account switch section can be displayed again by scrolling down
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(CommonStrings.common_no_results),
            modifier = Modifier
                .semantics {
                    heading()
                },
            textAlign = TextAlign.Center,
            style = ElementTheme.typography.fontHeadingMdBold,
            color = ElementTheme.colors.textPrimary,
        )
        Text(
            text = stringResource(CommonStrings.common_no_results_for, searchQuery),
            modifier = Modifier.widthIn(max = 300.dp),
            textAlign = TextAlign.Center,
            style = ElementTheme.typography.fontBodyMdRegular,
            color = ElementTheme.colors.textSecondary,
        )
    }
}

@Composable
private fun RoomListError() {
    IconTitleSubtitleMolecule(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        title = stringResource(CommonStrings.common_something_went_wrong),
        subTitle = stringResource(R.string.screen_room_select_error_cannot_load_rooms),
        iconStyle = BigIcon.Style.AlertSolid,
    )
}

@Composable
private fun SelectedRooms(
    selectedRooms: ImmutableList<SelectRoomInfo>,
    onRemoveRoom: (SelectRoomInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        items(selectedRooms, key = { it.roomId.value }) { selectRoomInfo ->
            SelectedRoom(roomInfo = selectRoomInfo, onRemoveRoom = onRemoveRoom)
        }
    }
}

@Composable
private fun RoomSummaryView(
    roomInfo: SelectRoomInfo,
    isSelected: Boolean,
    canBeSelected: Boolean,
    onSelection: (SelectRoomInfo) -> Unit,
    trailing: ListItemContent? = null,
) {
    ListItem(
        onClick = { onSelection(roomInfo) },
        leadingContent = ListItemContent.Custom {
            Avatar(
                avatarData = roomInfo.getAvatarData(size = AvatarSize.RoomSelectRoomListItem),
                avatarType = AvatarType.Room(
                    heroes = roomInfo.heroes.map { user ->
                        user.getAvatarData(size = AvatarSize.RoomSelectRoomListItem)
                    }.toImmutableList(),
                    isTombstoned = roomInfo.isTombstoned,
                ),
            )
        },
        trailingContent = trailing ?: ListItemContent.Checkbox(
            checked = isSelected,
            enabled = isSelected || canBeSelected,
        ),
    ) {
        Column {
            // Name
            Text(
                style = ElementTheme.typography.fontBodyLgRegular,
                text = roomInfo.name ?: stringResource(id = CommonStrings.common_no_room_name),
                fontStyle = FontStyle.Italic.takeIf { roomInfo.name == null },
                color = ElementTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val otherUserId = roomInfo.heroes.singleOrNull()?.userId?.takeIf { roomInfo.isDm }
            val subtitle = roomInfo.canonicalAlias?.value ?: otherUserId?.value
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = ElementTheme.colors.textSecondary,
                    style = ElementTheme.typography.fontBodySmRegular,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@PreviewsDayNight
@Composable
internal fun RoomSelectViewPreview(@PreviewParameter(RoomSelectStatePreviewParam::class) state: RoomSelectState) = ElementPreview {
    RoomSelectView(
        state = state,
        onDismiss = {},
        onSubmit = {},
    )
}
