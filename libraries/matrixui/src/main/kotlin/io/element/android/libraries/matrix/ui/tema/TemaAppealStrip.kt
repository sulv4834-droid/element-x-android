/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.ui.tema

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import io.element.android.compound.theme.ElementTheme
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.tema.TemaAppeals
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun TemaAppeals.Status.title() = when (this) {
    TemaAppeals.Status.New -> "Новое"
    TemaAppeals.Status.InWork -> "В работе"
    TemaAppeals.Status.Done -> "Решено"
}

private fun TemaAppeals.Status.tint() = when (this) {
    TemaAppeals.Status.New -> Color(0xFF3B82F6)
    TemaAppeals.Status.InWork -> Color(0xFFF59E0B)
    TemaAppeals.Status.Done -> Color(0xFF22A06B)
}

/**
 * The strip at the top of an appeal: its kind and status. The support account can change the status here;
 * opening a new appeal moves it to «В работе».
 */
@Composable
fun TemaAppealStrip(client: MatrixClient, roomId: RoomId) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isSupport = remember { TemaAppeals.isSupport(client) }
    var current by remember { mutableStateOf<Pair<TemaAppeals.Kind, TemaAppeals.Status>?>(null) }
    LaunchedEffect(roomId) {
        var first = true
        while (true) {
            val read = TemaAppeals.status(client, roomId)
            if (first && isSupport && read?.second == TemaAppeals.Status.New) {
                TemaAppeals.setStatus(client, roomId, TemaAppeals.Status.InWork)
                current = read.first to TemaAppeals.Status.InWork
            } else if (read != null) {
                current = read
            }
            first = false
            delay(30_000)
        }
    }
    val (kind, status) = current ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(ElementTheme.colors.bgSubtleSecondary)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = if (kind == TemaAppeals.Kind.Bug) "🐞 Проблема" else "💡 Идея",
            style = ElementTheme.typography.fontBodySmMedium,
            color = ElementTheme.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        val shown = if (isSupport) TemaAppeals.Status.entries else listOf(status)
        shown.forEach { s ->
            val selected = s == status
            Text(
                text = s.title(),
                style = ElementTheme.typography.fontBodyXsMedium,
                color = if (selected) s.tint() else ElementTheme.colors.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) s.tint().copy(alpha = 0.18f) else Color.Transparent)
                    .then(
                        if (isSupport && !selected) {
                            Modifier.clickable {
                                current = kind to s
                                scope.launch {
                                    TemaAppeals.setStatus(client, roomId, s).onFailure {
                                        current = kind to status
                                        Toast.makeText(context, "Не удалось изменить статус", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
