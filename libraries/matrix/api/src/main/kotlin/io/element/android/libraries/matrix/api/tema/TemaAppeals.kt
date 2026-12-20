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
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.room.JoinedRoom
import io.element.android.libraries.matrix.api.room.RoomInfo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.time.Duration.Companion.seconds

/**
 * TEMA: appeals to the makers of TEMA («Написать создателям»).
 *
 * Every appeal is its own private, encrypted room between the user and the support account (@support on the same server),
 * marked by its topic. Its kind, status and device sit in a [STATE_TYPE] state event; the text and the screenshot are
 * ordinary (encrypted) messages, so both sides can go on writing. These rooms never appear in the chat list: the user
 * sees them in «Мои обращения», the support account in «Обращения пользователей». The support account joins them
 * on its own and may change their status.
 */
object TemaAppeals {
    const val TOPIC = "tema-appeal"
    const val ROOM_NAME = "Обращение в TEMA"
    const val STATE_TYPE = "kg.tema.appeal"
    private const val SUPPORT_LOCALPART = "support"

    enum class Kind(val value: String) { Bug("bug"), Idea("idea") }

    enum class Status(val value: String) { New("new"), InWork("work"), Done("done") }

    data class Appeal(
        val roomId: RoomId,
        val kind: Kind,
        val status: Status,
        val device: String,
        val createdAt: Long,
        /** The user who wrote it (for the support account), or the support account (for the user). */
        val otherName: String,
        val unread: Boolean,
    )

    fun supportUserId(client: MatrixClient): UserId = UserId("@$SUPPORT_LOCALPART:${client.sessionId.domainName}")

    fun isSupport(client: MatrixClient): Boolean = client.sessionId == supportUserId(client)

    fun isAppealRoom(info: RoomInfo): Boolean = info.topic == TOPIC

    /** The appeals this account is in, newest first. */
    suspend fun list(client: MatrixClient): Result<List<Appeal>> = runCatching {
        val summaries = withTimeoutOrNull(5.seconds) { client.roomListService.allRooms.summaries.first() }.orEmpty()
        val infos = summaries.map { it.info }.filter { isAppealRoom(it) && it.currentUserMembership == CurrentUserMembership.JOINED }
        coroutineScope {
            infos.map { info ->
                async {
                    val state = readState(client, info.id)
                    val other = info.heroes.firstOrNull { it.userId != client.sessionId }
                    Appeal(
                        roomId = info.id,
                        kind = Kind.entries.firstOrNull { it.value == state.optString("type") } ?: Kind.Bug,
                        status = Status.entries.firstOrNull { it.value == state.optString("status") } ?: Status.New,
                        device = state.optString("device"),
                        createdAt = state.optLong("createdAt"),
                        otherName = other?.displayName?.takeIf { it.isNotBlank() } ?: other?.userId?.extractedDisplayName.orEmpty(),
                        unread = info.numUnreadMessages > 0 || info.numUnreadNotifications > 0,
                    )
                }
            }.awaitAll()
        }.sortedByDescending { it.createdAt }
    }

    /** Opens a new appeal: the room, with the support account invited. Returns the room once this device can send in it. */
    suspend fun create(client: MatrixClient, kind: Kind, device: String): Result<JoinedRoom> = runCatching {
        val support = supportUserId(client)
        val body = JSONObject()
            .put("preset", "private_chat")
            .put("name", ROOM_NAME)
            .put("topic", TOPIC)
            .put("invite", JSONArray().put(support.value))
            .put(
                "initial_state",
                JSONArray()
                    .put(JSONObject().put("type", "m.room.encryption").put("state_key", "").put("content", JSONObject().put("algorithm", "m.megolm.v1.aes-sha2")))
                    .put(
                        JSONObject().put("type", STATE_TYPE).put("state_key", "").put(
                            "content",
                            JSONObject()
                                .put("type", kind.value)
                                .put("status", Status.New.value)
                                .put("device", device)
                                .put("createdAt", System.currentTimeMillis()),
                        )
                    ),
            )
            // Anyone in the room (that is, the support account too) may change the status.
            .put("power_level_content_override", JSONObject().put("events", JSONObject().put(STATE_TYPE, 0)))
        val response = client.temaRawRequest("POST", "/_matrix/client/v3/createRoom", body.toString()).getOrThrow()
        val roomId = RoomId(JSONObject(response).getString("room_id"))
        repeat(40) {
            client.getJoinedRoom(roomId)?.let { return@runCatching it }
            delay(500)
        }
        error("The appeal room did not come through the sync")
    }

    suspend fun setStatus(client: MatrixClient, roomId: RoomId, status: Status): Result<Unit> = runCatching {
        val content = readState(client, roomId).put("status", status.value)
        client.temaRawRequest("PUT", "/_matrix/client/v3/rooms/${roomId.value.enc()}/state/$STATE_TYPE/", content.toString()).getOrThrow()
    }

    suspend fun status(client: MatrixClient, roomId: RoomId): Pair<Kind, Status>? = runCatching {
        val state = readState(client, roomId)
        (Kind.entries.firstOrNull { it.value == state.optString("type") } ?: Kind.Bug) to
            (Status.entries.firstOrNull { it.value == state.optString("status") } ?: Status.New)
    }.getOrNull()

    private suspend fun readState(client: MatrixClient, roomId: RoomId): JSONObject =
        client.temaRawRequest("GET", "/_matrix/client/v3/rooms/${roomId.value.enc()}/state/$STATE_TYPE/")
            .map { JSONObject(it.ifBlank { "{}" }) }
            .getOrElse { if (it.message?.startsWith("HTTP 404") == true) JSONObject() else throw it }

    private fun String.enc(): String = URLEncoder.encode(this, "UTF-8").replace("+", "%20")
}
