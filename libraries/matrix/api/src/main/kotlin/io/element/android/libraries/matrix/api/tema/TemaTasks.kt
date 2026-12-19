/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.api.tema

import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

/**
 * A TEMA task («Задача»).
 *
 * In a 1:1 chat one person sets it for the other: it is pinned at the top of the chat for both, and either can tick it.
 * It lives in the room state (type [TemaTasks.STATE_TYPE], one state key per task), so both phones see the same task.
 * A personal task ([roomId] null) is only for me: it lives in my account data.
 */
data class TemaTask(
    val id: String,
    /** The chat the task belongs to, or null for a personal task. */
    val roomId: String?,
    /** The user who set the task. */
    val from: String,
    /** The user the task is for. */
    val to: String,
    /** Display name of [from], when known. */
    val fromName: String?,
    val title: String,
    /** The description, as HTML (b / i / del / br). */
    val descHtml: String,
    /** Day, "yyyy-MM-dd", or null when the task has no date. */
    val date: String?,
    /** Time, "HH:mm", or null when the task has no time. */
    val time: String?,
    /** Minutes before the time at which «ВЫПОЛНИТЕ ЗАДАЧУ:» comes, or null for no reminder. */
    val remindMinutes: Int?,
    /** Urgent (🔥). */
    val hot: Boolean,
    val done: Boolean,
    /** Pinned at the top of its chat. */
    val pinned: Boolean,
    val updatedAt: Long,
) {
    /** When the task is due: the date and time, or the end of the day when it has no time; null without a date. */
    val dueAtMillis: Long?
        get() = date?.let { d ->
            runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse("$d ${time ?: "23:59"}")?.time }.getOrNull()
        }

    /** When the reminder comes, or null. */
    val remindAtMillis: Long?
        get() {
            val minutes = remindMinutes ?: return null
            if (time == null) return null
            return dueAtMillis?.minus(minutes * 60_000L)
        }

    fun isOverdue(now: Long = System.currentTimeMillis()): Boolean {
        val due = dueAtMillis ?: return false
        return !done && due < now
    }
}

object TemaTasks {
    /** Room state event type of a shared task; the state key is the task id. */
    const val STATE_TYPE = "kg.tema.task"

    /** Account data type holding my personal tasks. */
    const val PERSONAL_TYPE = "kg.tema.personal_tasks"

    /** Mark of the «ВЫПОЛНИТЕ ЗАДАЧУ:» message: only the person the task is for sees it. */
    const val NOTE_MARK = "tasknote"

    /** Id prefix of the scheduled reminders of tasks: "task:<taskId>:<atMillis>". */
    const val SCHEDULE_PREFIX = "task:"

    /** All known tasks, by session id. */
    private val tasks = MutableStateFlow<Map<String, List<TemaTask>>>(emptyMap())
    private val mutex = Mutex()

    fun flow(sessionId: String): Flow<List<TemaTask>> = tasks.map { it[sessionId].orEmpty() }

    fun current(sessionId: String): List<TemaTask> = tasks.value[sessionId].orEmpty()

    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

    /** The HTML of the «ВЫПОЛНИТЕ ЗАДАЧУ:» message of [task]. */
    fun noteHtml(task: TemaTask): String = TemaExpiry.mark(NOTE_MARK, task.id) + "<b>ВЫПОЛНИТЕ ЗАДАЧУ:</b><br>" + task.title.escapeHtml()

    fun noteBody(task: TemaTask): String = "ВЫПОЛНИТЕ ЗАДАЧУ: " + task.title

    fun doneHtml(task: TemaTask): String = "<b>✅ ЗАДАЧА ВЫПОЛНЕНА:</b><br>" + task.title.escapeHtml()

    fun doneBody(task: TemaTask): String = "✅ ЗАДАЧА ВЫПОЛНЕНА: " + task.title

    /** Reads every task again: those of my 1:1 chats and my personal ones. */
    suspend fun refresh(client: MatrixClient): Result<Unit> = mutex.withLock {
        runCatching {
            val me = client.sessionId.value
            val roomIds = directRoomIds(client)
            val shared = roomIds.flatMap { roomId ->
                fetchRoom(client, roomId).getOrElse {
                    Timber.w(it, "TEMA tasks: room $roomId not read")
                    // Keep what we knew about this room.
                    current(me).filter { t -> t.roomId == roomId }
                }
            }
            val personal = fetchPersonal(client).getOrThrow()
            tasks.update { it + (me to (shared + personal)) }
        }.onFailure { Timber.w(it, "TEMA tasks: refresh failed") }
    }

    /** Reads the tasks of one chat again (when it is opened). */
    suspend fun refreshRoom(client: MatrixClient, roomId: String): Result<Unit> = mutex.withLock {
        fetchRoom(client, roomId).map { list ->
            val me = client.sessionId.value
            tasks.update { all -> all + (me to (all[me].orEmpty().filter { it.roomId != roomId } + list)) }
        }
    }

    /** The task as it is now on the server, or null when it is gone. */
    suspend fun fetchTask(client: MatrixClient, roomId: String?, taskId: String): Result<TemaTask?> {
        val list = if (roomId == null) fetchPersonal(client) else fetchRoom(client, roomId)
        return list.map { all -> all.firstOrNull { it.id == taskId } }
    }

