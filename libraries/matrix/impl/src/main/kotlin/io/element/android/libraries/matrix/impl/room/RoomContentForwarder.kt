/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.impl.room

import io.element.android.libraries.core.coroutine.parallelMap
import io.element.android.libraries.core.extensions.runCatchingExceptions
import io.element.android.libraries.matrix.api.core.EventId
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.room.ForwardEventException
import io.element.android.libraries.matrix.impl.roomlist.roomOrNull
import kotlinx.coroutines.withTimeout
import io.element.android.libraries.matrix.api.tema.TemaExpiry
import org.matrix.rustcomponents.sdk.MessageFormat
import org.matrix.rustcomponents.sdk.MessageType
import org.matrix.rustcomponents.sdk.MsgLikeKind
import org.matrix.rustcomponents.sdk.ProfileDetails
import org.matrix.rustcomponents.sdk.RoomMessageEventContentWithoutRelation
import org.matrix.rustcomponents.sdk.messageEventContentFromHtml
import org.matrix.rustcomponents.sdk.messageEventContentFromHtmlAsEmote
import org.matrix.rustcomponents.sdk.RoomListService
import org.matrix.rustcomponents.sdk.Timeline
import org.matrix.rustcomponents.sdk.TimelineItemContent
import org.matrix.rustcomponents.sdk.contentWithoutRelationFromMessage
import kotlin.time.Duration.Companion.milliseconds

/**
 * Helper to forward event contents from a room to a set of other rooms.
 * @param roomListService the [RoomListService] to fetch room instances to forward the event to
 */
class RoomContentForwarder(
    private val roomListService: RoomListService,
) {
    /**
     * Forwards the events with the given [eventIds] from the [fromTimeline] to the given [toRoomIds].
     * The events are sent to each room in the order they are provided in [eventIds], it is up to the caller to sort them.
     * @param fromTimeline the room to forward the events from
     * @param eventIds the ids of the events to forward, in the order they must be sent
     * @param toRoomIds the ids of the rooms to forward the events to
     * @param timeoutMs the maximum time in milliseconds to wait for an event to be sent to a room
     */
    suspend fun forward(
        fromTimeline: Timeline,
        eventIds: List<EventId>,
        toRoomIds: List<RoomId>,
        timeoutMs: Long = 5000L
    ) {
        val contents = eventIds.map { eventId ->
            val timelineEvent = fromTimeline.getEventTimelineItemByEventId(eventId.value)
            val content = timelineEvent.content as? TimelineItemContent.MsgLike ?: throw ForwardEventException(toRoomIds)
            val message = content.content.kind as? MsgLikeKind.Message ?: throw ForwardEventException(toRoomIds)
            val senderName = (timelineEvent.senderProfile as? ProfileDetails.Ready)?.displayName ?: timelineEvent.sender
            temaForwardedContent(message.content.msgType, senderName) ?: contentWithoutRelationFromMessage(message.content)
        }
        val targetRooms = toRoomIds.toSet().mapNotNull { roomId -> roomListService.roomOrNull(roomId) }
        val failedForwardingTo = mutableSetOf<RoomId>()
        targetRooms.parallelMap { room ->
            room.use { targetRoom ->
                runCatchingExceptions {
                    targetRoom.timeline().use { timeline ->
                        // Send the contents sequentially, so that they are received in the same order
                        contents.forEach { content ->
                            withTimeout(timeoutMs.milliseconds) {
                                timeline.send(content)
                            }
                        }
                    }
                }
            }.onFailure {
                failedForwardingTo.add(RoomId(room.id()))
            }
        }

        if (failedForwardingTo.isNotEmpty()) {
            throw ForwardEventException(failedForwardingTo.toList())
        }
    }
}

/**
 * TEMA: a forwarded text message carries an invisible "forwarded from <name>" mark, so TEMA shows «↪ Переслано от …».
 * A message that was already forwarded keeps its first author. Other kinds of message are forwarded unchanged (null).
 */
private fun temaForwardedContent(type: MessageType, senderName: String): RoomMessageEventContentWithoutRelation? {
    val (body, formatted, isEmote) = when (type) {
        is MessageType.Text -> Triple(type.content.body, type.content.formatted, false)
        is MessageType.Notice -> Triple(type.content.body, type.content.formatted, false)
        is MessageType.Emote -> Triple(type.content.body, type.content.formatted, true)
        else -> return null
    }
    val original = formatted?.takeIf { it.format == MessageFormat.Html }?.body ?: body.temaEscapeHtml().replace("\n", "<br>")
    // The copy does not inherit the original's own marks (disappearing time, hidden, reminder…), only who wrote it first.
    val html = original.replace(Regex("""<span[^>]*(?:data-tema-|"tema:)(?!fwd)[^>]*>\s*</span>"""), "")
    val markedHtml = if (TemaExpiry.readMark(html, "fwd") != null) {
        html
    } else {
        html + TemaExpiry.mark("fwd", senderName.filterNot { it == '"' || it == '&' || it == '<' || it == '>' })
    }
    return if (isEmote) messageEventContentFromHtmlAsEmote(body, markedHtml) else messageEventContentFromHtml(body, markedHtml)
}

private fun String.temaEscapeHtml(): String = buildString {
    for (c in this@temaEscapeHtml) {
        when (c) {
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '&' -> append("&amp;")
            '"' -> append("&quot;")
            else -> append(c)
        }
    }
}
