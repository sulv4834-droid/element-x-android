/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.ui.tema

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import io.element.android.libraries.matrix.ui.R
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Where a tap on the widget leads: a JSON route `{op: show | new | edit, date, task}` read by the planner
 * (its `widgetRoute`), as in Temur's app. MainActivity puts it here; the home screen opens the «Задачи» tab for it.
 */
object TemaWidgetRoute {
    const val EXTRA_OP = "tema_widget_op"
    const val EXTRA_DATE = "tema_widget_date"
    const val EXTRA_TASK = "tema_widget_task"

    val pending = MutableStateFlow<String?>(null)

    /** Reads the route of a launch [intent] from the widget, if any. */
    fun consume(intent: Intent?) {
        val op = intent?.getStringExtra(EXTRA_OP) ?: return
        val route = JSONObject().put("op", op).put("date", intent.getStringExtra(EXTRA_DATE).orEmpty())
        intent.getStringExtra(EXTRA_TASK)?.let { route.put("task", it) }
        pending.value = route.toString()
        intent.removeExtra(EXTRA_OP)
    }

    fun take(): String? = pending.value.also { pending.value = null }
}

/**
 * The «Задачи» widget, like the one of Temur's app: month with ‹ › by week, «+», the week with dots on busy days,
 * then the tasks of the chosen day with a tick box, title, description and time. Its options (theme, transparency,
 * text size, which tasks, description, date line, done tasks) are set in the planner's menu, «Настройки виджета».
 */
class TemaTasksWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> runCatching { appWidgetManager.updateAppWidget(id, build(context)) }.onFailure { Timber.w(it, "TEMA widget") } }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        runCatching {
            when (intent.action) {
                ACTION_DAY -> {
                    val day = when (val to = intent.getStringExtra(EXTRA_TO)) {
                        "prev" -> shift(selectedDay(context), -7)
                        "next" -> shift(selectedDay(context), 7)
                        "today", null -> today()
                        else -> to
                    }
                    state(context).edit().putString(DAY, day).putString(DAY_SET, today()).apply()
                    updateAll(context)
                }
                ACTION_TICK -> {
                    val key = intent.getStringExtra(EXTRA_KEY) ?: return
                    val store = storeName(context) ?: return
                    val prefs = context.getSharedPreferences(store, Context.MODE_PRIVATE)
                    val db = JSONObject(prefs.getString("db", null) ?: "{}")
                    if (!db.has(key)) return
                    val done = JSONObject(db.getString(key)).optBoolean("done")
                    TemaPlannerData.finish(db, key, !done)
                    prefs.edit().putString("db", db.toString()).commit()
                    TemaPlannerReminders.reschedule(context, store, db)
                    TemaPlannerData.changes.tryEmit(Unit)
                    updateAll(context)
                }
            }
        }.onFailure { Timber.w(it, "TEMA widget: action failed") }
    }

    companion object {
        private const val ACTION_DAY = "io.element.android.libraries.matrix.ui.tema.WIDGET_DAY"
        private const val ACTION_TICK = "io.element.android.libraries.matrix.ui.tema.WIDGET_TICK"
        private const val EXTRA_TO = "to"
        private const val EXTRA_KEY = "key"
        private const val STATE = "tema_widget"
        private const val DAY = "day"
        private const val DAY_SET = "day_set"
        private const val OPTIONS = "options"
        private const val ROWS = 6

        private val dayIds = intArrayOf(R.id.tema_wg_day0, R.id.tema_wg_day1, R.id.tema_wg_day2, R.id.tema_wg_day3, R.id.tema_wg_day4, R.id.tema_wg_day5, R.id.tema_wg_day6)
        private val dowIds = intArrayOf(R.id.tema_wg_dow0, R.id.tema_wg_dow1, R.id.tema_wg_dow2, R.id.tema_wg_dow3, R.id.tema_wg_dow4, R.id.tema_wg_dow5, R.id.tema_wg_dow6)
        private val numIds = intArrayOf(R.id.tema_wg_num0, R.id.tema_wg_num1, R.id.tema_wg_num2, R.id.tema_wg_num3, R.id.tema_wg_num4, R.id.tema_wg_num5, R.id.tema_wg_num6)
        private val dotIds = intArrayOf(R.id.tema_wg_dot0, R.id.tema_wg_dot1, R.id.tema_wg_dot2, R.id.tema_wg_dot3, R.id.tema_wg_dot4, R.id.tema_wg_dot5, R.id.tema_wg_dot6)
        private val rowIds = intArrayOf(R.id.tema_wg_row0, R.id.tema_wg_row1, R.id.tema_wg_row2, R.id.tema_wg_row3, R.id.tema_wg_row4, R.id.tema_wg_row5)
        private val boxIds = intArrayOf(R.id.tema_wg_box0, R.id.tema_wg_box1, R.id.tema_wg_box2, R.id.tema_wg_box3, R.id.tema_wg_box4, R.id.tema_wg_box5)
        private val textIds = intArrayOf(R.id.tema_wg_text0, R.id.tema_wg_text1, R.id.tema_wg_text2, R.id.tema_wg_text3, R.id.tema_wg_text4, R.id.tema_wg_text5)
        private val titleIds = intArrayOf(R.id.tema_wg_title0, R.id.tema_wg_title1, R.id.tema_wg_title2, R.id.tema_wg_title3, R.id.tema_wg_title4, R.id.tema_wg_title5)
        private val descIds = intArrayOf(R.id.tema_wg_desc0, R.id.tema_wg_desc1, R.id.tema_wg_desc2, R.id.tema_wg_desc3, R.id.tema_wg_desc4, R.id.tema_wg_desc5)
        private val whenIds = intArrayOf(R.id.tema_wg_when0, R.id.tema_wg_when1, R.id.tema_wg_when2, R.id.tema_wg_when3, R.id.tema_wg_when4, R.id.tema_wg_when5)

        /** Redraws every TEMA widget on the Home screen. */
        fun updateAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, TemaTasksWidget::class.java))
                if (ids.isEmpty()) return
                val views = build(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            }.onFailure { Timber.w(it, "TEMA widget: update failed") }
        }

        /** The options as the planner's «Настройки виджета» reads them. */
        fun options(context: Context): JSONObject {
            val saved = runCatching { JSONObject(state(context).getString(OPTIONS, null) ?: "{}") }.getOrElse { JSONObject() }
            return JSONObject()
                .put("theme", saved.optInt("theme", 0))
                .put("size", saved.optInt("size", 2))
                .put("filter", saved.optInt("filter", 0))
                .put("opacity", saved.optDouble("opacity", 9.0))
                .put("description", saved.optInt("description", 1))
                .put("dateLine", saved.optInt("dateLine", 1))
                .put("completed", saved.optInt("completed", 0))
        }

        fun saveOptions(context: Context, json: String) {
            JSONObject(json) // only valid options are kept
            state(context).edit().putString(OPTIONS, json).apply()
            updateAll(context)
        }

        private fun state(context: Context) = context.getSharedPreferences(STATE, Context.MODE_PRIVATE)

        private val dayFormat get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        private fun today(): String = dayFormat.format(System.currentTimeMillis())

        private fun shift(day: String, days: Int): String {
            val calendar = Calendar.getInstance().apply { time = dayFormat.parse(day) ?: return day }
            calendar.add(Calendar.DAY_OF_YEAR, days)
            return dayFormat.format(calendar.time)
        }

        /** The chosen day; back to today on a new day. */
        private fun selectedDay(context: Context): String {
            val prefs = state(context)
            val day = prefs.getString(DAY, null)
            return if (day == null || prefs.getString(DAY_SET, null) != today()) today() else day
        }

        /** The planner store of this phone (the first account that opened «Задачи»). */
        private fun storeName(context: Context): String? =
            context.getSharedPreferences("tema_planner_registry", Context.MODE_PRIVATE).getStringSet("stores", emptySet()).orEmpty().firstOrNull()

        private fun tasks(context: Context): List<JSONObject>? {
            val store = storeName(context) ?: return null
            val db = runCatching { JSONObject(context.getSharedPreferences(store, Context.MODE_PRIVATE).getString("db", null) ?: "{}") }.getOrNull() ?: return null
            val list = mutableListOf<JSONObject>()
            db.keys().forEach { key ->
                if (!key.startsWith("task-")) return@forEach
                runCatching { JSONObject(db.getString(key)) }.getOrNull()?.takeIf { it.optString("date").isNotEmpty() }?.let { list += it.put("id", key) }
            }
            return list
        }

        private fun broadcast(context: Context, request: Int, intent: Intent): PendingIntent =
            PendingIntent.getBroadcast(context, request, intent.setClass(context, TemaTasksWidget::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        /** Opens TEMA on the «Задачи» tab, on [op] (show the day, a new task, or a task). */
        private fun open(context: Context, request: Int, op: String, day: String, task: String? = null): PendingIntent? {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(TemaWidgetRoute.EXTRA_OP, op)
                .putExtra(TemaWidgetRoute.EXTRA_DATE, day)
            if (task != null) intent.putExtra(TemaWidgetRoute.EXTRA_TASK, task)
            return PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        internal fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.tema_tasks_widget)
            val options = options(context)
            val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val light = when (options.optInt("theme")) {
                1 -> true
                2 -> !night
                else -> false
            }
            val ink = if (light) 0xFF1D1F27.toInt() else 0xFFFFFFFF.toInt()
            val muted = if (light) 0xFF6B6E78.toInt() else 0xFFA0A2AA.toInt()
            val blue = if (light) 0xFF2F4F9E.toInt() else 0xFF7CA7FF.toInt()
            val red = if (light) 0xFFC0353A.toInt() else 0xFFFF6B6B.toInt()
            views.setInt(R.id.tema_wg_bg, "setColorFilter", if (light) 0xFFFFFFFF.toInt() else 0xFF1C1C20.toInt())
            val level = options.optDouble("opacity", 9.0).coerceIn(0.0, 10.0)
            views.setInt(R.id.tema_wg_bg, "setImageAlpha", (255 * (0.1 + 0.9 * level / 10.0)).toInt().coerceIn(0, 255))
            listOf(R.id.tema_wg_cal, R.id.tema_wg_prev, R.id.tema_wg_next, R.id.tema_wg_add).forEach { views.setInt(it, "setColorFilter", ink) }
            views.setTextColor(R.id.tema_wg_month, ink)

            val day = selectedDay(context)
            val todayText = today()
            val selected = dayFormat.parse(day) ?: java.util.Date()
            views.setTextViewText(R.id.tema_wg_month, SimpleDateFormat("LLLL", Locale.getDefault()).format(selected).lowercase(Locale.getDefault()))
            views.setOnClickPendingIntent(R.id.tema_wg_prev, broadcast(context, 1, Intent(ACTION_DAY).putExtra(EXTRA_TO, "prev")))
            views.setOnClickPendingIntent(R.id.tema_wg_next, broadcast(context, 2, Intent(ACTION_DAY).putExtra(EXTRA_TO, "next")))
            views.setOnClickPendingIntent(R.id.tema_wg_cal, broadcast(context, 3, Intent(ACTION_DAY).putExtra(EXTRA_TO, "today")))
            open(context, 4, "new", day)?.let { views.setOnClickPendingIntent(R.id.tema_wg_add, it) }

            val all = tasks(context)
            // The week of the chosen day, Monday first, with a dot on the days that have open tasks.
            val monday = Calendar.getInstance().apply {
                time = selected
                add(Calendar.DAY_OF_YEAR, -((get(Calendar.DAY_OF_WEEK) + 5) % 7))
            }
            val names = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")
            for (i in 0 until 7) {
                val date = dayFormat.format(monday.time)
                views.setTextViewText(dowIds[i], names[i])
                views.setTextColor(dowIds[i], muted)
                views.setTextViewText(numIds[i], monday.get(Calendar.DAY_OF_MONTH).toString())
                views.setTextColor(numIds[i], if (date == day) 0xFFFFFFFF.toInt() else ink)
                views.setInt(
                    numIds[i],
                    "setBackgroundResource",
                    when (date) {
                        day -> R.drawable.tema_wg_sel
                        todayText -> R.drawable.tema_wg_today
                        else -> R.drawable.tema_wg_none
                    },
                )
                val busy = all?.any { it.optString("date") == date && !it.optBoolean("done") } == true
                views.setViewVisibility(dotIds[i], if (busy) View.VISIBLE else View.INVISIBLE)
                views.setOnClickPendingIntent(dayIds[i], broadcast(context, 10 + i, Intent(ACTION_DAY).putExtra(EXTRA_TO, date)))
                monday.add(Calendar.DAY_OF_YEAR, 1)
            }

            // The tasks of the chosen day: open ones first, then by time.
            val showDone = options.optInt("completed") == 1
            val list = all.orEmpty()
                .filter { it.optString("date") == day }
                .filter { showDone || !it.optBoolean("done") }
                .filter {
                    when (options.optInt("filter")) {
                        1 -> it.optString("time").isNotEmpty()
                        2 -> it.optString("time").isEmpty()
                        else -> true
                    }
                }
                .sortedWith(compareBy<JSONObject>({ it.optBoolean("done") }, { it.optString("time").ifEmpty { "99" } }))
            val titleSize = when (options.optInt("size", 2)) {
                0 -> 14f
                1 -> 15f
                else -> 16f
            }
            val now = SimpleDateFormat("HH:mm", Locale.US).format(System.currentTimeMillis())
            val dayLabel = when (day) {
                todayText -> context.getString(R.string.screen_tema_task_today)
                shift(todayText, 1) -> context.getString(R.string.screen_tema_task_tomorrow)
                shift(todayText, -1) -> context.getString(R.string.screen_tema_task_yesterday)
                else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(selected)
            }
            for (i in 0 until ROWS) {
                val task = list.getOrNull(i)
                if (task == null) {
                    views.setViewVisibility(rowIds[i], View.GONE)
                    continue
                }
                val key = task.optString("id")
                val done = task.optBoolean("done")
                val hot = task.optBoolean("important") && !done
                val time = task.optString("time")
                val overdue = !done && (day < todayText || (day == todayText && time.isNotEmpty() && time < now))
                views.setViewVisibility(rowIds[i], View.VISIBLE)
                views.setInt(rowIds[i], "setBackgroundResource", if (hot) R.drawable.tema_wg_hot else R.drawable.tema_wg_row)
                views.setImageViewResource(boxIds[i], if (done) R.drawable.tema_wg_box_done else R.drawable.tema_wg_box)
                val title = (if (hot) "🔥 " else "") + task.optString("title")
                views.setTextViewText(
                    titleIds[i],
                    if (done) {
                        android.text.SpannableString(title).apply { setSpan(android.text.style.StrikethroughSpan(), 0, length, 0) }
                    } else {
                        title
                    },
                )
                views.setTextColor(titleIds[i], if (done) muted else ink)
                views.setTextViewTextSize(titleIds[i], TypedValue.COMPLEX_UNIT_SP, titleSize)
                val desc = task.optString("body").lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (options.optInt("description", 1) == 1 && desc.isNotEmpty()) {
                    views.setViewVisibility(descIds[i], View.VISIBLE)
                    views.setTextViewText(descIds[i], desc)
                    views.setTextColor(descIds[i], muted)
                } else {
                    views.setViewVisibility(descIds[i], View.GONE)
                }
                if (options.optInt("dateLine", 1) == 1) {
                    views.setViewVisibility(whenIds[i], View.VISIBLE)
                    views.setTextViewText(whenIds[i], dayLabel + if (time.isNotEmpty()) ", $time" else "")
                    views.setTextColor(whenIds[i], if (overdue) red else blue)
                } else {
                    views.setViewVisibility(whenIds[i], View.GONE)
                }
                views.setOnClickPendingIntent(boxIds[i], broadcast(context, 100 + Math.floorMod(key.hashCode(), 100_000), Intent(ACTION_TICK).putExtra(EXTRA_KEY, key)))
                open(context, 300_000 + Math.floorMod(key.hashCode(), 100_000), "edit", day, key)?.let { views.setOnClickPendingIntent(textIds[i], it) }
            }
            val more = list.size - ROWS
            views.setViewVisibility(R.id.tema_wg_more, if (more > 0) View.VISIBLE else View.GONE)
            if (more > 0) {
                views.setTextViewText(R.id.tema_wg_more, context.getString(R.string.screen_tema_widget_more, more))
                views.setTextColor(R.id.tema_wg_more, muted)
                open(context, 5, "show", day)?.let { views.setOnClickPendingIntent(R.id.tema_wg_more, it) }
            }
            views.setViewVisibility(R.id.tema_wg_empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.tema_wg_empty, context.getString(if (all == null) R.string.screen_tema_widget_open else R.string.screen_tema_widget_empty))
            views.setTextColor(R.id.tema_wg_empty, muted)
            open(context, 6, "show", day)?.let { views.setOnClickPendingIntent(R.id.tema_wg_empty, it) }
            return views
        }
    }
}
