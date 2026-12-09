/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.api.store

import kotlinx.coroutines.flow.Flow

/**
 * Per room, how long the messages sent from this phone are kept before they are deleted for everyone.
 */
interface DisappearingMessagesStore {
    /** Room id to lifetime in seconds, for the rooms where disappearing messages are on. */
    fun timersFlow(): Flow<Map<String, Long>>

    /** Set the lifetime of the messages of [roomId], or turn disappearing messages off with null. */
    suspend fun setTimer(roomId: String, lifetimeSeconds: Long?)

    /** Rooms where this phone has sent messages that must still be deleted when they expire. */
    fun expiringRoomsFlow(): Flow<Set<String>>

    /** Remember that [roomId] has messages that will expire. */
    suspend fun addExpiringRoom(roomId: String)
}
