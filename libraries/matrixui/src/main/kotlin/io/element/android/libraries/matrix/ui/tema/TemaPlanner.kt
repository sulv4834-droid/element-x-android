/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.ui.tema

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JsPromptResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import io.element.android.compound.theme.ElementTheme
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.tema.TemaTask
import io.element.android.libraries.matrix.api.tema.TemaTasks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * The «Задачи» tab: Temur's planner (tasks by day and by date, plans, notes), the same screen as his own app,
 * running inside TEMA. Its storage is a key-value store on this phone, reached through `window.prompt(command, data)`
 * as in his app. Tasks set for me in chats are copied into it; ticking, moving or editing them there goes back to the chat.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TemaPlannerTab(
    client: MatrixClient,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val me = client.sessionId.value
    val isLight = ElementTheme.isLightTheme
    val store = remember(me) { PlannerStore(context, me) }
    val chatTasks by remember(me) { TemaTasks.flow(me) }.collectAsState(initial = TemaTasks.current(me))
    val holder = remember { arrayOfNulls<WebView>(1) }

    LaunchedEffect(Unit) { TemaTasks.refresh(client) }
    // Tasks set for me in chats appear in the planner.
    LaunchedEffect(chatTasks) {
        if (store.importChatTasks(chatTasks.filter { it.to == me })) {
            holder[0]?.evaluateJavascript("window.widgetResume&&window.widgetResume()", null)
        }
    }
    // A tap on the widget («+», a task, a day) while the planner is already open.
    val widgetRoute by TemaWidgetRoute.pending.collectAsState()
    LaunchedEffect(widgetRoute) {
        if (widgetRoute != null) holder[0]?.evaluateJavascript("window.widgetOpen&&window.widgetOpen()", null)
    }
    // A task ticked on the widget while the planner is open.
    LaunchedEffect(Unit) {
        TemaPlannerData.changes.collect { holder[0]?.evaluateJavascript("window.widgetResume&&window.widgetResume()", null) }
    }
    DisposableEffect(Unit) {
        onDispose { holder[0]?.destroy() }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                holder[0] = this
                // The planner lays itself out with 100vh / 100dvh: the WebView must fill the tab, or the viewport height
                // is that of the content and the bottom bar, the week and the dialogs collapse to the top.
                layoutParams = android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
                settings.textZoom = 100
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                setBackgroundColor(if (isLight) 0xFFF2F3F8.toInt() else 0xFF15161E.toInt())
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                        openLink(view.context, request.url.toString())
                        return true
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onJsPrompt(view: WebView, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean {
                        if (message == "widgetIme") {
                            // «+» on the widget: the new task's title gets the keyboard at once.
                            val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                            view.requestFocus()
                            result.confirm(if (imm?.showSoftInput(view, 0) == true) "ok" else "")
                            return true
                        }
                        if (message == "hideKeyboard") {
                            // The planner asks for it when no field has the focus any more (after «✓» on the keyboard).
                            val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                            imm?.hideSoftInputFromWindow(view.windowToken, 0)
                            result.confirm("ok")
                            return true
                        }
                        val answer = runCatching {
                            store.handle(view.context, message.orEmpty(), defaultValue.orEmpty(), isLight) { changed ->
                                syncBack(scope, client, me, changed)
                            }
                        }.getOrElse {
                            Timber.w(it, "TEMA planner: command failed")
                            "error"
                        }
                        result.confirm(answer)
                        return true
                    }
                }
                loadUrl("file:///android_asset/tema_planner.html")
            }
        },
    )
}

/** The chat tasks changed in the planner go back to their chats. */
private fun syncBack(scope: CoroutineScope, client: MatrixClient, me: String, changed: List<PlannerChange>) {
    if (changed.isEmpty()) return
    scope.launch {
        changed.forEach { change ->
            val task = TemaTasks.current(me).firstOrNull { it.id == change.taskId } ?: return@forEach
            val updated = task.copy(
                title = change.title.ifEmpty { task.title },
                date = change.date,
                time = change.time,
                done = change.done,
                hot = change.important,
            )
            if (updated != task) TemaTasks.save(client, updated)
        }
    }
}

private fun openLink(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Opens the phone's settings for notifications or exact alarms («Уведомления» in the planner's menu). */
private fun openPermissionSettings(context: Context, kind: String) {
    val intent = when {
        kind == "exact" && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
            Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
        kind == "overlay" -> Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))
        else -> Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** What changed in the planner for a task that came from a chat. */
private data class PlannerChange(val taskId: String, val title: String, val date: String?, val time: String?, val done: Boolean, val important: Boolean)

