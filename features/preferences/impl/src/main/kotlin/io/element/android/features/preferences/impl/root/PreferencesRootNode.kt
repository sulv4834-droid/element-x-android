/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.preferences.impl.root

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.element.android.libraries.preferences.api.store.ScreenSecurityStore
import io.element.android.libraries.preferences.api.store.HiddenRoomsStore
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import com.bumble.appyx.core.modality.BuildContext
import com.bumble.appyx.core.node.Node
import com.bumble.appyx.core.plugin.Plugin
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedInject
import io.element.android.annotations.ContributesNode
import io.element.android.compound.theme.ElementTheme
import io.element.android.features.lockscreen.api.EmergencyWipe
import io.element.android.features.preferences.impl.account.PreferencesAccountCallback
import io.element.android.libraries.androidutils.browser.openUrlInChromeCustomTab
import io.element.android.libraries.architecture.callback
import io.element.android.libraries.di.SessionScope
import io.element.android.libraries.emoji.api.picker.EmojiPickerRenderer
import io.element.android.libraries.matrix.api.core.SessionId

@ContributesNode(SessionScope::class)
@AssistedInject
class PreferencesRootNode(
    @Assisted buildContext: BuildContext,
    @Assisted plugins: List<Plugin>,
    private val presenter: PreferencesRootPresenter,
    private val emojiPickerRenderer: EmojiPickerRenderer,
    private val emergencyWipe: EmergencyWipe,
    private val screenSecurityStore: ScreenSecurityStore,
    private val hiddenRoomsStore: HiddenRoomsStore,
    private val matrixClient: io.element.android.libraries.matrix.api.MatrixClient,
    private val mediaSenderRoomFactory: io.element.android.libraries.mediaupload.api.MediaSenderRoomFactory,
) : Node(buildContext, plugins = plugins) {
    interface Callback : PreferencesAccountCallback, Plugin {
        fun navigateToAddAccount()
        fun navigateToSession(sessionId: SessionId)
        fun navigateToAnalyticsSettings()
        fun navigateToAbout()
        fun navigateToDeveloperSettings()
        fun navigateToMessageTextSize()
        fun navigateToLockScreenSettings()
        fun navigateToMediaSettings()
        fun navigateToLocationSettings()
        fun navigateToLabs()
        fun navigateToCallHistory()
        fun navigateToRoom(roomId: io.element.android.libraries.matrix.api.core.RoomId) {}
    }

    private val callback: Callback = callback()

    private fun onManageAccountClick(
        activity: Activity,
        url: String?,
        isDark: Boolean,
    ) {
        url?.let {
            activity.openUrlInChromeCustomTab(
                null,
                darkTheme = isDark,
                url = it
            )
        }
    }

    @Composable
    override fun View(modifier: Modifier) {
        val state = presenter.present()
        val isScreenshotBlocked by remember { screenSecurityStore.isScreenshotBlockedFlow() }.collectAsState(initial = false)
        val hasHiddenChatsCode by remember { hiddenRoomsStore.hasSecretCodeFlow() }.collectAsState(initial = false)
        val coroutineScope = rememberCoroutineScope()
        val activity = requireNotNull(LocalActivity.current)
        val isDark = ElementTheme.isLightTheme.not()
        // TEMA: appeals to the makers of TEMA.
        val isSupport = remember { io.element.android.libraries.matrix.api.tema.TemaAppeals.isSupport(matrixClient) }
        var appealsDialog by remember { mutableStateOf<String?>(null) }
        var hasMyAppeals by remember { mutableStateOf(false) }
        LaunchedEffect(appealsDialog) {
            if (appealsDialog == null && !isSupport) {
                hasMyAppeals = io.element.android.libraries.matrix.api.tema.TemaAppeals.list(matrixClient).getOrNull().orEmpty().isNotEmpty()
            }
        }

        PreferencesRootView(
            state = state,
            emojiPickerRenderer = emojiPickerRenderer,
            modifier = modifier,
            onBackClick = this::navigateUp,
            onAddAccountClick = callback::navigateToAddAccount,
            onSwitchToSession = callback::navigateToSession,
            onOpenAnalytics = callback::navigateToAnalyticsSettings,
            onOpenAbout = callback::navigateToAbout,
            onOpenDeveloperSettings = callback::navigateToDeveloperSettings,
            onOpenMediaSettings = callback::navigateToMediaSettings,
            onOpenLocationSettings = callback::navigateToLocationSettings,
            onOpenLabs = callback::navigateToLabs,
            onOpenMessageTextSize = callback::navigateToMessageTextSize,
            onOpenLockScreenSettings = callback::navigateToLockScreenSettings,
            onOpenRageShake = callback::navigateToBugReport,
            onSecureBackupClick = callback::navigateToSecureBackup,
            onModerationAndSafetyClick = callback::navigateToModerationAndSafety,
            onLinkNewDeviceClick = callback::navigateToLinkNewDevice,
            onManageAccountClick = { onManageAccountClick(activity, it, isDark) },
            onOpenNotificationSettings = callback::navigateToNotificationSettings,
            onEditProfileClick = callback::navigateToUserProfile,
            onSignOutClick = callback::startSignOutFlow,
            onDeactivateClick = callback::startAccountDeactivationFlow,
            onEmergencyWipeClick = emergencyWipe::wipe,
            onOpenCallHistory = callback::navigateToCallHistory,
            isScreenshotBlocked = isScreenshotBlocked,
            onScreenshotBlockedChange = { blocked -> coroutineScope.launch { screenSecurityStore.setScreenshotBlocked(blocked) } },
            hasHiddenChatsCode = hasHiddenChatsCode,
            onSetHiddenChatsCode = { code -> coroutineScope.launch { hiddenRoomsStore.setSecretCode(code) } },
            temaSearchSettings = { io.element.android.libraries.matrix.ui.tema.TemaSearchSettings(matrixClient) },
            isSupportAccount = isSupport,
            hasMyAppeals = hasMyAppeals,
            onWriteToMakers = { appealsDialog = "form" },
            onOpenMyAppeals = { appealsDialog = "list" },
            onOpenSupportAppeals = { appealsDialog = "list" },
        )
        when (appealsDialog) {
            "form" -> TemaAppealFormDialog(
                client = matrixClient,
                mediaSenderRoomFactory = mediaSenderRoomFactory,
                version = state.version,
                onDismiss = { appealsDialog = null },
                onSent = { appealsDialog = null },
            )
            "list" -> TemaAppealListDialog(
                client = matrixClient,
                isSupport = isSupport,
                onOpen = { roomId ->
                    appealsDialog = null
                    callback.navigateToRoom(roomId)
                },
                onDismiss = { appealsDialog = null },
            )
        }
    }
}
