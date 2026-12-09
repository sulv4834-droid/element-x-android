/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.impl.store

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import io.element.android.libraries.preferences.api.store.DisappearingMessagesStore
import io.element.android.libraries.preferences.api.store.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val KEY_PREFIX = "timer_"
private val KEY_EXPIRING_ROOMS = stringSetPreferencesKey("expiring_rooms")

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultDisappearingMessagesStore(
    preferenceDataStoreFactory: PreferenceDataStoreFactory,
) : DisappearingMessagesStore {
    private val store = preferenceDataStoreFactory.create("tema_disappearing_messages")

    override fun timersFlow(): Flow<Map<String, Long>> = store.data.map { prefs ->
        prefs.asMap()
            .filterKeys { it.name.startsWith(KEY_PREFIX) }
            .mapNotNull { (key, value) -> (value as? Long)?.let { key.name.removePrefix(KEY_PREFIX) to it } }
            .toMap()
    }

    override suspend fun setTimer(roomId: String, lifetimeSeconds: Long?) {
        val key = longPreferencesKey(KEY_PREFIX + roomId)
        store.edit { prefs ->
            if (lifetimeSeconds == null) prefs.remove(key) else prefs[key] = lifetimeSeconds
        }
    }

    override fun expiringRoomsFlow(): Flow<Set<String>> = store.data.map { prefs -> prefs[KEY_EXPIRING_ROOMS].orEmpty() }

    override suspend fun addExpiringRoom(roomId: String) {
        store.edit { prefs -> prefs[KEY_EXPIRING_ROOMS] = prefs[KEY_EXPIRING_ROOMS].orEmpty() + roomId }
    }
}
