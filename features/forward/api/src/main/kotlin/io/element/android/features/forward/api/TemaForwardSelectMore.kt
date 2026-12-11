/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.forward.api

import io.element.android.libraries.matrix.api.core.EventId
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * TEMA: the user left «Forward to» to pick more messages. The chat opens its selection mode
 * with these messages already checked.
 */
object TemaForwardSelectMore {
    val requests = MutableSharedFlow<List<EventId>>(extraBufferCapacity = 1)
}
