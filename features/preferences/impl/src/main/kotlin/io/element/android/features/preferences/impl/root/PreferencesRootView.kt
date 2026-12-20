/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.preferences.impl.root

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import io.element.android.features.preferences.impl.utils.ShowDeveloperSettingsProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import io.element.android.libraries.designsystem.theme.components.ListItemStyle
import io.element.android.libraries.designsystem.components.dialogs.ConfirmationDialog
import io.element.android.libraries.designsystem.components.dialogs.TextFieldDialog
import io.element.android.libraries.designsystem.components.dialogs.SingleSelectionDialog
import io.element.android.libraries.designsystem.components.dialogs.ListOption
import io.element.android.libraries.designsystem.theme.TemaLook
import io.element.android.libraries.designsystem.theme.TemaSettingColor
import io.element.android.libraries.designsystem.theme.temaSettingIcon
import kotlinx.collections.immutable.toImmutableList
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.preferences.impl.R
import io.element.android.features.preferences.impl.account.PreferencesAccountView
import io.element.android.features.preferences.impl.account.SignOutItems
import io.element.android.features.preferences.impl.user.UserPreferences
import io.element.android.features.preferences.impl.userstatus.UserStatusState
import io.element.android.features.preferences.impl.userstatus.UserStatusView
import io.element.android.libraries.architecture.AsyncAction
import io.element.android.libraries.architecture.coverage.ExcludeFromCoverage
import io.element.android.libraries.designsystem.components.async.AsyncActionIndicator
import io.element.android.libraries.designsystem.components.async.AsyncIndicator
import io.element.android.libraries.designsystem.components.list.ListItemContent
import io.element.android.libraries.designsystem.components.preferences.PreferenceCategory
import io.element.android.libraries.designsystem.components.preferences.PreferencePage
import io.element.android.libraries.designsystem.components.preferences.PreferenceSwitch
import io.element.android.libraries.designsystem.preview.ElementPreviewDark
import io.element.android.libraries.designsystem.preview.ElementPreviewLight
import io.element.android.libraries.designsystem.preview.PreviewWithLargeHeight
import io.element.android.libraries.designsystem.theme.components.HorizontalDivider
import io.element.android.libraries.designsystem.theme.components.IconSource
import io.element.android.libraries.designsystem.theme.components.ListItem
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.utils.CommonDrawables
import io.element.android.libraries.designsystem.utils.snackbar.SnackbarHost
import io.element.android.libraries.designsystem.utils.snackbar.rememberSnackbarHostState
import io.element.android.libraries.emoji.api.picker.EmojiPickerRenderer
import io.element.android.libraries.emoji.api.picker.NoOpEmojiPickerRenderer
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.user.MatrixUser
import io.element.android.libraries.matrix.ui.components.switchaccount.AccountSwitchSection
import io.element.android.libraries.testtags.TestTags
import io.element.android.libraries.testtags.testTag
import io.element.android.libraries.ui.strings.CommonStrings

