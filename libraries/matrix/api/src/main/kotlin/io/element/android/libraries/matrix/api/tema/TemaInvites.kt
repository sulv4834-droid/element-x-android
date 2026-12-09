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
import io.element.android.libraries.matrix.api.room.history.RoomHistoryVisibility
import io.element.android.libraries.matrix.api.roomdirectory.RoomVisibility
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

/**
 * TEMA one-time invite links.
 *
 * There is no search and no phone book: people find each other only with a link that works once.
 * - The inviter's app makes a random secret, keeps it in the account data and shares
 *   `https://<server>/tema/add#<localpart>.<secret>`.
 * - The app of the person who opens the link starts a direct chat with the inviter and writes the secret
 *   in the topic of the new room.
 * - The inviter's app accepts that invite only if the secret is one of its unused secrets, then forgets it,
 *   so the same link never works twice. Direct-chat invites without a valid secret are declined.
 */
object TemaInvites {
    const val ACCOUNT_DATA_TYPE = "io.tema.invites"
    const val TOPIC_PREFIX = "tema-invite:"
    private const val LINK_PATH = "/tema/add#"
    private const val MAX_PENDING = 30
    private val linkRegex = Regex("""/tema/add#([a-z0-9._=\-/]+)\.([A-Za-z0-9]{12,64})""")

    data class ParsedLink(val userId: UserId, val secret: String)

    /** Makes a new one-time link for the current user. */
    suspend fun createLink(client: MatrixClient): Result<String> = runCatching {
        val secret = randomSecret()
        val secrets = pendingSecrets(client) + secret
        saveSecrets(client, secrets.takeLast(MAX_PENDING))
        val serverName = client.userIdServerName()
        val localpart = client.sessionId.value.removePrefix("@").substringBefore(":")
        "https://$serverName$LINK_PATH$localpart.$secret"
    }

    /** Finds a TEMA link in any text (a pasted message, a shared link...). */
    fun parse(text: String, serverName: String): ParsedLink? {
        val match = linkRegex.find(text.trim()) ?: return null
        val localpart = match.groupValues[1]
        val secret = match.groupValues[2]
        return runCatching { ParsedLink(UserId("@$localpart:$serverName"), secret) }.getOrNull()
    }

    /** Opens the link: starts a direct chat with the person who made it. */
    suspend fun accept(client: MatrixClient, link: ParsedLink): Result<RoomId> {
        if (link.userId == client.sessionId) return Result.failure(IllegalArgumentException("Own link"))
        client.findDM(link.userId).getOrNull()?.let { existing -> return Result.success(existing) }
        return client.createRoom(
            CreateRoomParameters(
                name = null,
                topic = TOPIC_PREFIX + link.secret,
                isEncrypted = true,
                isDirect = true,
                visibility = RoomVisibility.Private,
                preset = RoomPreset.TRUSTED_PRIVATE_CHAT,
                historyVisibilityOverride = RoomHistoryVisibility.Invited,
                invite = listOf(link.userId),
            )
        )
    }

    /** The secrets of the links this user made that nobody has used yet. */
    suspend fun pendingSecrets(client: MatrixClient): List<String> {
        val content = client.getAccountData(ACCOUNT_DATA_TYPE).getOrNull() ?: return emptyList()
        return runCatching {
            val array = JSONObject(content).optJSONArray("secrets") ?: JSONArray()
            List(array.length()) { array.getString(it) }
        }.getOrDefault(emptyList())
    }

    /** Uses up [secret]: returns true if it was valid, and then it is gone for good. */
    suspend fun consume(client: MatrixClient, secret: String): Boolean {
        val secrets = pendingSecrets(client)
        if (secret !in secrets) return false
        saveSecrets(client, secrets - secret)
        return true
    }

    private suspend fun saveSecrets(client: MatrixClient, secrets: List<String>) {
        val content = JSONObject().put("secrets", JSONArray(secrets)).toString()
        client.setAccountData(ACCOUNT_DATA_TYPE, content).getOrThrow()
    }

    private fun randomSecret(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val random = SecureRandom()
        return buildString { repeat(20) { append(alphabet[random.nextInt(alphabet.length)]) } }
    }
}
