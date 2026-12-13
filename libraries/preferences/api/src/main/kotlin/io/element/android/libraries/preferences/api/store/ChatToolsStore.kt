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

    /** Folders of quick replies (two levels: folder → replies). */
    fun quickReplyFoldersFlow(): Flow<List<QuickReplyFolder>>
    suspend fun saveQuickReplyFolder(folder: QuickReplyFolder)

    /** Deletes the folder and the replies in it. */
    suspend fun deleteQuickReplyFolder(id: String)

    fun scheduledFlow(): Flow<List<ScheduledMessage>>
    suspend fun addScheduled(message: ScheduledMessage)
    suspend fun removeScheduled(id: String)

    fun notesFlow(roomId: String): Flow<List<PrivateNote>>
    suspend fun addNote(roomId: String, text: String, createdAtMillis: Long)
    suspend fun removeNote(roomId: String, id: String)

    fun highlightsFlow(roomId: String): Flow<List<MessageHighlight>>
    suspend fun setHighlight(roomId: String, highlight: MessageHighlight)
    suspend fun removeHighlight(roomId: String, eventId: String)
}

/** [folderId] is the [QuickReplyFolder.id] the reply is in; empty for replies saved before folders existed. */
data class QuickReply(val key: String, val text: String, val folderId: String = "")

/** A folder of quick replies; [colorIndex] picks its color from the app's palette. */
data class QuickReplyFolder(val id: String, val name: String, val colorIndex: Int)

data class ScheduledMessage(
    val id: String,
    val sessionId: String,
    val roomId: String,
    val roomName: String?,
    val text: String,
    val atMillis: Long,
    /** True: only a notification on this phone. False: the text is sent to the chat at that time. */
    val onlyMe: Boolean,
    /**
     * TEMA "Уведомление": the formatted text. When set, the message is sent to the chat as a reminder,
     * hidden from the others when [onlyMe] is true (and this phone also shows a notification).
     */
    val reminderHtml: String? = null,
)

data class PrivateNote(val id: String, val text: String, val createdAtMillis: Long)

/** A message the user marked with a color. Only stored on this phone. */
data class MessageHighlight(val eventId: String, val colorIndex: Int, val preview: String, val createdAtMillis: Long)