@Composable
fun PreferencesRootView(
    state: PreferencesRootState,
    emojiPickerRenderer: EmojiPickerRenderer,
    onBackClick: () -> Unit,
    onAddAccountClick: () -> Unit,
    onSwitchToSession: (SessionId) -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenMessageTextSize: () -> Unit,
    onOpenLockScreenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenDeveloperSettings: () -> Unit,
    onOpenMediaSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenLabs: () -> Unit,
    onEditProfileClick: (MatrixUser) -> Unit,
    onSecureBackupClick: () -> Unit,
    onManageAccountClick: (url: String) -> Unit,
    onLinkNewDeviceClick: () -> Unit,
    onOpenRageShake: () -> Unit,
    onModerationAndSafetyClick: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSignOutClick: () -> Unit,
    onDeactivateClick: () -> Unit,
    modifier: Modifier = Modifier,
    onEmergencyWipeClick: () -> Unit = {},
    onOpenCallHistory: () -> Unit = {},
    isScreenshotBlocked: Boolean = false,
    onScreenshotBlockedChange: (Boolean) -> Unit = {},
    hasHiddenChatsCode: Boolean = false,
    onSetHiddenChatsCode: (String?) -> Unit = {},
    temaSearchSettings: @Composable () -> Unit = {},
    isSupportAccount: Boolean = false,
    hasMyAppeals: Boolean = false,
    onWriteToMakers: () -> Unit = {},
    onOpenMyAppeals: () -> Unit = {},
    onOpenSupportAppeals: () -> Unit = {},
) {
    val snackbarHostState = rememberSnackbarHostState(snackbarMessage = state.snackbarMessage)

    // TEMA: 5 swipes down on the settings screen, within a few seconds, turn on «Для разработчиков».
    val swipeTimes = remember { mutableListOf<Long>() }
    val swipeModifier = if (state.showDeveloperSettings) {
        Modifier
    } else {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var last = down.position
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    last = change.position
                }
                val dy = last.y - down.position.y
                val dx = kotlin.math.abs(last.x - down.position.x)
                if (dy > 80.dp.toPx() && dy > dx * 2) {
                    val now = System.currentTimeMillis()
                    swipeTimes.removeAll { now - it > 4_000 }
                    swipeTimes += now
                    if (swipeTimes.size >= ShowDeveloperSettingsProvider.DEVELOPER_SETTINGS_COUNTER) {
                        swipeTimes.clear()
                        state.eventSink(PreferencesRootEvent.OnVersionInfoClick)
                    }
                }
            }
        }
    }

    Box(modifier = modifier.then(swipeModifier)) {
        // Include pref from other modules
        PreferencePage(
            onBackClick = onBackClick,
            title = stringResource(id = CommonStrings.common_settings),
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) {
            UserPreferences(
                modifier = Modifier
                    .testTag(TestTags.settingsUserProfile)
                    .clickable {
                        onEditProfileClick(state.myUser)
                    },
                matrixUser = state.myUser,
            )
            // TEMA: @username, phone number and «can be found in search», right under the profile.
            temaSearchSettings()
            if (state.userStatusState != null) {
                UserStatusSection(
                    userStatusState = state.userStatusState,
                    emojiPickerRenderer = emojiPickerRenderer,
                )
            }
            if (state.isMultiAccountEnabled) {
                MultiAccountSection(
                    state = state,
                    onAddAccountClick = onAddAccountClick,
                    onSwitchToSession = onSwitchToSession,
                )
            }
            HorizontalDivider(
                thickness = 8.dp,
                color = ElementTheme.colors.bgSubtleSecondary,
            )
            // TEMA: settings grouped by topic, each topic with its own icon color.
            val account = state.preferencesAccountState
            TemaSection(R.string.screen_tema_set_look)
            TemaLookItems()
            ListItem(
                content = { Text(stringResource(id = R.string.screen_settings_message_text_size_title)) },
                leadingContent = temaSettingIcon(CompoundIcons.TextFormatting(), TemaSettingColor.Look),
                trailingContent = ListItemContent.Text(state.messageTextSize.toString()),
                onClick = onOpenMessageTextSize,
            )

            TemaSection(R.string.screen_tema_set_notifications)
            ListItem(
                content = { Text(stringResource(id = R.string.screen_notification_settings_title)) },
                leadingContent = temaSettingIcon(CompoundIcons.Notifications(), TemaSettingColor.Notifications),
                onClick = onOpenNotificationSettings,
            )
            ListItem(
                content = { Text(stringResource(id = R.string.screen_tema_call_history_title)) },
                leadingContent = temaSettingIcon(CompoundIcons.VoiceCall(), TemaSettingColor.Notifications),
                onClick = onOpenCallHistory,
            )

            TemaSection(R.string.screen_tema_set_privacy)
            HiddenChatsCodeItem(
                hasCode = hasHiddenChatsCode,
                onSetCode = onSetHiddenChatsCode,
            )
            ListItem(
                content = { Text(stringResource(id = R.string.screen_tema_block_screenshots_title)) },
                supportingContent = { Text(stringResource(id = R.string.screen_tema_block_screenshots_subtitle)) },
                leadingContent = temaSettingIcon(CompoundIcons.TakePhoto(), TemaSettingColor.Privacy),
                trailingContent = ListItemContent.Switch(checked = isScreenshotBlocked),
                onClick = { onScreenshotBlockedChange(!isScreenshotBlocked) },
            )
            ListItem(
                content = { Text(stringResource(id = CommonStrings.common_screen_lock)) },
                leadingContent = temaSettingIcon(CompoundIcons.Lock(), TemaSettingColor.Privacy),
                onClick = onOpenLockScreenSettings,
            )
            if (account.showSecureBackup) {
                ListItem(
                    content = { Text(stringResource(id = CommonStrings.common_encryption)) },
                    leadingContent = temaSettingIcon(CompoundIcons.Shield(), TemaSettingColor.Privacy),
                    trailingContent = ListItemContent.Badge.takeIf { account.showSecureBackupBadge },
                    onClick = onSecureBackupClick,
                )
            }
            ListItem(
                content = { Text(stringResource(id = CommonStrings.common_moderation_and_safety)) },
                leadingContent = temaSettingIcon(CompoundIcons.Block(), TemaSettingColor.Privacy),
                onClick = onModerationAndSafetyClick,
            )

            TemaSection(R.string.screen_tema_set_devices)
            account.accountManagementUrl?.let { url ->
                ListItem(
                    content = { Text(stringResource(id = CommonStrings.action_manage_account_and_devices)) },
                    leadingContent = temaSettingIcon(CompoundIcons.Devices(), TemaSettingColor.Devices),
                    trailingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.PopOut())),
                    onClick = { onManageAccountClick(url) },
                )
            }
            if (account.showLinkNewDevice) {
                ListItem(
                    content = { Text(stringResource(id = CommonStrings.common_link_new_device)) },
                    leadingContent = temaSettingIcon(CompoundIcons.Link(), TemaSettingColor.Devices),
                    onClick = onLinkNewDeviceClick,
                )
            }
            ListItem(
                content = { Text(stringResource(id = CommonStrings.common_media_upload_quality)) },
                leadingContent = temaSettingIcon(CompoundIcons.Image(), TemaSettingColor.Devices),
                onClick = onOpenMediaSettings,
            )
            if (state.showLocationSettings) {
                ListItem(
                    content = { Text(stringResource(id = CommonStrings.common_location_sharing)) },
                    leadingContent = temaSettingIcon(CompoundIcons.LocationPin(), TemaSettingColor.Devices),
                    onClick = onOpenLocationSettings,
                )
            }

            // TEMA: «Помощь» opens on a tap.
            var helpExpanded by rememberSaveable { mutableStateOf(false) }
            TemaSection(R.string.screen_tema_set_help, expanded = helpExpanded, onClick = { helpExpanded = !helpExpanded })
            AnimatedVisibility(visible = helpExpanded) {
            androidx.compose.foundation.layout.Column {
            ListItem(
                content = { Text("Написать создателям") },
                leadingContent = temaSettingIcon(CompoundIcons.Chat(), TemaSettingColor.Help),
                onClick = onWriteToMakers,
            )
            if (hasMyAppeals && !isSupportAccount) {
                ListItem(
                    content = { Text("Мои обращения") },
                    leadingContent = temaSettingIcon(CompoundIcons.ListBulleted(), TemaSettingColor.Help),
                    onClick = onOpenMyAppeals,
                )
            }
            if (isSupportAccount) {
                ListItem(
                    content = { Text("Обращения пользователей") },
                    leadingContent = temaSettingIcon(CompoundIcons.Admin(), TemaSettingColor.Help),
                    onClick = onOpenSupportAppeals,
                )
            }
            if (account.canReportBug) {
                ListItem(
                    content = { Text(stringResource(id = CommonStrings.common_report_a_problem)) },
                    leadingContent = temaSettingIcon(CompoundIcons.ChatProblem(), TemaSettingColor.Help),
                    onClick = onOpenRageShake,
                )
            }
            if (state.showAnalyticsSettings) {
                ListItem(
                    content = { Text(stringResource(id = CommonStrings.common_analytics)) },
                    leadingContent = temaSettingIcon(CompoundIcons.Chart(), TemaSettingColor.Help),
                    onClick = onOpenAnalytics,
                )
            }
            if (state.showLabsItem) {
                ListItem(
                    content = { Text(stringResource(id = R.string.screen_labs_title)) },
                    leadingContent = temaSettingIcon(CompoundIcons.Labs(), TemaSettingColor.Help),
                    onClick = onOpenLabs,
                )
            }
            ListItem(
                content = { Text(stringResource(id = CommonStrings.common_about)) },
                leadingContent = temaSettingIcon(CompoundIcons.Info(), TemaSettingColor.Help),
                onClick = onOpenAbout,
            )
            AnimatedVisibility(visible = state.showDeveloperSettings) {
                DeveloperPreferencesView(onOpenDeveloperSettings)
            }
            }
            }

            // «Remove this device», «Delete account» and «Emergency wipe» at the very bottom, in red.
            HorizontalDivider(
                thickness = 8.dp,
                color = ElementTheme.colors.bgSubtleSecondary,
            )
            ListItem(
                content = { Text(stringResource(id = CommonStrings.action_signout)) },
                leadingContent = temaSettingIcon(CompoundIcons.SignOut(), TemaSettingColor.Danger),
                style = ListItemStyle.Destructive,
                onClick = onSignOutClick,
            )
            if (account.canDeactivateAccount) {
                ListItem(
                    content = { Text(stringResource(id = CommonStrings.action_delete_account)) },
                    leadingContent = temaSettingIcon(CompoundIcons.Delete(), TemaSettingColor.Danger),
                    style = ListItemStyle.Destructive,
                    onClick = onDeactivateClick,
                )
            }
            EmergencyWipeItem(onConfirm = onEmergencyWipeClick)
            // Version
            Footer(
                version = state.version,
                onClick = null
            )
        }
        state.userStatusState?.let {
            UserStatusUpdateIndicator(it.updateStatusAction)
        }
    }
}

