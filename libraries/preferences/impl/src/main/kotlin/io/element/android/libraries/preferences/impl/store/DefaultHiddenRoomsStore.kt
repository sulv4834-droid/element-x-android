/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.impl.store

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import io.element.android.libraries.di.annotations.AppCoroutineScope
import io.element.android.libraries.preferences.api.store.HiddenRoomsStore
import io.element.android.libraries.preferences.api.store.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.security.MessageDigest

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultHiddenRoomsStore(
    preferenceDataStoreFactory: PreferenceDataStoreFactory,
    @AppCoroutineScope
    coroutineScope: CoroutineScope,
) : HiddenRoomsStore {
    private val store = preferenceDataStoreFactory.create("tema_hidden_rooms")
    private val hiddenKey = stringSetPreferencesKey("hidden_room_ids")
    private val codeKey = stringPreferencesKey("secret_code_hash")

    private val isRevealed = MutableStateFlow(false)
    private val isDecoyMode = MutableStateFlow(false)

    override fun hiddenRoomIdsFlow(): Flow<Set<String>> = store.data.map { it[hiddenKey].orEmpty() }

    override val roomIdsToHide: StateFlow<Set<String>> =
        combine(hiddenRoomIdsFlow(), isRevealed, isDecoyMode) { hidden, revealed, decoy ->
            if (revealed && !decoy) emptySet() else hidden
        }.stateIn(coroutineScope, SharingStarted.Eagerly, emptySet())

    override suspend fun setHidden(roomId: String, hidden: Boolean) {
        store.edit { prefs ->
            val current = prefs[hiddenKey].orEmpty()
            prefs[hiddenKey] = if (hidden) current + roomId else current - roomId
        }
    }

    override fun hasSecretCodeFlow(): Flow<Boolean> = store.data.map { it[codeKey] != null }

    override suspend fun setSecretCode(code: String?) {
        store.edit { prefs ->
            if (code.isNullOrBlank()) prefs.remove(codeKey) else prefs[codeKey] = hash(code.trim())
        }
    }

    override suspend fun tryReveal(query: String): Boolean {
        if (isDecoyMode.value) return false
        val stored = store.data.map { it[codeKey] }.first() ?: return false
        val matches = MessageDigest.isEqual(stored.toByteArray(), hash(query.trim()).toByteArray())
        if (matches) isRevealed.value = true
        return matches
    }

    override fun conceal() {
        isRevealed.value = false
    }

    override fun setDecoyMode(enabled: Boolean) {
        isDecoyMode.value = enabled
        if (enabled) isRevealed.value = false
    }

    private fun hash(code: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest("tema-hidden-chats:$code".toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