/**
 * The planner's storage: keys → JSON strings, as in Temur's app ("task-…", "type:…", "tag:…", plans, notes).
 * Kept on this phone in shared preferences, one entry per session.
 */
private class PlannerStore(context: Context, sessionId: String) {
    private val appContext = context.applicationContext
    private val name = TemaPlannerData.storeName(sessionId)
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private var db: JSONObject = readDb()

    private fun readDb(): JSONObject = runCatching { JSONObject(prefs.getString(DB, null) ?: "{}") }.getOrElse { JSONObject() }
    private val signatures: JSONObject = runCatching { JSONObject(prefs.getString(SIGS, null) ?: "{}") }.getOrElse { JSONObject() }
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        TemaPlannerReminders.registerStore(appContext, name)
        TemaPlannerReminders.reschedule(appContext, name, db)
    }

    private fun persist() {
        prefs.edit().putString(DB, db.toString()).putString(SIGS, signatures.toString()).commit()
        TemaPlannerReminders.reschedule(appContext, name, db)
        TemaTasksWidget.updateAll(appContext)
    }

    private fun key(task: TemaTask) = CHAT_PREFIX + task.id

    private fun signature(title: String, date: String?, time: String?, done: Boolean, hot: Boolean) =
        listOf(title, date.orEmpty(), time.orEmpty(), done.toString(), hot.toString()).joinToString("|")

    /** Copies the chat tasks into the planner; returns true when something changed. */
    @Synchronized
    fun importChatTasks(tasks: List<TemaTask>): Boolean {
        var changed = false
        tasks.forEach { task ->
            val k = key(task)
            val sig = signature(task.title, task.date, task.time, task.done, task.hot)
            if (db.has(k) && signatures.optString(task.id) == sig) return@forEach
            val record = db.optString(k).takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: JSONObject()
                    .put("created", System.currentTimeMillis())
                    // The chat already brings «ВЫПОЛНИТЕ ЗАДАЧУ:» for it; the planner adds no reminder of its own.
                    .put("leads", "off")
                    .put("body", buildString {
                        append(task.descPlain())
                        if (task.roomId != null) {
                            if (isNotEmpty()) append('\n')
                            append("💬 от ").append(task.fromName ?: task.from)
                        }
                    })
            record.put("id", k)
                .put("title", task.title)
                .put("date", task.date.orEmpty())
                .put("time", task.time.orEmpty())
                .put("done", task.done)
                .put("important", task.hot)
            db.put(k, record.toString())
            signatures.put(task.id, sig)
            changed = true
        }
        if (changed) persist()
        return changed
    }

    @Synchronized
    fun handle(context: Context, command: String, data: String, isLight: Boolean, onChatChange: (List<PlannerChange>) -> Unit): String {
        val result = when {
            command == "all" -> {
                // The widget may have ticked something since: read the phone's copy again.
                db = readDb()
                val changes = chatChanges()
                if (changes.isNotEmpty()) mainHandler.post { onChatChange(changes) }
                db.toString()
            }
            command == "widgetRoute" -> TemaWidgetRoute.take().orEmpty()
            command == "widgetOptions" -> TemaTasksWidget.options(context).toString()
            command == "saveWidgetOptions" -> {
                TemaTasksWidget.saveOptions(context, data)
                "ok"
            }
            command.startsWith("put/") -> {
                db.put(command.removePrefix("put/"), data)
                "ok"
            }
            command.startsWith("del/") -> {
                db.remove(command.removePrefix("del/"))
                "ok"
            }
            command.startsWith("bak/") -> "ok"
            command == "finishTask" || command == "restoreTask" -> {
                TemaPlannerData.finish(db, data, command == "finishTask")
                "ok"
            }
            command == "reschedule" || command == "movePlan" -> {
                val change = JSONObject(data)
                db.put(change.getString("id"), change.getString("next"))
                "ok"
            }
            command == "resolvedTheme" -> if (isLight) "light" else "dark"
            command == "reminderStatus" -> JSONObject()
                .put("notify", androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled())
                .put("exact", TemaPlannerReminders.canScheduleExact(context))
                .put("overlay", false)
                .toString()
            command == "reminderPermission" -> {
                openPermissionSettings(context, data)
                "ok"
            }
            command == "getAppearance" -> prefs.getString(APPEARANCE, "").orEmpty()
            command == "saveAppearance" -> {
                prefs.edit().putString(APPEARANCE, data).apply()
                "ok"
            }
            command == "open" -> {
                openLink(context, data)
                ""
            }
            command == "copy" -> {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("TEMA", data))
                "ok"
            }
            command in READ_ONLY -> ""
            else -> "ok"
        }
        if (command.startsWith("put/") || command.startsWith("del/") || command == "finishTask" || command == "restoreTask" ||
            command == "reschedule" || command == "movePlan") {
            persist()
            val changes = chatChanges()
            if (changes.isNotEmpty()) mainHandler.post { onChatChange(changes) }
        }
        return result
    }

    /** The chat tasks whose title, date, time, tick or 🔥 was changed in the planner. */
    private fun chatChanges(): List<PlannerChange> {
        val changes = mutableListOf<PlannerChange>()
        db.keys().forEach { k ->
            if (!k.startsWith(CHAT_PREFIX)) return@forEach
            val taskId = k.removePrefix(CHAT_PREFIX)
            val record = runCatching { JSONObject(db.getString(k)) }.getOrNull() ?: return@forEach
            val title = record.optString("title")
            val date = record.optString("date").ifEmpty { null }
            val time = record.optString("time").ifEmpty { null }
            val done = record.optBoolean("done")
            val important = record.optBoolean("important")
            val sig = signature(title, date, time, done, important)
            if (signatures.optString(taskId) != sig) {
                signatures.put(taskId, sig)
                changes += PlannerChange(taskId, title, date, time, done, important)
            }
        }
        if (changes.isNotEmpty()) persist()
        return changes
    }

    companion object {
        private const val DB = "db"
        private const val SIGS = "sigs"
        private const val APPEARANCE = "appearance"
        private const val CHAT_PREFIX = "task-tm"
        private val READ_ONLY = setOf(
            "soundSettings", "doneTone", "soundTitle", "soundImportAvailable",
        )
    }
}

