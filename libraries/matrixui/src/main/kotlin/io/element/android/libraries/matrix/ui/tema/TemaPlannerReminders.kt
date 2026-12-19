/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.ui.tema

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONObject
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Reminders of the planner's tasks, as in Temur's app: for a task with a date and a time, one notification per
 * chosen lead ("В срок", "За 15 минут"…), at the exact minute when the phone allows it.
 * The alarms are booked again after every change in the planner and after the phone restarts.
 */
object TemaPlannerReminders {
    private const val CHANNEL_ID = "tema_planner_tasks"
    private const val REGISTRY = "tema_planner_registry"
    private const val EXTRA_STORE = "store"
    private const val EXTRA_KEY = "key"
    private const val EXTRA_LEAD = "lead"
    private const val EXTRA_AT = "at"
    private const val ACTION_FIRE = "io.element.android.libraries.matrix.ui.tema.PLANNER_REMINDER"

    /** Remembers the planner stores of this phone, so that their alarms come back after a restart. */
    fun registerStore(context: Context, storeName: String) {
        val prefs = context.getSharedPreferences(REGISTRY, Context.MODE_PRIVATE)
        val names = prefs.getStringSet("stores", emptySet()).orEmpty()
        if (storeName !in names) prefs.edit().putStringSet("stores", names + storeName).apply()
    }

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    }

    /** Books the alarms of every planner store again. */
    fun rescheduleAll(context: Context) {
        val names = context.getSharedPreferences(REGISTRY, Context.MODE_PRIVATE).getStringSet("stores", emptySet()).orEmpty()
        names.forEach { name ->
            val db = runCatching { JSONObject(context.getSharedPreferences(name, Context.MODE_PRIVATE).getString("db", null) ?: "{}") }.getOrNull()
            if (db != null) reschedule(context, name, db)
        }
    }

    /** Cancels the alarms booked for [storeName] and books those its tasks need now. */
    @SuppressLint("ScheduleExactAlarm")
    fun reschedule(context: Context, storeName: String, db: JSONObject) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.getSharedPreferences(storeName, Context.MODE_PRIVATE)
        prefs.getStringSet("alarms", emptySet()).orEmpty().forEach { code ->
            val request = code.toIntOrNull() ?: return@forEach
            alarmManager.cancel(pendingIntent(context, request, Intent(context, TemaPlannerReminderReceiver::class.java).setAction(ACTION_FIRE)))
        }
        val now = System.currentTimeMillis()
        val booked = mutableSetOf<String>()
        val exact = canScheduleExact(context)
        db.keys().forEach { key ->
            if (!key.startsWith("task-")) return@forEach
            val task = runCatching { JSONObject(db.getString(key)) }.getOrNull() ?: return@forEach
            val due = dueAt(task) ?: return@forEach
            if (task.optBoolean("done")) return@forEach
            val wanted = leads(task).toMutableSet()
            // A lead whose moment has already passed (the task was set a few minutes ahead) rings at the time itself.
            if (due > now && wanted.any { due - it * 60_000L <= now }) wanted += 0
            wanted.forEach { lead ->
                val at = due - lead * 60_000L
                if (at <= now) return@forEach
                val request = (storeName + key + lead).hashCode()
                val intent = Intent(context, TemaPlannerReminderReceiver::class.java)
                    .setAction(ACTION_FIRE)
                    .putExtra(EXTRA_STORE, storeName)
                    .putExtra(EXTRA_KEY, key)
                    .putExtra(EXTRA_LEAD, lead)
                    .putExtra(EXTRA_AT, at)
                val pending = pendingIntent(context, request, intent)
                runCatching {
                    if (exact) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                    } else {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                    }
                    booked += request.toString()
                }.onFailure { Timber.w(it, "TEMA planner: reminder not booked") }
            }
        }
        prefs.edit().putStringSet("alarms", booked).apply()
    }

    private fun pendingIntent(context: Context, request: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** The task's day and time in ms, or null without a time. */
    private fun dueAt(task: JSONObject): Long? {
        val date = task.optString("date").ifEmpty { return null }
        val time = task.optString("time").ifEmpty { return null }
        return runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse("$date $time")?.time }.getOrNull()
    }

    /** Minutes before the time, as the planner stores them: "off", "0,15", or one older "lead". */
    private fun leads(task: JSONObject): List<Int> {
        val leads = task.opt("leads")
        return when {
            leads == "off" -> emptyList()
            leads != null && leads != JSONObject.NULL -> leads.toString().split(',').mapNotNull { it.trim().toIntOrNull() }
            else -> listOf(task.optInt("lead", 0))
        }
    }

    /** Shows the reminder, unless the task was done, removed or moved in the meantime. */
    @SuppressLint("MissingPermission")
    internal fun fire(context: Context, intent: Intent) {
        val storeName = intent.getStringExtra(EXTRA_STORE) ?: return
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val lead = intent.getIntExtra(EXTRA_LEAD, 0)
        val at = intent.getLongExtra(EXTRA_AT, 0)
        val db = runCatching { JSONObject(context.getSharedPreferences(storeName, Context.MODE_PRIVATE).getString("db", null) ?: "{}") }.getOrNull() ?: return
        val task = runCatching { JSONObject(db.getString(key)) }.getOrNull() ?: return
        val due = dueAt(task) ?: return
        val chosen = leads(task)
        if (task.optBoolean("done") || due - lead * 60_000L != at || (lead !in chosen && !(lead == 0 && chosen.isNotEmpty()))) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Задачи", NotificationManager.IMPORTANCE_HIGH))
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, key.hashCode(), it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val time = task.optString("time")
        val text = if (lead == 0) "Сейчас, $time" else "В $time · " + leadText(lead)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle((if (task.optBoolean("important")) "🔥 " else "") + task.optString("title"))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .apply { if (open != null) setContentIntent(open) }
            .build()
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            NotificationManagerCompat.from(context).notify((key + lead).hashCode(), notification)
        }
    }

    private fun leadText(minutes: Int): String = when {
        minutes < 60 -> "через $minutes мин"
        minutes < 1440 -> "через ${minutes / 60} ч"
        minutes < 10080 -> "через ${minutes / 1440} дн"
        else -> "через неделю"
    }

    internal const val FIRE = ACTION_FIRE
}

/** Shows the planner's reminders, and books them again after a restart or when exact alarms are allowed. */
class TemaPlannerReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            when (intent.action) {
                TemaPlannerReminders.FIRE -> TemaPlannerReminders.fire(context, intent)
                else -> TemaPlannerReminders.rescheduleAll(context)
            }
        }.onFailure { Timber.w(it, "TEMA planner: reminder failed") }
    }
}
