/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.api.tema

import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.createroom.CreateRoomParameters
import io.element.android.libraries.matrix.api.createroom.RoomPreset
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.room.RoomInfo
import io.element.android.libraries.matrix.api.room.history.RoomHistoryVisibility
import io.element.android.libraries.matrix.api.roomdirectory.RoomVisibility
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * TEMA stories.
 *
 * Every user who posts a story owns one private, encrypted room marked by its topic. Their contacts (the people they
 * have a direct chat with) are invited to it and join automatically. A story is a photo sent in that room; it is shown
 * for 24 hours and then deleted for everyone by its author's app. These rooms never appear in the chat list.
 */
object TemaStories {
    const val TOPIC = "tema-stories"
    const val ROOM_NAME = "TEMA Stories"
    const val LIFETIME_MILLIS = 24 * 60 * 60 * 1000L

    fun isStoriesRoom(info: RoomInfo): Boolean = info.topic == TOPIC

    /** All the stories rooms this user is in (their own and their contacts'). */
    suspend fun joinedStoriesRooms(client: MatrixClient): List<RoomInfo> {
        val summaries = withTimeoutOrNull(5.seconds) { client.roomListService.allRooms.summaries.first() }.orEmpty()
        return summaries
            .map { it.info }
            .filter { isStoriesRoom(it) && it.currentUserMembership == CurrentUserMembership.JOINED }
    }

    /** The people this user has a direct chat with. */
    suspend fun contacts(client: MatrixClient): List<UserId> {
        val summaries = withTimeoutOrNull(5.seconds) { client.roomListService.allRooms.summaries.first() }.orEmpty()
        return summaries
            .map { it.info }
            .filter { it.isDm && it.currentUserMembership == CurrentUserMembership.JOINED && !isStoriesRoom(it) }
            .mapNotNull { info -> info.heroes.firstOrNull()?.userId }
            .filter { it != client.sessionId }
            .distinct()
    }

    /** This user's own stories room, created the first time it is needed; contacts are (re)invited every time. */
    suspend fun ownRoom(client: MatrixClient): Result<RoomId> = runCatching {
        val existing = joinedStoriesRooms(client).firstOrNull { client.sessionId in it.creators }
        val contacts = contacts(client)
        val roomId = existing?.id ?: client.createRoom(
            CreateRoomParameters(
                name = ROOM_NAME,
                topic = TOPIC,
                isEncrypted = true,
                isDirect = false,
                visibility = RoomVisibility.Private,
                preset = RoomPreset.PRIVATE_CHAT,
                historyVisibilityOverride = RoomHistoryVisibility.Shared,
                invite = contacts,
            )
        ).getOrThrow().also { newRoomId ->
            // Posting a story should not ring the author's own phone.
            client.notificationSettingsService.muteRoom(newRoomId)
        }
        if (existing != null) {
            // New contacts since the room was made: invite them too. Inviting someone already in the room just fails.
            client.getJoinedRoom(roomId)?.use { room ->
                contacts.forEach { userId -> room.inviteUserById(userId) }
            }
        }
        roomId
    }
}