@Composable
private fun BoxScope.UserStatusUpdateIndicator(updateStatusAction: AsyncAction<Unit>) {
    AsyncActionIndicator(
        asyncAction = updateStatusAction,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding(),
        loading = { AsyncIndicator.Loading(text = stringResource(CommonStrings.common_saving)) },
        failure = { _ -> AsyncIndicator.Failure(text = stringResource(CommonStrings.common_failed)) },
    )
}

@Composable
private fun ColumnScope.UserStatusSection(
    userStatusState: UserStatusState,
    emojiPickerRenderer: EmojiPickerRenderer,
) {
    HorizontalDivider(
        thickness = 1.dp,
        color = ElementTheme.colors.bgSubtleSecondary,
    )
    UserStatusView(
        state = userStatusState,
        emojiPickerRenderer = emojiPickerRenderer,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ColumnScope.MultiAccountSection(
    state: PreferencesRootState,
    onAddAccountClick: () -> Unit,
    onSwitchToSession: (SessionId) -> Unit,
) {
    HorizontalDivider(
        thickness = 8.dp,
        color = ElementTheme.colors.bgSubtleSecondary,
    )
    AccountSwitchSection(
        otherAccounts = state.otherSessions,
        isExpanded = state.isOtherAccountsSectionExpanded,
        canAddAccount = true,
        onToggleExpand = { state.eventSink(PreferencesRootEvent.ToggleOtherAccountsExpanded) },
        onSelectAccount = onSwitchToSession,
        onAddAccountClick = onAddAccountClick,
    )
}

@Composable
private fun AppSettingsSection(
    state: PreferencesRootState,
    onOpenMessageTextSize: () -> Unit,
    onOpenLockScreenSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenMediaSettings: () -> Unit,
) {
    PreferenceCategory(
        title = stringResource(CommonStrings.common_app_settings),
    ) {
        // TEMA: the theme is chosen in Appearance (dark, graphite, blue or light), so Element's own theme menu is gone.
        ListItem(
            content = { Text(stringResource(id = R.string.screen_settings_message_text_size_title)) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.TextFormatting())),
            trailingContent = ListItemContent.Text(state.messageTextSize.toString()),
            onClick = onOpenMessageTextSize,
        )
        ListItem(
            content = { Text(stringResource(id = CommonStrings.common_media_upload_quality)) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Image())),
            onClick = onOpenMediaSettings,
        )
        ListItem(
            content = { Text(stringResource(id = CommonStrings.common_screen_lock)) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Lock())),
            onClick = onOpenLockScreenSettings,
        )
        if (state.showLocationSettings) {
            ListItem(
                content = { Text(stringResource(id = CommonStrings.common_location_sharing)) },
                leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.LocationPin())),
                onClick = onOpenLocationSettings,
            )
        }
    }
}

