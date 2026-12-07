/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.lockscreen.impl.wipe

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.element.android.libraries.preferences.api.store.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

/**
 * Stores a hash of the decoy PIN: it unlocks the app, but the hidden chats then cannot be revealed.
 */
@SingleIn(AppScope::class)
@Inject
class DecoyPinStore(
    preferenceDataStoreFactory: PreferenceDataStoreFactory,
) {
    private val dataStore = preferenceDataStoreFactory.create("tema_decoy_pin")
    private val hashKey = stringPreferencesKey("decoy_pin_hash")

    fun isSetFlow(): Flow<Boolean> = dataStore.data.map { it[hashKey] != null }

    suspend fun set(pin: String) {
        dataStore.edit { it[hashKey] = hash(pin) }
    }

    suspend fun clear() {
        dataStore.edit { it.remove(hashKey) }
    }

    suspend fun matches(pin: String): Boolean {
        val stored = dataStore.data.map { it[hashKey] }.first() ?: return false
        return MessageDigest.isEqual(stored.toByteArray(), hash(pin).toByteArray())
    }

    private fun hash(pin: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest("tema-decoy-pin:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
