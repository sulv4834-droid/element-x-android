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
 * Stores, per room, a 4-digit PIN that must be entered to open the room. Only a hash of each PIN is kept.
 */
interface RoomPinLockStore {
    fun lockedRoomIdsFlow(): Flow<Set<String>>

    /**
     * The latest known locked room ids, for synchronous checks. Empty until the store has been read.
     */
    val lockedRoomIds: StateFlow<Set<String>>
    suspend fun setPin(roomId: String, pin: String)
    suspend fun removePin(roomId: String)
    suspend fun checkPin(roomId: String, pin: String): Boolean
}
