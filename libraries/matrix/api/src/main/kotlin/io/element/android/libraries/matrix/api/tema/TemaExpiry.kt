/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.api.tema

/**
 * TEMA disappearing messages.
 *
 * A message that must disappear carries an empty marker at the end of its HTML body:
 * `<span data-tema-expires="1767225600000"></span>`, the time (in ms since epoch) after which it is gone.
 * Every TEMA app hides the message once that time has passed and the sender's app deletes it for everyone.
 */
object TemaExpiry {
    const val ATTRIBUTE = "data-tema-expires"

    /**
     * Invisible TEMA marks. The server-side SDK cleans message HTML and drops unknown attributes such as `data-tema-…`,
     * so every mark is also written in `data-mx-maths` (an attribute the cleaning keeps), as `tema:<name>=<value>`.
     * Both forms are read.
     */
    fun mark(name: String, value: String): String =
        "<span data-tema-$name=\"$value\" data-mx-maths=\"tema:$name=$value\"></span>"

    /** Mark of a message sent in hidden-message mode: only its sender sees it. */
    const val HIDDEN_MARK = "hidden"

    /** The value of the mark [name] in [html], or null. */
    fun readMark(html: String?, name: String): String? {
        if (html == null || !html.contains(name)) return null
        return Regex("""(?:data-tema-$name="|tema:$name=)([^"&<]*)""").find(html)?.groupValues?.get(1)
    }

    /** Marker of the chat-wide setting message: `<span data-tema-timer="900"></span>`, 0 meaning off. */
    const val TIMER_ATTRIBUTE = "data-tema-timer"

    /** The chat-wide lifetime announced by this message: seconds, 0 when turned off, null when it is not a setting message. */
    fun timerSetting(html: String?): Long? = readMark(html, "timer")?.toLongOrNull()

    /** HTML body of the message that tells everyone in the chat the new setting. */
    fun timerAnnouncementHtml(text: String, seconds: Long?): String =
        text.escapeHtml() + mark("timer", "${seconds ?: 0}")

    /** "5 мин", "1 ч"… for the setting message and the menus. */
    fun longLabel(seconds: Long): String = when {
        seconds < 3_600 -> "${seconds / 60} мин"
        else -> "${seconds / 3_600} ч"
    }

    /** The lifetimes offered in the app, in seconds: 5 min, 15 min, 1 h, 3 h, 24 h. */
    val LIFETIMES_SECONDS = listOf(300L, 900L, 3_600L, 10_800L, 86_400L)


    /** The expiry time written in [html], or null if the message does not disappear. */
    fun expiresAt(html: String?): Long? = readMark(html, "expires")?.toLongOrNull()

    /** Returns the HTML body to send so the message disappears at [expiresAtMillis]. */
    fun withMarker(plainText: String, html: String?, expiresAtMillis: Long): String {
        val base = html ?: plainText.escapeHtml().replace("\n", "<br>")
        return base + mark("expires", "$expiresAtMillis")
    }

    /**
     * The chat-wide setting travels invisibly inside every message sent in the chat:
     * `<span data-tema-vanish="900@1767225600000"></span>` = lifetime in seconds (0 = off) @ when it was changed.
     * Each TEMA app follows the most recently changed setting it sees, so no "turned on/off" message is needed.
     */
    const val SETTING_ATTRIBUTE = "data-tema-vanish"

    /** (seconds, changedAtMillis) carried by this message, or null. */
    fun setting(html: String?): Pair<Long, Long>? {
        val parts = readMark(html, "vanish")?.split("@") ?: return null
        val seconds = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val changedAt = parts.getOrNull(1)?.toLongOrNull() ?: return null
        return seconds to changedAt
    }

    /** Adds the invisible setting marker (see [SETTING_ATTRIBUTE]) to a message. */
    fun withSetting(plainText: String, html: String?, seconds: Long, changedAtMillis: Long): String {
        val base = html ?: plainText.escapeHtml().replace("\n", "<br>")
        return base + mark("vanish", "$seconds@$changedAtMillis")
    }

    /** Short label for a lifetime: "5m", "1h"... in Russian. */
    fun shortLabel(seconds: Long): String = when {
        seconds < 3_600 -> "${seconds / 60}м"
        else -> "${seconds / 3_600}ч"
    }