@Composable
private fun ColumnScope.GeneralSection(
    state: PreferencesRootState,
    onOpenAbout: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenLabs: () -> Unit,
    onOpenDeveloperSettings: () -> Unit,
) {
    HorizontalDivider(
        thickness = 1.dp,
        color = ElementTheme.colors.bgSubtleSecondary,
    )
    if (state.showAnalyticsSettings) {
        ListItem(
            content = { Text(stringResource(id = CommonStrings.common_analytics)) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Chart())),
            onClick = onOpenAnalytics,
        )
    }
    if (state.showLabsItem) {
        ListItem(
            content = { Text(stringResource(id = R.string.screen_labs_title)) },
            leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Labs())),
            onClick = onOpenLabs,
        )
    }
    ListItem(
        content = { Text(stringResource(id = CommonStrings.common_about)) },
        leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Info())),
        onClick = onOpenAbout,
    )
    // Put developer settings at the end, so nothing bad happens if the user clicks 8 times to enable the entry
    AnimatedVisibility(
        visible = state.showDeveloperSettings,
    ) {
        DeveloperPreferencesView(onOpenDeveloperSettings)
    }
}

@Composable
private fun ColumnScope.Footer(
    version: String,
    onClick: (() -> Unit)?,
) {
    Text(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .clickable(enabled = onClick != null, onClick = onClick ?: {})
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        textAlign = TextAlign.Center,
        text = version,
        style = ElementTheme.typography.fontBodySmRegular,
        color = ElementTheme.colors.textSecondary,
    )
}

