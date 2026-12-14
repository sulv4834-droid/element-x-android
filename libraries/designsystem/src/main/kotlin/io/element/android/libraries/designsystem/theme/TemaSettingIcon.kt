/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.designsystem.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.element.android.libraries.designsystem.components.list.ListItemContent
import io.element.android.libraries.designsystem.theme.components.Icon

/** TEMA settings sections; each has its own color (style «C»: a colored icon on a soft circle of that color). */
enum class TemaSettingColor(val color: Color) {
    Profile(Color(0xFF7C5CFF)),
    Look(Color(0xFFEC4899)),
    Notifications(Color(0xFFF59E0B)),
    Privacy(Color(0xFF22A06B)),
    Devices(Color(0xFF3B82F6)),
    Help(Color(0xFF64748B)),
    Danger(Color(0xFFEF4444)),
}

/** Leading content of a TEMA settings row: [icon] in the section's color on a soft circle. */
fun temaSettingIcon(icon: ImageVector, section: TemaSettingColor): ListItemContent = ListItemContent.Custom {
    Box(
        modifier = Modifier
            .size(32.dp)
            .background(section.color.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = section.color, modifier = Modifier.size(18.dp))
    }
}