    /** Saves a new or changed task: in the chat's state, or in my account data for a personal task. */
    suspend fun save(client: MatrixClient, task: TemaTask): Result<Unit> {
        // A chat task ticked now (and not already done on the server) gets «✅ ЗАДАЧА ВЫПОЛНЕНА:» in its chat.
        val roomId = task.roomId
        val justDone = roomId != null && task.done &&
            fetchTask(client, roomId, task.id).getOrNull()?.done != true
        val result = store(client, task)
        if (justDone && roomId != null && result.isSuccess) {
            runCatching {
                client.getJoinedRoom(RoomId(roomId))?.use { room ->
                    room.liveTimeline.sendMessage(body = doneBody(task), htmlBody = doneHtml(task), intentionalMentions = emptyList())
                        .onFailure { Timber.w(it, "TEMA tasks: done note not sent") }
                }
            }.onFailure { Timber.w(it, "TEMA tasks: done note not sent") }
        }
        return result
    }

    private suspend fun store(client: MatrixClient, task: TemaTask): Result<Unit> = mutex.withLock {
        val me = client.sessionId.value
        val saved = task.copy(updatedAt = System.currentTimeMillis())
        val result = if (saved.roomId == null) {
            fetchPersonal(client).mapCatching { list ->
                val newList = list.filter { it.id != saved.id } + saved
                val array = JSONArray()
                newList.forEach { array.put(it.toJson().put("id", it.id)) }
                client.temaRawRequest(
                    "PUT",
                    "/_matrix/client/v3/user/${me.enc()}/account_data/$PERSONAL_TYPE",
                    JSONObject().put("tasks", array).toString(),
                ).getOrThrow()
                Unit
            }
        } else {
            client.temaRawRequest(
                "PUT",
                "/_matrix/client/v3/rooms/${saved.roomId.enc()}/state/$STATE_TYPE/${saved.id.enc()}",
                saved.toJson().toString(),
            ).map { }
        }
        result.onSuccess {
            tasks.update { all -> all + (me to (all[me].orEmpty().filter { it.id != saved.id } + saved)) }
        }.onFailure { Timber.w(it, "TEMA tasks: save failed") }
    }

    private suspend fun directRoomIds(client: MatrixClient): Set<String> {
        val body = client.temaRawRequest("GET", "/_matrix/client/v3/user/${client.sessionId.value.enc()}/account_data/m.direct")
            .getOrElse { if (it.message?.startsWith("HTTP 404") == true) "{}" else throw it }
        val json = JSONObject(body.ifBlank { "{}" })
        val ids = mutableSetOf<String>()
        json.keys().forEach { user ->
            val rooms = json.optJSONArray(user) ?: return@forEach
            for (i in 0 until rooms.length()) ids += rooms.optString(i)
        }
        return ids.filter { it.isNotEmpty() }.toSet()
    }

    private suspend fun fetchRoom(client: MatrixClient, roomId: String): Result<List<TemaTask>> =
        client.temaRawRequest("GET", "/_matrix/client/v3/rooms/${roomId.enc()}/state").mapCatching { body ->
            val events = JSONArray(body)
            val names = mutableMapOf<String, String>()
            val raw = mutableListOf<Pair<String, JSONObject>>()
            for (i in 0 until events.length()) {
                val event = events.optJSONObject(i) ?: continue
                val content = event.optJSONObject("content") ?: continue
                when (event.optString("type")) {
                    "m.room.member" -> content.optString("displayname").takeIf { it.isNotEmpty() }?.let { names[event.optString("state_key")] = it }
                    STATE_TYPE -> if (content.length() > 0 && !content.optBoolean("deleted")) raw += event.optString("state_key") to content
                }
            }
            raw.mapNotNull { (id, content) -> content.toTask(id, roomId, names) }
        }

    private suspend fun fetchPersonal(client: MatrixClient): Result<List<TemaTask>> {
        val me = client.sessionId.value
        return client.temaRawRequest("GET", "/_matrix/client/v3/user/${me.enc()}/account_data/$PERSONAL_TYPE")
            .recoverCatching { if (it.message?.startsWith("HTTP 404") == true) "{}" else throw it }
            .mapCatching { body ->
                val array = JSONObject(body.ifBlank { "{}" }).optJSONArray("tasks") ?: JSONArray()
                (0 until array.length()).mapNotNull { i ->
                    val content = array.optJSONObject(i) ?: return@mapNotNull null
                    content.toTask(content.optString("id"), null, emptyMap())
                }
            }
    }

    private fun TemaTask.toJson(): JSONObject = JSONObject()
        .put("from", from)
        .put("to", to)
        .put("title", title)
        .put("desc", descHtml)
        .put("date", date.orEmpty())
        .put("time", time.orEmpty())
        .put("rem", remindMinutes ?: -1)
        .put("hot", hot)
        .put("done", done)
        .put("pin", pinned)
        .put("ts", updatedAt)

    private fun JSONObject.toTask(id: String, roomId: String?, names: Map<String, String>): TemaTask? {
        val title = optString("title")
        if (id.isEmpty() || title.isEmpty()) return null
        val from = optString("from")
        return TemaTask(
            id = id,
            roomId = roomId,
            from = from,
            to = optString("to"),
            fromName = names[from],
            title = title,
            descHtml = optString("desc"),
            date = optString("date").ifEmpty { null },
            time = optString("time").ifEmpty { null },
            remindMinutes = optInt("rem", -1).takeIf { it >= 0 },
            hot = optBoolean("hot"),
            done = optBoolean("done"),
            pinned = optBoolean("pin", true),
            updatedAt = optLong("ts"),
        )
    }

    private fun String.enc(): String = URLEncoder.encode(this, "UTF-8").replace("+", "%20")

    private fun String.escapeHtml(): String = buildString(length) {
        for (c in this@escapeHtml) {
            when (c) {
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '&' -> append("&amp;")
                '"' -> append("&quot;")
                else -> append(c)
            }
        }
    }
}