@Composable
private fun DeveloperPreferencesView(onOpenDeveloperSettings: () -> Unit) {
    ListItem(
        content = { Text(stringResource(id = CommonStrings.common_developer_options)) },
        leadingContent = ListItemContent.Icon(IconSource.Vector(CompoundIcons.Code())),
        onClick = onOpenDeveloperSettings
    )
}

@PreviewWithLargeHeight
@Composable
internal fun PreferencesRootViewLightPreview(@PreviewParameter(PreferencesRootStatePreviewParam::class) state: PreferencesRootState) =
    ElementPreviewLight(
        drawableFallbackForImages = CommonDrawables.sample_avatar,
    ) { ContentToPreview(state) }

@PreviewWithLargeHeight
@Composable
internal fun PreferencesRootViewDarkPreview(@PreviewParameter(PreferencesRootStatePreviewParam::class) state: PreferencesRootState) =
    ElementPreviewDark(
        drawableFallbackForImages = CommonDrawables.sample_avatar,
    ) { ContentToPreview(state) }

@ExcludeFromCoverage
@Composable
private fun ContentToPreview(state: PreferencesRootState) {
    PreferencesRootView(
        state = state,
        emojiPickerRenderer = NoOpEmojiPickerRenderer,
        onBackClick = {},
        onAddAccountClick = {},
        onSwitchToSession = {},
        onOpenAnalytics = {},
        onOpenDeveloperSettings = {},
        onOpenLocationSettings = {},
        onOpenMediaSettings = {},
        onOpenLabs = {},
        onOpenAbout = {},
        onOpenMessageTextSize = {},
        onOpenLockScreenSettings = {},
        onEditProfileClick = {},
        onSecureBackupClick = {},
        onManageAccountClick = {},
        onLinkNewDeviceClick = {},
        onOpenRageShake = {},
        onModerationAndSafetyClick = {},
        onOpenNotificationSettings = {},
        onSignOutClick = {},
        onDeactivateClick = {},
    )
}

