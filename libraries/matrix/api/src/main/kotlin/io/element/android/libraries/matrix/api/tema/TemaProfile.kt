/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.api.tema

import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomAlias
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.createroom.CreateRoomParameters
import io.element.android.libraries.matrix.api.createroom.RoomPreset
import io.element.android.libraries.matrix.api.room.history.RoomHistoryVisibility
import io.element.android.libraries.matrix.api.roomdirectory.RoomVisibility
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Optional

/**
 * TEMA: people search by @username, phone number and QR code, without custom server code.
 *
 * - Each user who sets a @username or a phone gets a small "profile room" that nobody joins.
 *   Its alias `#u.<username>:<server>` makes the username unique on the server.
 *   Its topic `tema-profile @mxid ph:<hash>` says whose it is and carries a hash of the phone number.
 * - "Can be found in search" on: the room is listed in the server's room directory, so others find it.
 *   Off: it is not listed; only the QR code (which carries the user id) still leads to the person.
 * - The settings live in the account data `io.tema.profile`.
 */
object TemaProfile {
    const val ACCOUNT_DATA_TYPE = "io.tema.profile"
    const val TOPIC_PREFIX = "tema-profile "
    const val FOUND_TOPIC = "tema-found"

    /** Name of the profile room; such rooms never show up in the chat list. */
    const val ROOM_NAME = "TEMA Profile"
    private const val ALIAS_PREFIX = "u."
    private const val QR_PATH = "/tema/u/"
    private val usernameRegex = Regex("^[a-z0-9_]{5,32}$")
    private val qrRegex = Regex("""/tema/u/([a-z0-9_]{5,32})#([a-z0-9._=\-/]+)""")

    data class Settings(
        val roomId: RoomId? = null,
        val username: String? = null,
        val phone: String? = null,
        val discoverable: Boolean = true,
    )

    data class Person(val userId: UserId, val username: String?, val phoneHash: String?)

    sealed interface UsernameCheck {
        data object Ok : UsernameCheck
        data object Invalid : UsernameCheck
        data object Taken : UsernameCheck
    }

    fun normalizeUsername(text: String) = text.trim().lowercase().removePrefix("@")

    fun isValidUsername(username: String) = usernameRegex.matches(username)

    /** Digits only, so "+996 555 12-34-56" and "+996555123456" match. A local 0... number is read as Kyrgyz (+996). */
    fun normalizePhone(phone: String): String? {
        var digits = phone.filter { it.isDigit() }
        if (digits.startsWith("0") && digits.length == 10) digits = "996" + digits.drop(1)
        return digits.takeIf { it.length >= 9 }
    }

    fun phoneHash(phone: String): String? {
        val digits = normalizePhone(phone) ?: return null
        val bytes = MessageDigest.getInstance("SHA-256").digest("tema:$digits".toByteArray())
        return bytes.take(10).joinToString("") { "%02x".format(it) }
    }

    suspend fun load(client: MatrixClient): Settings {
        val content = client.getAccountData(ACCOUNT_DATA_TYPE).getOrNull() ?: return Settings()
        return runCatching {
            val json = JSONObject(content)
            Settings(
                roomId = json.optString("room").takeIf { it.isNotBlank() }?.let(::RoomId),
                username = json.optString("username").takeIf { it.isNotBlank() },
                phone = json.optString("phone").takeIf { it.isNotBlank() },
                discoverable = json.optBoolean("discoverable", true),
            )
        }.getOrDefault(Settings())
    }

    /** Whether this user can be reached by search or QR code (and so accepts direct chats from anyone). */
    suspend fun hasProfile(client: MatrixClient): Boolean {
        val settings = load(client)
        return settings.roomId != null && (settings.username != null || settings.phone != null)
    }

    suspend fun checkUsername(client: MatrixClient, username: String): UsernameCheck {
        if (!isValidUsername(username)) return UsernameCheck.Invalid
        val ownRoom = load(client).roomId
        val resolved = client.resolveRoomAlias(alias(client, username)).getOrNull()
        val takenBy = resolved?.orElse(null)?.roomId
        return if (takenBy != null && takenBy != ownRoom) UsernameCheck.Taken else UsernameCheck.Ok
    }

