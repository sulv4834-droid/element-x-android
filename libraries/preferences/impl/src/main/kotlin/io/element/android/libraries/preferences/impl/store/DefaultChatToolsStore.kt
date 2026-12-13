/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.impl.store

import android.util.Base64
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import io.element.android.libraries.preferences.api.store.ChatToolsStore
import io.element.android.libraries.preferences.api.store.PreferenceDataStoreFactory
import io.element.android.libraries.preferences.api.store.MessageHighlight
import io.element.android.libraries.preferences.api.store.PrivateNote
import io.element.android.libraries.preferences.api.store.QuickReply
import io.element.android.libraries.preferences.api.store.QuickReplyFolder
import io.element.android.libraries.preferences.api.store.ScheduledMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val DEFAULT_QUICK_REPLIES = listOf(
    QuickReply("привет", "Привет! Рад тебя слышать 🙂", "f_hello"),
    QuickReply("занят", "Сейчас занят, отвечу чуть позже.", "f_calls"),
    QuickReply("спасибо", "Спасибо большое! 🙏", "f_bye"),
    QuickReply("созвон", "Давай созвонимся вечером, после 19:00?", "f_calls"),
    QuickReply("еду", "Уже еду, буду минут через 15.", "f_meet"),
)

private val DEFAULT_QUICK_FOLDERS = listOf(
    QuickReplyFolder("f_hello", "Приветствие", 0),
    QuickReplyFolder("f_meet", "Встречи", 1),
    QuickReplyFolder("f_calls", "Звонки", 2),
    QuickReplyFolder("f_bye", "Завершение", 3),
)

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultChatToolsStore(
    preferenceDataStoreFactory: PreferenceDataStoreFactory,
) : ChatToolsStore {
    private val store = preferenceDataStoreFactory.create("tema_chat_tools")
    private val quickKey = stringPreferencesKey("quick_replies")
    private val quickInitKey = booleanPreferencesKey("quick_replies_init")
    private val foldersKey = stringPreferencesKey("quick_folders")
    private val foldersInitKey = booleanPreferencesKey("quick_folders_init")
    private val scheduledKey = stringPreferencesKey("scheduled")
    private fun notesKey(roomId: String) = stringPreferencesKey("notes_$roomId")

    override fun quickRepliesFlow(): Flow<List<QuickReply>> = store.data.map { prefs ->
        if (prefs[quickInitKey] != true) DEFAULT_QUICK_REPLIES else decodeQuick(prefs[quickKey])
    }

    override suspend fun saveQuickReply(reply: QuickReply, previousKey: String?) {
        editQuick { list ->
            val without = list.filterNot { it.key == reply.key || it.key == previousKey }
            without + reply
        }
    }

    override suspend fun deleteQuickReply(key: String) {
        editQuick { list -> list.filterNot { it.key == key } }
    }

    override fun quickReplyFoldersFlow(): Flow<List<QuickReplyFolder>> = store.data.map { prefs ->
        if (prefs[foldersInitKey] != true) DEFAULT_QUICK_FOLDERS else decodeFolders(prefs[foldersKey])
    }

    override suspend fun saveQuickReplyFolder(folder: QuickReplyFolder) {
        store.edit { prefs ->
            val current = if (prefs[foldersInitKey] != true) DEFAULT_QUICK_FOLDERS else decodeFolders(prefs[foldersKey])
            val index = current.indexOfFirst { it.id == folder.id }
            val updated = if (index >= 0) current.toMutableList().also { it[index] = folder } else current + folder
            prefs[foldersKey] = encode(updated.map { listOf(it.id, it.name, it.colorIndex.toString()) })
            prefs[foldersInitKey] = true
        }
    }

    override suspend fun deleteQuickReplyFolder(id: String) {
        store.edit { prefs ->
            val current = if (prefs[foldersInitKey] != true) DEFAULT_QUICK_FOLDERS else decodeFolders(prefs[foldersKey])
            prefs[foldersKey] = encode(current.filterNot { it.id == id }.map { listOf(it.id, it.name, it.colorIndex.toString()) })
            prefs[foldersInitKey] = true
            val replies = if (prefs[quickInitKey] != true) DEFAULT_QUICK_REPLIES else decodeQuick(prefs[quickKey])
            prefs[quickKey] = encode(replies.filterNot { it.folderId == id }.map { listOf(it.key, it.text, it.folderId) })
            prefs[quickInitKey] = true
        }
    }

    private fun decodeFolders(value: String?): List<QuickReplyFolder> =
        decode(value).mapNotNull { f -> if (f.size != 3) null else QuickReplyFolder(f[0], f[1], f[2].toIntOrNull() ?: 0) }

    private suspend fun editQuick(transform: (List<QuickReply>) -> List<QuickReply>) {
        store.edit { prefs ->
            val current = if (prefs[quickInitKey] != true) DEFAULT_QUICK_REPLIES else decodeQuick(prefs[quickKey])
            prefs[quickKey] = encode(transform(current).map { listOf(it.key, it.text, it.folderId) })
            prefs[quickInitKey] = true
        }
    }

    override fun scheduledFlow(): Flow<List<ScheduledMessage>> = store.data.map { prefs ->
        decode(prefs[scheduledKey]).mapNotNull { f ->
            if (f.size != 7 && f.size != 8) return@mapNotNull null
            ScheduledMessage(
                id = f[0],
                sessionId = f[1],
                roomId = f[2],
                roomName = f[3].ifEmpty { null },
                text = f[4],
                atMillis = f[5].toLongOrNull() ?: return@mapNotNull null,
                onlyMe = f[6].toBoolean(),
                reminderHtml = f.getOrNull(7)?.ifEmpty { null },
            )
        }.sortedBy { it.atMillis }
    }

    override suspend fun addScheduled(message: ScheduledMessage) {
        editScheduled { it + message }
    }

    override suspend fun removeScheduled(id: String) {
        editScheduled { list -> list.filterNot { it.id == id } }
    }

    private suspend fun editScheduled(transform: (List<ScheduledMessage>) -> List<ScheduledMessage>) {
        store.edit { prefs ->
            val current = decode(prefs[scheduledKey]).mapNotNull { f ->
                if (f.size != 7 && f.size != 8) {
                    null
                } else {
                    ScheduledMessage(f[0], f[1], f[2], f[3].ifEmpty { null }, f[4], f[5].toLongOrNull() ?: 0L, f[6].toBoolean(), f.getOrNull(7)?.ifEmpty { null })
                }
            }
            prefs[scheduledKey] = encode(
                transform(current).map {
                    listOf(it.id, it.sessionId, it.roomId, it.roomName.orEmpty(), it.text, it.atMillis.toString(), it.onlyMe.toString(), it.reminderHtml.orEmpty())
                }
            )
        }
    }

    override fun notesFlow(roomId: String): Flow<List<PrivateNote>> = store.data.map { prefs -> decodeNotes(prefs, roomId) }

    override suspend fun addNote(roomId: String, text: String, createdAtMillis: Long) {
        store.edit { prefs ->
            val notes = decodeNotes(prefs, roomId) + PrivateNote(UUID.randomUUID().toString(), text, createdAtMillis)
            prefs[notesKey(roomId)] = encode(notes.map { listOf(it.id, it.text, it.createdAtMillis.toString()) })
        }
    }

    override suspend fun removeNote(roomId: String, id: String) {
        store.edit { prefs ->
            val notes = decodeNotes(prefs, roomId).filterNot { it.id == id }
            prefs[notesKey(roomId)] = encode(notes.map { listOf(it.id, it.text, it.createdAtMillis.toString()) })
        }
    }

    private fun decodeNotes(prefs: Preferences, roomId: String): List<PrivateNote> =
        decode(prefs[notesKey(roomId)]).mapNotNull { f ->
            if (f.size != 3) null else PrivateNote(f[0], f[1], f[2].toLongOrNull() ?: 0L)
        }

    private fun highlightsKey(roomId: String) = stringPreferencesKey("highlights_$roomId")

    override fun highlightsFlow(roomId: String): Flow<List<MessageHighlight>> = store.data.map { prefs -> decodeHighlights(prefs, roomId) }

    override suspend fun setHighlight(roomId: String, highlight: MessageHighlight) {
        editHighlights(roomId) { list -> list.filterNot { it.eventId == highlight.eventId } + highlight }
    }

    override suspend fun removeHighlight(roomId: String, eventId: String) {
        editHighlights(roomId) { list -> list.filterNot { it.eventId == eventId } }
    }

    private suspend fun editHighlights(roomId: String, transform: (List<MessageHighlight>) -> List<MessageHighlight>) {
        store.edit { prefs ->
            val list = transform(decodeHighlights(prefs, roomId))
            prefs[highlightsKey(roomId)] = encode(list.map { listOf(it.eventId, it.colorIndex.toString(), it.preview, it.createdAtMillis.toString()) })
        }
    }

    private fun decodeHighlights(prefs: Preferences, roomId: String): List<MessageHighlight> =
        decode(prefs[highlightsKey(roomId)]).mapNotNull { f ->
            if (f.size != 4) null else MessageHighlight(f[0], f[1].toIntOrNull() ?: 0, f[2], f[3].toLongOrNull() ?: 0L)
        }

    private fun decodeQuick(value: String?): List<QuickReply> =
        decode(value).mapNotNull { f ->
            when (f.size) {
                2 -> QuickReply(f[0], f[1])
                3 -> QuickReply(f[0], f[1], f[2])
                else -> null
            }
        }

    // Each record is one line, its fields Base64-encoded and separated by '|'.
    private fun encode(records: List<List<String>>): String =
        records.joinToString("\n") { fields -> fields.joinToString("|") { Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP) } }

    private fun decode(value: String?): List<List<String>> {
        if (value.isNullOrEmpty()) return emptyList()
        return value.split("\n").map { line ->
            line.split("|").map { field -> String(Base64.decode(field, Base64.NO_WRAP)) }
        }
    }
}