/** The planner's data on this phone, shared by its tab, its reminders and the Home screen widget. */
internal object TemaPlannerData {
    /** Ticks or unticks in [db] (from the widget) are announced here, so an open planner reloads. */
    val changes = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    fun storeName(sessionId: String) = "tema_planner_" + sessionId.hashCode()

    /** Ticks a task; a repeating one moves to its next date instead, until its last date. */
    fun finish(db: JSONObject, id: String, done: Boolean) {
        val task = JSONObject(db.getString(id))
        val date = task.optString("date")
        if (done && task.optString("repeatUnit").isNotEmpty() && date.isNotEmpty()) {
            val next = nextDate(task, date)
            val until = task.optString("repeatUntil")
            if (next != null && (until.isEmpty() || next <= until)) {
                db.put(id, task.put("date", next).toString())
                return
            }
        }
        db.put(id, task.put("done", done).toString())
    }

    /**
     * The next day of a repeating task after [date], as Temur's app counts it: every N days; every N weeks on the chosen
     * weekdays ("024" = пн, ср, пт); every N months or years on the day of its first date (the 31st becomes the 30th…).
     */
    private fun nextDate(task: JSONObject, date: String): String? {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val current = runCatching { format.parse(date) }.getOrNull() ?: return null
        val anchor = runCatching { format.parse(task.optString("repeatAnchor").ifEmpty { date }) }.getOrNull() ?: current
        val every = task.optInt("repeatEvery", 1).coerceAtLeast(1)
        val calendar = Calendar.getInstance()
        fun day(c: Calendar) = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 // 0 = Monday
        return when (task.optString("repeatUnit")) {
            "day" -> {
                calendar.time = current
                calendar.add(Calendar.DAY_OF_YEAR, every)
                format.format(calendar.time)
            }
            "week" -> {
                calendar.time = anchor
                val anchorMonday = (calendar.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -day(this)) }
                val days = task.optString("repeatDays").mapNotNull { it.digitToIntOrNull() }.toSet().ifEmpty { setOf(day(calendar)) }
                calendar.time = current
                repeat(7 * every + 7) {
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                    val monday = (calendar.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -day(this)) }
                    val weeks = Math.round((monday.timeInMillis - anchorMonday.timeInMillis) / (7 * 86_400_000.0))
                    if (weeks % every == 0L && day(calendar) in days) return format.format(calendar.time)
                }
                null
            }
            "month", "year" -> {
                val field = if (task.optString("repeatUnit") == "month") Calendar.MONTH else Calendar.YEAR
                var step = every
                while (step < 12_000) {
                    calendar.time = anchor
                    calendar.add(field, step)
                    if (calendar.time.after(current)) return format.format(calendar.time)
                    step += every
                }
                null
            }
            else -> null
        }
    }

}
