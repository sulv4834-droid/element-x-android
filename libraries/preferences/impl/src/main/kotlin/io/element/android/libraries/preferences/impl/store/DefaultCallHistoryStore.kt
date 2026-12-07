/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.impl.store

import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import io.element.android.libraries.preferences.api.store.CallHistoryEntry
import io.element.android.libraries.preferences.api.store.CallHistoryStore
import io.element.android.libraries.preferences.api.store.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val MAX_ENTRIES = 300
private const val FIELD_SEPARATOR = "|"
private const val LINE_SEPARATOR = "\n"

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultCallHistoryStore(
    preferenceDataStoreFactory: PreferenceDataStoreFactory,
) : CallHistoryStore {
    private val store = preferenceDataStoreFactory.create("tema_call_history")
    private val entriesKey = stringPreferencesKey("entries")

    override fun entriesFlow(): Flow<List<CallHistoryEntry>> = store.data.map { prefs ->
        decode(prefs[entriesKey])
    }

    override suspend fun add(entry: CallHistoryEntry) {
        store.edit { prefs ->
            val entries = listOf(entry) + decode(prefs[entriesKey])
            prefs[entriesKey] = encode(entries.take(MAX_ENTRIES))
        }
    }

    override suspend fun finishLastCall(roomId: String, endedAtMillis: Long) {
        store.edit { prefs ->
            val entries = decode(prefs[entriesKey]).toMutableList()
            val index = entries.indexOfFirst {
                it.roomId == roomId &&
                    it.durationSeconds == null &&
                    (it.kind == CallHistoryEntry.Kind.Outgoing || it.kind == CallHistoryEntry.Kind.Answered)
            }
            if (index >= 0) {
                val entry = entries[index]
                entries[index] = entry.copy(durationSeconds = ((endedAtMillis - entry.startedAtMillis) / 1000).coerceAtLeast(0))
                prefs[entriesKey] = encode(entries)
            }
        }
    }

    override suspend fun clear() {
        store.edit { it.remove(entriesKey) }
    }

    private fun encode(entries: List<CallHistoryEntry>): String = entries.joinToString(LINE_SEPARATOR) { entry ->
        listOf(
            entry.startedAtMillis.toString(),
            entry.durationSeconds?.toString().orEmpty(),
            entry.kind.name,
            entry.isAudioOnly.toString(),
            entry.roomId.b64(),
            entry.roomName.orEmpty().b64(),
        ).joinToString(FIELD_SEPARATOR)
    }

    private fun decode(value: String?): List<CallHistoryEntry> {
        if (value.isNullOrEmpty()) return emptyList()
        return value.split(LINE_SEPARATOR).mapNotNull { line ->
            val fields = line.split(FIELD_SEPARATOR)
            if (fields.size != 6) return@mapNotNull null
            try {
                CallHistoryEntry(
                    startedAtMillis = fields[0].toLong(),
                    durationSeconds = fields[1].toLongOrNull(),
                    kind = CallHistoryEntry.Kind.valueOf(fields[2]),
                    isAudioOnly = fields[3].toBoolean(),
                    roomId = fields[4].unB64(),
                    roomName = fields[5].unB64().ifEmpty { null },
                )
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    private fun String.b64(): String = Base64.encodeToString(toByteArray(), Base64.NO_WRAP)
    private fun String.unB64(): String = String(Base64.decode(this, Base64.NO_WRAP))
}
