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
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dev.zacsweers.metro.Inject
import io.element.android.libraries.deeplink.api.DeepLinkCreator
import io.element.android.libraries.designsystem.utils.CommonDrawables
import io.element.android.libraries.di.annotations.ApplicationContext
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.tema.TemaReminder
import io.element.android.libraries.preferences.api.store.ChatToolsStore
import io.element.android.libraries.preferences.api.store.ScheduledMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

private const val CHANNEL_ID = "tema_reminders"

/**
 * While the session is open, sends the scheduled messages and reminders of this session when they are due.
 * For each one it also books a background job ([TemaReminderWorker]) at its time, so it is sent even when the app is closed;
 * without internet the job waits and sends it as soon as the phone is back online.
 */
@Inject
class ScheduledMessagesEnforcer(
    @ApplicationContext private val context: Context,
    private val matrixClient: MatrixClient,
    private val chatToolsStore: ChatToolsStore,
    private val deepLinkCreator: DeepLinkCreator,
) {
    private var job: Job? = null

    fun start(coroutineScope: CoroutineScope) {
        if (job?.isActive == true) return
        job = coroutineScope.launch {
            launch {
                chatToolsStore.scheduledFlow().collect { list ->
                    list.filter { it.sessionId == matrixClient.sessionId.value }
                        .forEach { TemaScheduledSender.book(context, it) }
                }
            }
            while (isActive) {
                try {
                    TemaScheduledSender.sendDue(context, matrixClient, chatToolsStore, deepLinkCreator)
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
}

/** Sends due scheduled messages and reminders. Used by the open app and by the background job, never twice at once. */
object TemaScheduledSender {
    private val mutex = Mutex()

    /** Books the background job of [item] at its time (once per item). */
    fun book(context: Context, item: ScheduledMessage) {
        val delayMillis = (item.atMillis - System.currentTimeMillis()).coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<TemaReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(TemaReminderWorker.SESSION_ID_PARAM to item.sessionId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("tema-scheduled-${item.id}", ExistingWorkPolicy.KEEP, request)
    }

    /** Returns false if something due could not be sent yet (it will be retried). */
    suspend fun sendDue(context: Context, matrixClient: MatrixClient, chatToolsStore: ChatToolsStore, deepLinkCreator: DeepLinkCreator): Boolean = mutex.withLock {
        val now = System.currentTimeMillis()
        val due = chatToolsStore.scheduledFlow().first()
            .filter { it.sessionId == matrixClient.sessionId.value && it.atMillis <= now }
        var allSent = true
        due.forEach { item ->
            if (item.reminderHtml == null && item.onlyMe) {
                // An older "remind me" item: only a notification on this phone.
                showNotification(context, item.id.hashCode(), item.roomName, item.text, deepLinkCreator.create(matrixClient.sessionId, RoomId(item.roomId), null, null))
                chatToolsStore.removeScheduled(item.id)
                return@forEach
            }
            val room = matrixClient.getJoinedRoom(RoomId(item.roomId))
            if (room == null) {
                chatToolsStore.removeScheduled(item.id)
                return@forEach
            }
            room.use {
                val result = if (item.reminderHtml != null) {
                    room.liveTimeline.sendMessage(
                        body = "🔔 " + item.text,
                        htmlBody = TemaReminder.html(item.reminderHtml.orEmpty(), item.onlyMe),
                        intentionalMentions = emptyList(),
                    )
                } else {
                    room.liveTimeline.sendMessage(body = item.text, htmlBody = null, intentionalMentions = emptyList())
                }
                result
                    .onSuccess {
                        chatToolsStore.removeScheduled(item.id)
                        // The sender's own phone gets no push for its own message, so an "only me" reminder rings here.
                        if (item.onlyMe) showNotification(context, item.id.hashCode(), item.roomName, item.text, deepLinkCreator.create(matrixClient.sessionId, RoomId(item.roomId), null, null))
                    }
                    .onFailure {
                        allSent = false
                        Timber.w(it, "Scheduled messages: sending failed, will retry")
                    }
            }
        }
        allSent
    }

    private fun openChatIntent(context: Context, id: Int, deepLink: String): PendingIntent? {
        // Same target as the message notifications (DefaultIntentProvider): MainActivity itself, not a launcher alias.
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).apply {
            setClassName(context, "io.element.android.x.MainActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @SuppressLint("MissingPermission")
    private fun showNotification(context: Context, id: Int, title: String?, text: String, deepLink: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Напоминания TEMA", NotificationManager.IMPORTANCE_HIGH))
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(CommonDrawables.ic_notification)
            .setContentTitle("🔔 " + (title ?: "TEMA"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            // A tap opens the chat the reminder belongs to.
            .setContentIntent(openChatIntent(context, id, deepLink))
            .build()
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
