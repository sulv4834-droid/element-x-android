/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.timeline.components

import androidx.compose.runtime.compositionLocalOf
import io.element.android.features.messages.impl.timeline.model.TimelineItem
import io.element.android.libraries.matrix.api.core.UniqueId
import io.element.android.libraries.matrix.api.core.UserId

/**
 * TEMA: the ids of own messages that were read, for the ✓✓ next to the time (✓ alone means sent but not read yet).
 * In a group a message counts as read once every other member has read it.
 */
val LocalTemaReadEvents = compositionLocalOf<Set<UniqueId>> { emptySet() }

/**
 * Walks the timeline from the newest item to the oldest. A read receipt on an event means its reader has read it and
 * everything before it, so the readers seen so far have read every older event.
 */
fun temaReadEventIds(
    newestFirst: List<TimelineItem>,
    currentUserId: UserId,
    otherMembersCount: Long,
): Set<UniqueId> {
    val readers = HashSet<UserId>()
    val read = HashSet<UniqueId>()
    val needed = otherMembersCount.coerceAtLeast(1)
    newestFirst.forEach { item ->
        val events = when (item) {
            is TimelineItem.Event -> listOf(item)
            is TimelineItem.GroupedEvents -> item.events.reversed()
            else -> emptyList()
        }
        events.forEach { event ->
            event.readReceiptState.receipts.forEach { if (it.userId != currentUserId) readers += it.userId }
            if (event.isMine && event.eventId != null && readers.size >= needed) read += event.id
        }
    }
    return read
}
