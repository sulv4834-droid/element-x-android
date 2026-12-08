/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.api.store

import kotlinx.coroutines.flow.Flow

/**
 * Local chat tools of TEMA: quick replies, scheduled messages and reminders, and private notes per chat.
 * Everything is stored on this phone only.
 */
interface ChatToolsStore {
    fun quickRepliesFlow(): Flow<List<QuickReply>>
    suspend fun saveQuickReply(reply: QuickReply, previousKey: String? = null)
    suspend fun deleteQuickReply(key: String)

    fun scheduledFlow(): Flow<List<ScheduledMessage>>
    suspend fun addScheduled(message: ScheduledMessage)
    suspend fun removeScheduled(id: String)

    fun notesFlow(roomId: String): Flow<List<PrivateNote>>
    suspend fun addNote(roomId: String, text: String, createdAtMillis: Long)
    suspend fun removeNote(roomId: String, id: String)
}

data class QuickReply(val key: String, val text: String)

data class ScheduledMessage(
    val id: String,
    val sessionId: String,
    val roomId: String,
    val roomName: String?,
    val text: String,
    val atMillis: Long,
    /** True: only a notification on this phone. False: the text is sent to the chat at that time. */
    val onlyMe: Boolean,
)

data class PrivateNote(val id: String, val text: String, val createdAtMillis: Long)
