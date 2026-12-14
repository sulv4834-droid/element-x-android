/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.preferences.impl.root

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.element.android.compound.theme.ElementTheme
import io.element.android.features.preferences.impl.R
import io.element.android.libraries.designsystem.components.button.BackButton
import io.element.android.libraries.designsystem.theme.TemaLook
import io.element.android.libraries.designsystem.theme.components.Surface
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TopAppBar

/**
 * Settings → Appearance, as in the prototype: the app color, the glow color of highlighted messages and how bright the glow is.
 * The highlight choices only change this phone.
 */
@Composable
internal fun TemaLookDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = ElementTheme.colors.bgCanvasDefault) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    titleStr = stringResource(R.string.screen_tema_look_title),
                    navigationIcon = { BackButton(onClick = onDismiss) },
                )
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp)
                ) {
                    LookPreview()
                    LookGroup {
                        LookRow(stringResource(R.string.screen_tema_look_theme), TemaLook.theme.name)
                        Segmented(
                            labels = TemaLook.themes.map { it.name },
                            selected = TemaLook.themeIndex,
                            onSelect = { TemaLook.setTheme(context, it) },
                        )
                    }
                    LookGroup {
                        LookRow(stringResource(R.string.screen_tema_accent_title), TemaLook.accent.name)
                        ColorDots(
                            colors = TemaLook.accents.map { it.strong ?: Color.Gray },
                            selected = TemaLook.accentIndex,
                            onSelect = { TemaLook.setAccent(context, it) },
                        )
                    }
                    LookGroup {
                        LookRow(stringResource(R.string.screen_tema_look_highlight), TemaLook.highlightColors[TemaLook.highlightIndex].name)
                        ColorDots(
                            colors = TemaLook.highlightColors.map { it.color },
                            selected = TemaLook.highlightIndex,
                            onSelect = { TemaLook.setHighlight(context, it) },
                        )
                        LookRow(stringResource(R.string.screen_tema_look_glow), TemaLook.glows[TemaLook.glowIndex].name)
                        Segmented(
                            labels = TemaLook.glows.map { it.name },
                            selected = TemaLook.glowIndex,
                            onSelect = { TemaLook.setGlow(context, it) },
                        )
                    }
                    // TEMA: the app icon on the phone's home screen.
                    LookGroup {
                        LookRow(stringResource(R.string.screen_tema_look_app_icon), "")
                        TemaAppIconPicker()
                    }
                    Text(
                        text = stringResource(R.string.screen_tema_look_note),
                        style = ElementTheme.typography.fontBodySmRegular,
                        color = ElementTheme.colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/** Three sample messages; the middle one glows with the chosen color and brightness. */
@Composable
private fun LookPreview() {
    val wallpaper = TemaLook.wallpaperBrush() ?: Brush.verticalGradient(listOf(ElementTheme.colors.bgCanvasDefault, ElementTheme.colors.bgCanvasDefault))
    Column(
        Modifier
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(wallpaper)
            .padding(horizontal = 14.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SampleBubble(stringResource(R.string.screen_tema_look_sample_1), mine = false, glow = false)
        Box(Modifier.padding(vertical = 12.dp)) {
            SampleBubble(stringResource(R.string.screen_tema_look_sample_2), mine = false, glow = true)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            SampleBubble(stringResource(R.string.screen_tema_look_sample_3), mine = true, glow = false)
        }
    }
}

@Composable
private fun SampleBubble(text: String, mine: Boolean, glow: Boolean) {
    val shape = RoundedCornerShape(16.dp)
    val glowColor = TemaLook.highlight
    val strength = TemaLook.glowStrength
    val bubble = if (mine) TemaLook.accent.bubble ?: ElementTheme.colors.bgAccentRest else TemaLook.otherBubble
    Box(
        Modifier
            .widthIn(max = 260.dp)
            .drawBehind {
                if (glow) {
                    // The same soft glow as in the chat: a blurred copy of the bubble shape.
                    drawIntoCanvas { canvas ->
                        val paint = Paint().apply { color = glowColor.copy(alpha = (0.85f * strength).coerceAtMost(1f)) }
                        paint.asFrameworkPaint().maskFilter = BlurMaskFilter(16.dp.toPx() * kotlin.math.sqrt(strength), BlurMaskFilter.Blur.NORMAL)
                        val r = 16.dp.toPx()
                        canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, paint.asFrameworkPaint())
                    }
                }
            }
            .clip(shape)
            .background(bubble)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(text = text, style = ElementTheme.typography.fontBodyMdRegular, color = if (mine) Color.White else ElementTheme.colors.textPrimary)
    }
}

/** A row of equal buttons where one is chosen, like «Слабая · Средняя · Сильная». */
@Composable
private fun Segmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    // Up to 3 buttons per row, so 9 themes make a 3 × 3 grid.
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.chunked(3).forEachIndexed { rowIndex, rowLabels ->
            SegmentedRow(labels = rowLabels, firstIndex = rowIndex * 3, selected = selected, onSelect = onSelect)
        }
    }
}

@Composable
private fun SegmentedRow(labels: List<String>, firstIndex: Int, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val index = firstIndex + i
            val on = index == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) ElementTheme.colors.bgAccentRest else ElementTheme.colors.bgCanvasDefault)
                    .clickable { onSelect(index) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = if (on) ElementTheme.typography.fontBodyMdMedium else ElementTheme.typography.fontBodyMdRegular,
                    color = if (on) Color.White else ElementTheme.colors.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LookGroup(content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ElementTheme.colors.bgSubtleSecondary)
    ) { content() }
}

@Composable
private fun LookRow(title: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = ElementTheme.typography.fontBodyLgRegular, color = ElementTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Text(text = value, style = ElementTheme.typography.fontBodySmRegular, color = ElementTheme.colors.textSecondary)
    }
}

@Composable
private fun ColorDots(colors: List<Color>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        colors.forEachIndexed { index, color ->
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .then(if (index == selected) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                    .padding(if (index == selected) 3.dp else 0.dp)
                    .clip(CircleShape)
                    .background(color)
                    .clickable { onSelect(index) }
            )
        }
    }
}