    /** Countdown text for the time left: "4:59", "59:12", "2:59:59", "23ч". */
    fun countdown(millisLeft: Long): String {
        val total = (millisLeft.coerceAtLeast(0) + 999) / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return when {
            h >= 10 -> "${h}ч"
            h > 0 -> "%d:%02d:%02d".format(h, m, s)
            else -> "%d:%02d".format(m, s)
        }
    }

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

/** The TEMA expiry time of this event content, or null if it does not disappear. */
fun io.element.android.libraries.matrix.api.timeline.item.event.EventContent?.temaExpiresAt(): Long? {
    val message = this as? io.element.android.libraries.matrix.api.timeline.item.event.MessageContent ?: return null
    val html = when (val type = message.type) {
        is io.element.android.libraries.matrix.api.timeline.item.event.TextMessageType -> type.formatted?.body
        is io.element.android.libraries.matrix.api.timeline.item.event.NoticeMessageType -> type.formatted?.body
        is io.element.android.libraries.matrix.api.timeline.item.event.EmoteMessageType -> type.formatted?.body
        else -> null
    }
    return TemaExpiry.expiresAt(html)
}

/** The chat-wide disappearing setting carried invisibly by this message: (seconds, changedAt), or null. */
fun io.element.android.libraries.matrix.api.timeline.item.event.EventContent?.temaVanishSetting(): Pair<Long, Long>? {
    val message = this as? io.element.android.libraries.matrix.api.timeline.item.event.MessageContent ?: return null
    return TemaExpiry.setting(message.type.temaHtml())
}

/** The chat-wide disappearing setting announced by this event: seconds, 0 for off, or null if it is not such a message. */
fun io.element.android.libraries.matrix.api.timeline.item.event.EventContent?.temaTimerSetting(): Long? {
    val message = this as? io.element.android.libraries.matrix.api.timeline.item.event.MessageContent ?: return null
    val html = when (val type = message.type) {
        is io.element.android.libraries.matrix.api.timeline.item.event.TextMessageType -> type.formatted?.body
        is io.element.android.libraries.matrix.api.timeline.item.event.NoticeMessageType -> type.formatted?.body
        else -> null
    }
    return TemaExpiry.timerSetting(html)
}

/**
 * TEMA reminders ("Уведомление"): a message the phone sends to the chat at a chosen time.
 * `<span data-tema-reminder="all">` — a normal message for everyone, shown with the "🔔 Уведомление" label;
 * `<span data-tema-reminder="me">` — a hidden message: TEMA shows it only to the person who sent it.
 */
object TemaReminder {
    const val ATTRIBUTE = "data-tema-reminder"
    const val FOR_ALL = "all"
    const val ONLY_ME = "me"

    /** [FOR_ALL], [ONLY_ME], or null when this is not a reminder. */
    fun kind(html: String?): String? = TemaExpiry.readMark(html, "reminder")

    /** The HTML body of a reminder: the marker, then the user's formatted text. */
    fun html(textHtml: String, onlyMe: Boolean): String =
        TemaExpiry.mark("reminder", if (onlyMe) ONLY_ME else FOR_ALL) + textHtml
}

/** The formatted (HTML) body of a text-like message, or null. */
fun io.element.android.libraries.matrix.api.timeline.item.event.MessageType.temaHtml(): String? = when (this) {
    is io.element.android.libraries.matrix.api.timeline.item.event.TextMessageType -> formatted?.body
    is io.element.android.libraries.matrix.api.timeline.item.event.NoticeMessageType -> formatted?.body
    is io.element.android.libraries.matrix.api.timeline.item.event.EmoteMessageType -> formatted?.body
    else -> null
}

/**
 * True for TEMA messages that must not show up for this user outside the chat screen (room list, notifications):
 * the chat-wide "disappearing messages" setting messages, and "only me" reminders sent by someone else.
 */
fun io.element.android.libraries.matrix.api.timeline.item.event.MessageType.temaIsHiddenFromOthers(isOutgoing: Boolean): Boolean {
    val body = (this as? io.element.android.libraries.matrix.api.timeline.item.event.TextMessageType)?.body.orEmpty().trimStart()
    if (body.startsWith("⏱ Исчезающие сообщения в") || body.startsWith("⏱ Disappearing messages are o")) return true
    val html = temaHtml() ?: return false
    if (TemaExpiry.timerSetting(html) != null) return true
    // «ВЫПОЛНИТЕ ЗАДАЧУ:» is for the person the task is for, not for the one who set it (whose phone sends it).
    if (isOutgoing && TemaExpiry.readMark(html, TemaTasks.NOTE_MARK) != null) return true
    return !isOutgoing && (TemaReminder.kind(html) == TemaReminder.ONLY_ME || TemaExpiry.readMark(html, TemaExpiry.HIDDEN_MARK) != null)
}

fun io.element.android.libraries.matrix.api.timeline.item.event.EventContent?.temaReminderKind(): String? {
    val message = this as? io.element.android.libraries.matrix.api.timeline.item.event.MessageContent ?: return null
    return TemaReminder.kind(message.type.temaHtml())
}
