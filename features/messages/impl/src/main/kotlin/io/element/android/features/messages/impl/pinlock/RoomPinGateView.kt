/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.pinlock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TextButton

private const val PIN_LENGTH = 4

/**
 * Shown instead of a room protected by a PIN, until the right PIN is entered.
 */
@Composable
fun RoomPinGateView(
    showWrongPin: Boolean,
    onPinEntered: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pin by remember { mutableStateOf("") }
    var wrongPinShown by remember { mutableStateOf(false) }
    LaunchedEffect(showWrongPin) {
        if (showWrongPin) {
            pin = ""
            wrongPinShown = true
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ElementTheme.colors.bgCanvasDefault)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(ElementTheme.colors.bgAccentRest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CompoundIcons.LockSolid(),
                        contentDescription = null,
                        tint = ElementTheme.colors.textOnSolidPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.screen_tema_room_pin_gate_title),
                    style = ElementTheme.typography.fontHeadingMdBold,
                    color = ElementTheme.colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        if (wrongPinShown) R.string.screen_tema_room_pin_gate_wrong else R.string.screen_tema_room_pin_gate_subtitle
                    ),
                    style = ElementTheme.typography.fontBodyMdRegular,
                    color = if (wrongPinShown) ElementTheme.colors.textCriticalPrimary else ElementTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.semantics { contentDescription = "${pin.length} / $PIN_LENGTH" },
                ) {
                    repeat(PIN_LENGTH) { index ->
                        val filled = index < pin.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (filled) ElementTheme.colors.bgAccentRest else ElementTheme.colors.bgCanvasDefault)
                                .border(2.dp, if (filled) ElementTheme.colors.bgAccentRest else ElementTheme.colors.borderInteractivePrimary, CircleShape)
                        )
                    }
                }
            }
        }
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "<"))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    row.forEach { key ->
                        PinKey(
                            key = key,
                            onClick = {
                                when (key) {
                                    "" -> Unit
                                    "<" -> pin = pin.dropLast(1)
                                    else -> if (pin.length < PIN_LENGTH) {
                                        wrongPinShown = false
                                        pin += key
                                        if (pin.length == PIN_LENGTH) onPinEntered(pin)
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        TextButton(text = stringResource(R.string.screen_tema_room_pin_gate_back), onClick = onBackClick)
    }
}

@Composable
private fun PinKey(key: String, onClick: () -> Unit) {
    val isDigit = key.isNotEmpty() && key != "<"
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(if (isDigit) ElementTheme.colors.bgSubtleSecondary else ElementTheme.colors.bgCanvasDefault)
            .clickable(enabled = key.isNotEmpty(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            key == "<" -> Icon(
                imageVector = CompoundIcons.ArrowLeft(),
                contentDescription = stringResource(R.string.screen_tema_room_pin_gate_delete),
                tint = ElementTheme.colors.iconPrimary,
            )
            isDigit -> Text(
                text = key,
                style = ElementTheme.typography.fontHeadingLgRegular,
                color = ElementTheme.colors.textPrimary,
            )
        }
    }
}

@PreviewsDayNight
@Composable
internal fun RoomPinGateViewPreview() = ElementPreview {
    RoomPinGateView(
        showWrongPin = false,
        onPinEntered = {},
        onBackClick = {},
    )
}
