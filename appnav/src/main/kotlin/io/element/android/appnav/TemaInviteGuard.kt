/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.appnav

import dev.zacsweers.metro.Inject
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.roomlist.RoomSummary
import io.element.android.libraries.matrix.api.tema.TemaAppeals
import io.element.android.libraries.matrix.api.tema.TemaInvites
import io.element.android.libraries.matrix.api.tema.TemaProfile
import io.element.android.libraries.matrix.api.tema.TemaStories
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * TEMA: direct-chat invites are accepted only when they come from one of this user's one-time links.
 * - Invite with a valid, unused secret: joined right away, and the secret is used up.
 * - Direct-chat invite without a valid secret, from someone this user has no chat with: declined.
 * - Direct chat from someone who found this user by @username, phone or QR code: joined, if this user can be found.
 * - Stories of a contact: joined right away.
 * - Group and channel invites are left to the user.
 */
@Inject
class TemaInviteGuard(
    private val matrixClient: MatrixClient,
) {
    private var job: Job? = null
    private val handled = mutableSetOf<RoomId>()

    fun start(coroutineScope: CoroutineScope) {
        if (job?.isActive == true) return
        job = coroutineScope.launch {
            matrixClient.roomListService.allRooms.summaries.collect { summaries ->
                summaries
                    .filter { it.info.currentUserMembership == CurrentUserMembership.INVITED && it.roomId !in handled }
                    .forEach { summary ->
                        handled += summary.roomId
                        try {
                            handleInvite(summary)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.w(e, "TEMA invite guard failed for ${summary.roomId}")
                        }
                    }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun handleInvite(summary: RoomSummary) {
        val info = summary.info
        val secret = info.topic?.takeIf { it.startsWith(TemaInvites.TOPIC_PREFIX) }?.removePrefix(TemaInvites.TOPIC_PREFIX)
        when {
            secret != null && TemaInvites.consume(matrixClient, secret) -> {
                Timber.d("TEMA: accepting invite ${summary.roomId} from a one-time link")
                matrixClient.joinRoom(summary.roomId)
                    .onSuccess {
                        matrixClient.getJoinedRoom(summary.roomId)?.use { room -> room.setTopic("") }
                    }
            }
            info.isDirect && info.topic == TemaProfile.FOUND_TOPIC && TemaProfile.hasProfile(matrixClient) -> {
                Timber.d("TEMA: accepting invite ${summary.roomId} from someone who found this user")
                matrixClient.joinRoom(summary.roomId)
                    .onSuccess {
                        matrixClient.getJoinedRoom(summary.roomId)?.use { room -> room.setTopic("") }
                    }
            }
            info.topic == TemaStories.TOPIC -> {
                // Stories of a contact: join quietly, they never show up in the chat list.
                val inviterId = info.inviter?.userId
                val isContact = inviterId != null && matrixClient.findDM(inviterId).getOrNull() != null
                if (isContact) {
                    matrixClient.joinRoom(summary.roomId)
                        .onSuccess { matrixClient.notificationSettingsService.muteRoom(summary.roomId) }
                } else {
                    matrixClient.getRoom(summary.roomId)?.use { room -> room.leave() }
                }
            }
            info.topic == TemaAppeals.TOPIC -> {
                // An appeal to the makers of TEMA: the support account takes it on its own.
                if (TemaAppeals.isSupport(matrixClient)) {
                    Timber.d("TEMA: support account joins appeal ${summary.roomId}")
                    matrixClient.joinRoom(summary.roomId)
                }
            }
            info.isDirect -> {
                val inviterId = info.inviter?.userId
                val existingDm = inviterId?.let { matrixClient.findDM(it).getOrNull() }
                val knownContact = existingDm != null && existingDm != summary.roomId
                if (!knownContact) {
                    Timber.d("TEMA: declining direct invite ${summary.roomId} without a valid link")
                    matrixClient.getRoom(summary.roomId)?.use { room -> room.leave() }
                }
            }
            else -> Unit
        }
    }
}
