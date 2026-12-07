/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.api.store

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Chats hidden from the room list. They are shown only after the secret code is typed in the room list search,
 * until the app goes to the background. When the app was unlocked with the decoy PIN, they cannot be shown at all.
 */
interface HiddenRoomsStore {
    fun hiddenRoomIdsFlow(): Flow<Set<String>>

    /** The room ids to remove from the room list right now: empty while the hidden chats are revealed. */
    val roomIdsToHide: StateFlow<Set<String>>

    suspend fun setHidden(roomId: String, hidden: Boolean)

    fun hasSecretCodeFlow(): Flow<Boolean>
    suspend fun setSecretCode(code: String?)

    /** Reveal the hidden chats if [query] is the secret code. Returns true if they were revealed. */
    suspend fun tryReveal(query: String): Boolean
    fun conceal()

    /** Set when the app is unlocked with the decoy PIN: the hidden chats then stay hidden until the next real unlock. */
    fun setDecoyMode(enabled: Boolean)
}