    /** Saves the new settings and updates the profile room to match. */
    suspend fun save(client: MatrixClient, wanted: Settings): Result<Settings> = runCatching {
        val current = load(client)
        val username = wanted.username?.let(::normalizeUsername)?.takeIf { it.isNotBlank() }
        if (username != null && checkUsername(client, username) != UsernameCheck.Ok) error("Username not available")
        val topic = topic(client.sessionId, wanted.phone)
        val hasSomethingToFind = username != null || !wanted.phone.isNullOrBlank()
        val visibility = if (wanted.discoverable && hasSomethingToFind) RoomVisibility.Public else RoomVisibility.Private
        val roomId = current.roomId ?: client.createRoom(
            CreateRoomParameters(
                name = ROOM_NAME,
                topic = topic,
                isEncrypted = false,
                visibility = visibility,
                preset = RoomPreset.PRIVATE_CHAT,
                historyVisibilityOverride = RoomHistoryVisibility.Joined,
                roomAliasName = username?.let { Optional.of(ALIAS_PREFIX + it) } ?: Optional.empty(),
            )
        ).getOrThrow().also { client.notificationSettingsService.muteRoom(it) }
        if (current.roomId != null) {
            client.getJoinedRoom(roomId)?.use { room ->
                if (username != current.username) {
                    val newAlias = username?.let { alias(client, it) }
                    if (newAlias != null && room.publishRoomAliasInRoomDirectory(newAlias).getOrThrow().not()) error("Username not available")
                    current.username?.let { old -> room.removeRoomAliasFromRoomDirectory(alias(client, old)) }
                    room.updateCanonicalAlias(newAlias, emptyList())
                }
                room.setTopic(topic)
                room.updateRoomVisibility(visibility)
            } ?: error("Profile room not found")
        }
        val saved = Settings(roomId = roomId, username = username, phone = wanted.phone?.takeIf { it.isNotBlank() }, discoverable = wanted.discoverable)
        val json = JSONObject()
            .put("room", roomId.value)
            .put("username", saved.username ?: "")
            .put("phone", saved.phone ?: "")
            .put("discoverable", saved.discoverable)
        client.setAccountData(ACCOUNT_DATA_TYPE, json.toString()).getOrThrow()
        saved
    }

    /** Everybody on the server who can be found in search. */
    suspend fun listPeople(client: MatrixClient): List<Person> {
        val scope = CoroutineScope(currentCoroutineContext() + SupervisorJob())
        val rooms = try {
            val list = client.roomDirectoryService.createRoomDirectoryList(scope)
            list.filter(filter = null, batchSize = 100, viaServerName = null).getOrThrow()
            // The list reports "nothing more to load" as soon as the request returns, before its rooms arrive,
            // so wait for the rooms themselves; an empty directory just waits out the timeout.
            var result = withTimeoutOrNull(6_000) { list.state.first { it.items.isNotEmpty() } }
                ?: withTimeoutOrNull(1_000) { list.state.first() }
            var pages = 0
            while (result != null && result.hasMoreToLoad && pages++ < 20) {
                val before = result.items.size
                list.loadMore()
                result = withTimeoutOrNull(10_000) { list.state.first { it.items.size > before || !it.hasMoreToLoad } } ?: result
                if (result.items.size == before) break
            }
            result?.items.orEmpty()
        } finally {
            scope.cancel()
        }
        return rooms.mapNotNull { room ->
            val topic = room.topic?.takeIf { it.startsWith(TOPIC_PREFIX) } ?: return@mapNotNull null
            val parts = topic.removePrefix(TOPIC_PREFIX).split(" ")
            val userId = runCatching { UserId(parts.first()) }.getOrNull() ?: return@mapNotNull null
            if (userId == client.sessionId) return@mapNotNull null
            Person(
                userId = userId,
                username = room.alias?.value?.removePrefix("#$ALIAS_PREFIX")?.substringBefore(":"),
                phoneHash = parts.firstOrNull { it.startsWith("ph:") }?.removePrefix("ph:"),
            )
        }
    }

    suspend fun searchByUsername(client: MatrixClient, query: String): List<Person> {
        val q = normalizeUsername(query)
        if (q.length < 2) return emptyList()
        return listPeople(client).filter { it.username?.contains(q) == true }
    }

    /** People whose phone number is one of [phones]. Returns each match with the phone it matched. */
    suspend fun searchByPhones(client: MatrixClient, phones: Collection<String>): Map<String, Person> {
        val byHash = phones.mapNotNull { phone -> phoneHash(phone)?.let { it to phone } }.toMap()
        return listPeople(client).mapNotNull { person -> person.phoneHash?.let { byHash[it] }?.let { it to person } }.toMap()
    }

    /** The content of this user's QR code, or null while they have no @username. */
    fun qrContent(client: MatrixClient, username: String?): String? {
        username ?: return null
        val localpart = client.sessionId.value.removePrefix("@").substringBefore(":")
        return "https://${client.userIdServerName()}$QR_PATH$username#$localpart"
    }

    /** Reads a TEMA QR code: the user id and @username in it. */
    fun parseQr(text: String, serverName: String): Person? {
        val match = qrRegex.find(text) ?: return null
        val userId = runCatching { UserId("@${match.groupValues[2]}:$serverName") }.getOrNull() ?: return null
        return Person(userId = userId, username = match.groupValues[1], phoneHash = null)
    }

    /** Opens a direct chat with someone found in search or by QR code. */
    suspend fun startChat(client: MatrixClient, userId: UserId): Result<RoomId> {
        client.findDM(userId).getOrNull()?.let { return Result.success(it) }
        return client.createRoom(
            CreateRoomParameters(
                name = null,
                topic = FOUND_TOPIC,
                isEncrypted = true,
                isDirect = true,
                visibility = RoomVisibility.Private,
                preset = RoomPreset.TRUSTED_PRIVATE_CHAT,
                historyVisibilityOverride = RoomHistoryVisibility.Invited,
                invite = listOf(userId),
            )
        )
    }

    private fun alias(client: MatrixClient, username: String) = RoomAlias("#$ALIAS_PREFIX$username:${client.userIdServerName()}")

    private fun topic(userId: UserId, phone: String?) = buildString {
        append(TOPIC_PREFIX).append(userId.value)
        phone?.let(::phoneHash)?.let { append(" ph:").append(it) }
    }
}
