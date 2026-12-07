/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.api.store

import kotlinx.coroutines.flow.Flow

/**
 * Whether screenshots and screen recordings of the app are blocked.
 */
interface ScreenSecurityStore {
    fun isScreenshotBlockedFlow(): Flow<Boolean>
    suspend fun setScreenshotBlocked(blocked: Boolean)
}
