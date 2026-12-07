/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.impl.store

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import io.element.android.libraries.preferences.api.store.PreferenceDataStoreFactory
import io.element.android.libraries.preferences.api.store.ScreenSecurityStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultScreenSecurityStore(
    preferenceDataStoreFactory: PreferenceDataStoreFactory,
) : ScreenSecurityStore {
    private val store = preferenceDataStoreFactory.create("tema_screen_security")
    private val blockedKey = booleanPreferencesKey("screenshot_blocked")

    override fun isScreenshotBlockedFlow(): Flow<Boolean> = store.data.map { it[blockedKey] ?: false }

    override suspend fun setScreenshotBlocked(blocked: Boolean) {
        store.edit { it[blockedKey] = blocked }
    }
}
