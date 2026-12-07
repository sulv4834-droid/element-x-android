/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.lockscreen.api

/**
 * Deletes every local trace of the app: it signs out of every session (best effort, with a short timeout)
 * and then clears all the application data, which also stops the process.
 */
interface EmergencyWipe {
    fun wipe()
}
