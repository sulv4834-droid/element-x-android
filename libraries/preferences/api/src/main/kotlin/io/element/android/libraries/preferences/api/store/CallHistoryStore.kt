/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.api.store

import kotlinx.coroutines.flow.Flow

/**
 * A local log of the calls made and received on this phone. It is never sent anywhere.
 */
interface CallHistoryStore {
    fun entriesFlow(): Flow<List<CallHistoryEntry>>

    suspend fun add(entry: CallHistoryEntry)

    /**
     * Sets the duration of the most recent call [CallHistoryEntry.Kind.Answered] or [CallHistoryEntry.Kind.Outgoing] call in [roomId]
     * which has no duration yet.
     */
    suspend fun finishLastCall(roomId: String, endedAtMillis: Long)

    suspend fun clear()
}

data class CallHistoryEntry(
    val roomId: String,
    val roomName: String?,
    val kind: Kind,
    val isAudioOnly: Boolean,
    val startedAtMillis: Long,
    val durationSeconds: Long? = null,
) {
    enum class Kind {
        /** A call this user started or joined. */
        Outgoing,

        /** An incoming ringing call this user answered. */
        Answered,

        /** An incoming ringing call this user declined. */
        Declined,

        /** An incoming ringing call nobody answered on this phone. */
        Missed,
    }
}
