/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.preferences.impl.root

import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.libraries.designsystem.theme.components.Button
import io.element.android.libraries.designsystem.theme.components.CircularProgressIndicator
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.IconButton
import io.element.android.libraries.designsystem.theme.components.OutlinedButton
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TextField
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.tema.TemaAppeals
import io.element.android.libraries.mediaupload.api.MediaOptimizationConfig
import io.element.android.libraries.mediaupload.api.MediaSenderRoomFactory
import io.element.android.libraries.preferences.api.store.VideoCompressionPreset
import kotlinx.coroutines.launch
import timber.log.Timber

internal fun temaDeviceLine(version: String): String =
    "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} · TEMA $version"

internal fun TemaAppeals.Kind.label(): String = when (this) {
    TemaAppeals.Kind.Bug -> "🐞 Проблема"
    TemaAppeals.Kind.Idea -> "💡 Идея"
}

internal fun TemaAppeals.Status.label(): String = when (this) {
    TemaAppeals.Status.New -> "Новое"
    TemaAppeals.Status.InWork -> "В работе"
    TemaAppeals.Status.Done -> "Решено"
}

internal fun TemaAppeals.Status.color(): Color = when (this) {
    TemaAppeals.Status.New -> Color(0xFF3B82F6)
    TemaAppeals.Status.InWork -> Color(0xFFF59E0B)
    TemaAppeals.Status.Done -> Color(0xFF22A06B)
}

@Composable
private fun TemaDialogScaffold(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ElementTheme.colors.bgCanvasDefault)
                .statusBarsPadding()
                .imePadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = CompoundIcons.ArrowLeft(), contentDescription = null)
                }
                Text(text = title, style = ElementTheme.typography.fontHeadingSmMedium, color = ElementTheme.colors.textPrimary)
            }
            content()
        }
    }
}

@Composable
private fun TemaChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ElementTheme.colors.bgAccentRest else ElementTheme.colors.bgSubtleSecondary)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = text,
            style = ElementTheme.typography.fontBodyMdMedium,
            color = if (selected) ElementTheme.colors.textOnSolidPrimary else ElementTheme.colors.textPrimary,
        )
    }
}

