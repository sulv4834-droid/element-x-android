/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.appnav

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.zacsweers.metro.Inject
import io.element.android.libraries.designsystem.utils.CommonDrawables
import io.element.android.libraries.di.annotations.ApplicationContext
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.preferences.api.store.ChatToolsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.time.Duration.Companion.seconds

private const val CHANNEL_ID = "tema_reminders"

/**
 * While the session is open, sends the scheduled messages of this session when they are due,
 * and shows the reminders that are only for this user as phone notifications.
 */
@Inject
class ScheduledMessagesEnforcer(
    @ApplicationContext private val context: Context,
    private val matrixClient: MatrixClient,
    private val chatToolsStore: ChatToolsStore,
) {
    private var job: Job? = null

    fun start(coroutineScope: CoroutineScope) {
        if (job?.isActive == true) return
        job = coroutineScope.launch {
            while (isActive) {
                try {
                    runOnce()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Scheduled messages: pass failed")
                }
                delay(15.seconds)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun runOnce() {
        val now = System.currentTimeMillis()
        val due = chatToolsStore.scheduledFlow().first()
            .filter { it.sessionId == matrixClient.sessionId.value && it.atMillis <= now }
        due.forEach { item ->
            if (item.onlyMe) {
                showNotification(item.id.hashCode(), item.roomName, item.text)
                chatToolsStore.removeScheduled(item.id)
            } else {
                val room = matrixClient.getJoinedRoom(RoomId(item.roomId))
                if (room == null) {
                    chatToolsStore.removeScheduled(item.id)
                    return@forEach
                }
                room.use {
                    room.liveTimeline.sendMessage(body = item.text, htmlBody = null, intentionalMentions = emptyList())
                        .onSuccess { chatToolsStore.removeScheduled(item.id) }
                        .onFailure { Timber.w(it, "Scheduled messages: sending failed, will retry") }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun showNotification(id: Int, title: String?, text: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Напоминания TEMA", NotificationManager.IMPORTANCE_HIGH))
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(CommonDrawables.ic_notification)
            .setContentTitle("⏰ " + (title ?: "TEMA"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
