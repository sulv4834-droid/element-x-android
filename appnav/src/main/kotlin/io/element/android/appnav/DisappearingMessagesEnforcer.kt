/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.appnav

import dev.zacsweers.metro.Inject
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.timeline.MatrixTimelineItem
import io.element.android.libraries.matrix.api.timeline.item.event.EventOrTransactionId
import io.element.android.libraries.matrix.api.timeline.item.event.RedactedContent
import io.element.android.libraries.preferences.api.store.DisappearingMessagesStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.time.Duration.Companion.seconds

/**
 * While the session is open, regularly deletes for everyone the messages this user sent in the rooms where
 * disappearing messages are on, once they are older than the lifetime chosen for the room.
 */
@Inject
class DisappearingMessagesEnforcer(
    private val matrixClient: MatrixClient,
    private val disappearingMessagesStore: DisappearingMessagesStore,
) {
    private var job: Job? = null

    fun start(coroutineScope: CoroutineScope) {
        if (job?.isActive == true) return
        job = coroutineScope.launch {
            while (isActive) {
                try {
                    enforceOnce()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Disappearing messages: pass failed")
                }
                delay(30.seconds)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun enforceOnce() {
        val timers = disappearingMessagesStore.timersFlow().first()
        if (timers.isEmpty()) return
        val now = System.currentTimeMillis()
        timers.forEach { (roomId, lifetimeSeconds) ->
            val room = matrixClient.getJoinedRoom(RoomId(roomId)) ?: return@forEach
            room.use {
                val items = withTimeoutOrNull(10.seconds) { room.liveTimeline.timelineItems.first() } ?: return@use
                items
                    .filterIsInstance<MatrixTimelineItem.Event>()
                    .filter { item ->
                        item.event.isOwn &&
                            item.eventId != null &&
                            item.event.content !is RedactedContent &&
                            item.event.timestamp < now - lifetimeSeconds * 1000
                    }
                    .forEach { item ->
                        room.liveTimeline.redactEvent(EventOrTransactionId.Event(item.eventId!!), reason = null)
                            .onFailure { Timber.w(it, "Disappearing messages: redaction failed") }
                    }
            }
        }
    }
}
