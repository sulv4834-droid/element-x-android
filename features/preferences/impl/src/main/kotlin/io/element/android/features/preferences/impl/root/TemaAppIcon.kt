/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.preferences.impl.root

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme

/**
 * TEMA app icons. The launcher entries are the activity-aliases ".TemaIcon0" … ".TemaIcon12" of the app
 * (0 is the default icon); choosing an icon enables its alias and disables the others.
 */
object TemaAppIcon {
    const val COUNT = 13
    private const val ALIAS_PREFIX = "io.element.android.x.TemaIcon"

    fun current(context: Context): Int {
        val pm = context.packageManager
        return (0 until COUNT).firstOrNull { index ->
            val state = pm.getComponentEnabledSetting(ComponentName(context.packageName, ALIAS_PREFIX + index))
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && index == 0)
        } ?: 0
    }

    fun select(context: Context, index: Int) {
        val pm = context.packageManager
        // Enable the new one first, so the app never has no launcher entry.
        pm.setComponentEnabledSetting(
            ComponentName(context.packageName, ALIAS_PREFIX + index),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        (0 until COUNT).filter { it != index }.forEach { other ->
            pm.setComponentEnabledSetting(
                ComponentName(context.packageName, ALIAS_PREFIX + other),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}

/** Round previews of the app icons, 5 per row; the chosen one has a ring. */
@SuppressLint("DiscouragedApi")
@Composable
internal fun TemaAppIconPicker() {
    val context = LocalContext.current
    var selected by remember { mutableIntStateOf(TemaAppIcon.current(context)) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        (0 until TemaAppIcon.COUNT).chunked(5).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { index ->
                    val ring = if (index == selected) ElementTheme.colors.iconAccentPrimary else Color.Transparent
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .border(2.5.dp, ring, CircleShape)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .clickable {
                                selected = index
                                TemaAppIcon.select(context, index)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Previews: the icon art (the adaptive layer, cropped to what launchers show).
                        val res = context.resources
                        val id = if (index == 0) {
                            res.getIdentifier("ic_launcher_foreground", "mipmap", context.packageName)
                        } else {
                            res.getIdentifier("tema_icon_bg_$index", "drawable", context.packageName)
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(if (index == 0) Color(0xFF0B0D14) else Color.Transparent),
                        )
                        if (id != 0) {
                            Image(
                                painter = painterResource(id),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .graphicsLayer {
                                        scaleX = 1.5f
                                        scaleY = 1.5f
                                    },
                            )
                        }
                    }
                }
                repeat(5 - row.size) { Box(Modifier.size(58.dp)) }
            }
        }
    }
}
