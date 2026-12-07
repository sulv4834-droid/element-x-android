/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.impl.store

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import io.element.android.libraries.preferences.api.store.PreferenceDataStoreFactory
import io.element.android.libraries.preferences.api.store.RoomPinLockStore
import io.element.android.libraries.di.annotations.AppCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private const val KEY_PREFIX = "room_pin_"

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultRoomPinLockStore(
    preferenceDataStoreFactory: PreferenceDataStoreFactory,
    @AppCoroutineScope
    coroutineScope: CoroutineScope,
) : RoomPinLockStore {
    private val store = preferenceDataStoreFactory.create("tema_room_pins")

    override fun lockedRoomIdsFlow(): Flow<Set<String>> = store.data.map { prefs ->
        prefs.asMap().keys
            .map { it.name }
            .filter { it.startsWith(KEY_PREFIX) }
            .map { it.removePrefix(KEY_PREFIX) }
            .toSet()
    }

    override val lockedRoomIds: StateFlow<Set<String>> =
        lockedRoomIdsFlow().stateIn(coroutineScope, SharingStarted.Eagerly, emptySet())

    override suspend fun setPin(roomId: String, pin: String) {
        store.edit { it[keyFor(roomId)] = hash(roomId, pin) }
    }

    override suspend fun removePin(roomId: String) {
        store.edit { it.remove(keyFor(roomId)) }
    }

    override suspend fun checkPin(roomId: String, pin: String): Boolean {
        val stored = store.data.map { it[keyFor(roomId)] }.first() ?: return true
        return MessageDigest.isEqual(stored.toByteArray(), hash(roomId, pin).toByteArray())
    }

    private fun keyFor(roomId: String) = stringPreferencesKey(KEY_PREFIX + roomId)

    private fun hash(roomId: String, pin: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest("tema-room-pin:$roomId:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
