/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.forward.api

import io.element.android.libraries.matrix.api.core.EventId
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * TEMA: the user left «Forward to» to pick more messages. The chat opens its selection mode
 * with these messages already checked.
 */
object TemaForwardSelectMore {
    /**
     * Kept until the chat takes it: while «Forward to» is open the chat screen is not running,
     * so a one-shot signal would be lost before the chat comes back.
     */
    val pending = MutableStateFlow<List<EventId>?>(null)
}