@Composable
private fun EmergencyWipeItem(onConfirm: () -> Unit) {
    var showConfirmation by remember { mutableStateOf(false) }
    ListItem(
        content = { Text(stringResource(id = R.string.screen_tema_wipe_title)) },
        supportingContent = { Text(stringResource(id = R.string.screen_tema_wipe_subtitle)) },
        leadingContent = temaSettingIcon(CompoundIcons.Warning(), TemaSettingColor.Danger),
        style = ListItemStyle.Destructive,
        onClick = { showConfirmation = true },
    )
    if (showConfirmation) {
        ConfirmationDialog(
            title = stringResource(id = R.string.screen_tema_wipe_title),
            content = stringResource(id = R.string.screen_tema_wipe_message),
            submitText = stringResource(id = R.string.screen_tema_wipe_action),
            destructiveSubmit = true,
            onSubmitClick = {
                showConfirmation = false
                onConfirm()
            },
            onDismiss = { showConfirmation = false },
        )
    }
}

@Composable
private fun HiddenChatsCodeItem(
    hasCode: Boolean,
    onSetCode: (String?) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    ListItem(
        content = { Text(stringResource(id = R.string.screen_tema_hidden_chats_title)) },
        supportingContent = {
            Text(stringResource(id = if (hasCode) R.string.screen_tema_hidden_chats_on else R.string.screen_tema_hidden_chats_off))
        },
        leadingContent = temaSettingIcon(CompoundIcons.VisibilityOff(), TemaSettingColor.Privacy),
        onClick = { showDialog = true },
    )
    if (showDialog) {
        TextFieldDialog(
            title = stringResource(id = R.string.screen_tema_hidden_chats_title),
            content = stringResource(id = R.string.screen_tema_hidden_chats_message),
            value = "",
            placeholder = null,
            validation = { it == null || it.isEmpty() || it.trim().length >= 4 },
            onValidationErrorMessage = stringResource(id = R.string.screen_tema_hidden_chats_error),
            onSubmit = {
                showDialog = false
                onSetCode(it.ifBlank { null })
            },
            onDismissRequest = { showDialog = false },
        )
    }
}

@Composable
private fun TemaLookItems() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var dialog by remember { mutableStateOf<String?>(null) }
    ListItem(
        content = { Text(stringResource(id = R.string.screen_tema_look_title)) },
        supportingContent = { Text(TemaLook.accent.name) },
        leadingContent = temaSettingIcon(CompoundIcons.Theme(), TemaSettingColor.Look),
        onClick = { dialog = "look" },
    )
    ListItem(
        content = { Text(stringResource(id = R.string.screen_tema_wallpaper_title)) },
        supportingContent = { Text(TemaLook.wallpapers[TemaLook.wallpaperIndex].name) },
        leadingContent = temaSettingIcon(CompoundIcons.Image(), TemaSettingColor.Look),
        onClick = { dialog = "wallpaper" },
    )
    when (dialog) {
        "look" -> TemaLookDialog(onDismiss = { dialog = null })
        "wallpaper" -> SingleSelectionDialog(
            title = stringResource(id = R.string.screen_tema_wallpaper_title),
            options = TemaLook.wallpapers.map { ListOption(it.name) }.toImmutableList(),
            initialSelection = TemaLook.wallpaperIndex,
            onSelectOption = {
                TemaLook.setWallpaper(context, it)
                dialog = null
            },
            onDismissRequest = { dialog = null },
        )
    }
}

/** TEMA: a small grey section title in the settings list. */
@Composable
private fun TemaSection(title: Int, expanded: Boolean? = null, onClick: (() -> Unit)? = null) {
    HorizontalDivider(
        thickness = 8.dp,
        color = ElementTheme.colors.bgSubtleSecondary,
    )
    val text = stringResource(id = title) + when (expanded) {
        null -> ""
        true -> "  ˄"
        false -> "  ˅"
    }
    Text(
        text = text,
        style = ElementTheme.typography.fontBodySmMedium,
        color = ElementTheme.colors.textSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = if (onClick != null) 14.dp else 4.dp),
    )
}
