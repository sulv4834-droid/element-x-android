/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.startchat.impl.root

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.bumble.appyx.core.lifecycle.subscribe
import com.bumble.appyx.core.modality.BuildContext
import com.bumble.appyx.core.node.Node
import com.bumble.appyx.core.plugin.Plugin
import com.bumble.appyx.core.plugin.plugins
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedInject
import im.vector.app.features.analytics.plan.MobileScreen
import io.element.android.annotations.ContributesNode
import io.element.android.features.startchat.impl.R
import io.element.android.features.startchat.impl.StartChatNavigator
import io.element.android.libraries.deeplink.api.usecase.InviteFriendsUseCase
import io.element.android.libraries.di.SessionScope
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.toRoomIdOrAlias
import io.element.android.libraries.matrix.api.tema.TemaInvites
import io.element.android.services.analytics.api.AnalyticsService
import kotlinx.coroutines.launch
import timber.log.Timber

@ContributesNode(SessionScope::class)
@AssistedInject
class StartChatNode(
    @Assisted buildContext: BuildContext,
    @Assisted plugins: List<Plugin>,
    private val presenter: StartChatPresenter,
    private val analyticsService: AnalyticsService,
    private val inviteFriendsUseCase: InviteFriendsUseCase,
    private val matrixClient: MatrixClient,
) : Node(buildContext, plugins = plugins) {
    private val navigator = plugins<StartChatNavigator>().first()

    init {
        lifecycle.subscribe(
            onResume = { analyticsService.screen(MobileScreen(screenName = MobileScreen.ScreenName.StartChat)) }
        )
    }

    @Composable
    override fun View(modifier: Modifier) {
        val state = presenter.present()
        val activity = requireNotNull(LocalActivity.current)
        var showFindPeople by remember { mutableStateOf(false) }
        StartChatView(
            state = state,
            modifier = modifier,
            onCloseClick = this::navigateUp,
            onNewRoomClick = navigator::onCreateNewRoom,
            onOpenDM = {
                navigator.onRoomCreated(roomIdOrAlias = it.toRoomIdOrAlias(), serverNames = emptyList())
            },
            onJoinByAddressClick = navigator::onShowJoinRoomByAddress,
            onInviteFriendsClick = { shareTemaLink(activity) },
            onAddByLink = { text -> addByLink(activity, text) },
            onRoomDirectorySearchClick = navigator::onOpenRoomDirectory,
            onFindPeopleClick = { showFindPeople = true },
        )
        if (showFindPeople) {
            TemaFindPeopleDialog(
                client = matrixClient,
                onOpenRoom = { roomId ->
                    showFindPeople = false
                    navigator.onRoomCreated(roomIdOrAlias = roomId.toRoomIdOrAlias(), serverNames = emptyList())
                },
                onInviteFriends = { shareTemaLink(activity) },
                onDismiss = { showFindPeople = false },
            )
        }
    }

    @Suppress("unused")
    private fun invitePeople(activity: Activity) {
        inviteFriendsUseCase.execute(activity)
    }

    /** TEMA: makes a new one-time link and opens the share sheet with it. */
    private fun shareTemaLink(activity: Activity) {
        lifecycleScope.launch {
            TemaInvites.createLink(matrixClient)
                .onSuccess { link ->
                    val intent = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, activity.getString(R.string.screen_tema_invite_share_text, link))
                    activity.startActivity(Intent.createChooser(intent, null))
                }
                .onFailure {
                    Timber.e(it, "TEMA: could not create an invite link")
                    Toast.makeText(activity, activity.getString(R.string.screen_tema_link_failed), Toast.LENGTH_SHORT).show()
                }
        }
    }

    /** TEMA: opens a one-time link a friend sent: starts the chat with them. */
    private fun addByLink(activity: Activity, text: String) {
        val link = TemaInvites.parse(text, matrixClient.userIdServerName())
        if (link == null) {
            Toast.makeText(activity, activity.getString(R.string.screen_tema_link_invalid), Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            TemaInvites.accept(matrixClient, link)
                .onSuccess { roomId -> navigator.onRoomCreated(roomIdOrAlias = roomId.toRoomIdOrAlias(), serverNames = emptyList()) }
                .onFailure {
                    Timber.e(it, "TEMA: could not open the invite link")
                    Toast.makeText(activity, activity.getString(R.string.screen_tema_link_failed), Toast.LENGTH_SHORT).show()
                }
        }
    }
}