@Composable
internal fun TemaStatusBadge(status: TemaAppeals.Status) {
    Text(
        text = status.label(),
        style = ElementTheme.typography.fontBodyXsMedium,
        color = status.color(),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(status.color().copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** «Написать создателям»: a problem or an idea, with an optional screenshot; the phone and the version go along by themselves. */
@Composable
internal fun TemaAppealFormDialog(
    client: MatrixClient,
    mediaSenderRoomFactory: MediaSenderRoomFactory,
    version: String,
    onDismiss: () -> Unit,
    onSent: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(TemaAppeals.Kind.Bug) }
    var text by remember { mutableStateOf("") }
    var shot by remember { mutableStateOf<Uri?>(null) }
    var sending by remember { mutableStateOf(false) }
    val device = remember(version) { temaDeviceLine(version) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) shot = uri }

    fun send() {
        if (text.isBlank() || sending) return
        sending = true
        scope.launch {
            val result = runCatching {
                val room = TemaAppeals.create(client, kind, device).getOrThrow()
                room.use {
                    val header = if (kind == TemaAppeals.Kind.Bug) "🐞 ПРОБЛЕМА" else "💡 ИДЕЯ"
                    val body = "$header\n${text.trim()}\n\n📱 $device"
                    val html = "<b>$header</b><br>" + text.trim().escapeHtml().replace("\n", "<br>") + "<br><br><i>📱 ${device.escapeHtml()}</i>"
                    room.liveTimeline.sendMessage(body = body, htmlBody = html, intentionalMentions = emptyList()).getOrThrow()
                    shot?.let { uri ->
                        mediaSenderRoomFactory.create(client, room).sendMedia(
                            uri = uri,
                            mimeType = context.contentResolver.getType(uri) ?: "image/jpeg",
                            mediaOptimizationConfig = MediaOptimizationConfig(
                                compressImages = true,
                                videoCompressionPreset = VideoCompressionPreset.STANDARD,
                            ),
                        ).onFailure { Timber.w(it, "TEMA appeals: screenshot not sent") }
                    }
                }
            }
            sending = false
            result
                .onSuccess {
                    Toast.makeText(context, "Обращение отправлено. Ответ придёт в «Мои обращения»", Toast.LENGTH_LONG).show()
                    onSent()
                }
                .onFailure {
                    Timber.w(it, "TEMA appeals: not sent")
                    Toast.makeText(context, "Не удалось отправить. Проверьте интернет и попробуйте ещё раз", Toast.LENGTH_LONG).show()
                }
        }
    }

    TemaDialogScaffold(title = "Написать создателям", onDismiss = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = "Сообщите о проблеме или предложите идею. Ответ придёт сюда же, в «Мои обращения».",
                style = ElementTheme.typography.fontBodySmRegular,
                color = ElementTheme.colors.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TemaAppeals.Kind.entries.forEach { k ->
                    TemaChip(text = k.label(), selected = kind == k, onClick = { kind = k }, modifier = Modifier.weight(1f))
                }
            }
            TextField(
                value = text,
                onValueChange = { text = it },
                placeholder = "Опишите, что случилось или что хотите добавить",
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp),
            )
            OutlinedButton(
                text = if (shot == null) "📎 Прикрепить скриншот" else "✓ Скриншот прикреплён — заменить",
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Автоматически приложится: $device",
                style = ElementTheme.typography.fontBodySmRegular,
                color = ElementTheme.colors.textSecondary,
            )
            Button(
                text = "Отправить",
                onClick = ::send,
                enabled = text.isNotBlank() && !sending,
                showProgress = sending,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** «Мои обращения» (a user) or «Обращения пользователей» (the support account). */
@Composable
internal fun TemaAppealListDialog(
    client: MatrixClient,
    isSupport: Boolean,
    onOpen: (RoomId) -> Unit,
    onDismiss: () -> Unit,
) {
    var appeals by remember { mutableStateOf<List<TemaAppeals.Appeal>?>(null) }
    var filter by remember { mutableStateOf<TemaAppeals.Status?>(null) }
    LaunchedEffect(Unit) {
        appeals = TemaAppeals.list(client).getOrElse { emptyList() }
    }
    TemaDialogScaffold(title = if (isSupport) "Обращения пользователей" else "Мои обращения", onDismiss = onDismiss) {
        if (isSupport) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                TemaChip(text = "Все", selected = filter == null, onClick = { filter = null })
                TemaAppeals.Status.entries.forEach { s ->
                    TemaChip(text = s.label(), selected = filter == s, onClick = { filter = s })
                }
            }
        }
        val list = appeals
        when {
            list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            list.none { filter == null || it.status == filter } -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = "Пока пусто", color = ElementTheme.colors.textSecondary)
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(list.filter { filter == null || it.status == filter }, key = { it.roomId.value }) { appeal ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(appeal.roomId) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Text(text = if (appeal.kind == TemaAppeals.Kind.Bug) "🐞" else "💡", style = ElementTheme.typography.fontHeadingSmMedium)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (isSupport) appeal.otherName.ifBlank { "Пользователь" } else appeal.kind.label().drop(3),
                                    style = ElementTheme.typography.fontBodyLgMedium,
                                    color = ElementTheme.colors.textPrimary,
                                )
                                if (appeal.unread) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(ElementTheme.colors.bgAccentRest))
                                }
                            }
                            Text(
                                text = appeal.device.ifBlank { appeal.kind.label() },
                                style = ElementTheme.typography.fontBodySmRegular,
                                color = ElementTheme.colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                        TemaStatusBadge(appeal.status)
                    }
                }
            }
        }
    }
}

private fun String.escapeHtml(): String = buildString(length) {
    for (c in this@escapeHtml) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> append(c)
        }
    }
}
