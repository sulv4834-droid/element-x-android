/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2024, 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.preferences.impl.utils

import android.content.Context
import dev.zacsweers.metro.Inject
import io.element.android.libraries.di.annotations.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * TEMA: «Для разработчиков» is hidden until the user swipes down 5 times on the settings screen; then it stays.
 */
@Inject
class ShowDeveloperSettingsProvider(
    @ApplicationContext context: Context,
) {
    companion object {
        const val DEVELOPER_SETTINGS_COUNTER = 5
        private const val PREFS = "tema_developer_mode"
        private const val KEY = "enabled"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _showDeveloperSettings = MutableStateFlow(prefs.getBoolean(KEY, false))
    val showDeveloperSettings: StateFlow<Boolean> = _showDeveloperSettings

    @Suppress("UNUSED_PARAMETER")
    fun unlockDeveloperSettings(scope: CoroutineScope) {
        prefs.edit().putBoolean(KEY, true).apply()
        _showDeveloperSettings.value = true
    }
}
