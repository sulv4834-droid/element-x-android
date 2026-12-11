/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.roomselect.api

import kotlinx.coroutines.flow.MutableSharedFlow

/** TEMA: signals from the «Forward to» screen to the screen that opened it. */
object RoomSelectTemaSignals {
    /** The user tapped «Select more messages»: go back to the chat to pick more messages to forward. */
    val selectMore = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
}
