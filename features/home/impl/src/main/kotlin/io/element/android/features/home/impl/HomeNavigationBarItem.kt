/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.home.impl

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import io.element.android.compound.tokens.generated.CompoundIcons

enum class HomeNavigationBarItem(
    @StringRes
    val labelRes: Int,
) {
    // TEMA: like Telegram, the important tabs are on the right: Stories · Calls · Chats · You. The app still opens on Chats.
    Stories(
        labelRes = R.string.screen_tema_home_tab_stories
    ),
    Calls(
        labelRes = R.string.screen_tema_home_tab_calls
    ),
    Chats(
        labelRes = R.string.screen_home_tab_chats
    ),

    /** TEMA: my tasks, from chats and personal ones. */
    Tasks(
        labelRes = R.string.screen_tema_home_tab_tasks
    ),

    /** Opens the profile and settings screen instead of switching tab. */
    You(
        labelRes = R.string.screen_tema_home_tab_you
    );

    @Composable
    fun icon(
        isSelected: Boolean,
    ) = when (this) {
        Chats -> if (isSelected) CompoundIcons.ChatSolid() else CompoundIcons.Chat()
        Stories -> CompoundIcons.Circle()
        Calls -> if (isSelected) CompoundIcons.VoiceCallSolid() else CompoundIcons.VoiceCall()
        Tasks -> if (isSelected) CompoundIcons.CheckCircleSolid() else CompoundIcons.CheckCircle()
        You -> if (isSelected) CompoundIcons.UserProfileSolid() else CompoundIcons.UserProfile()
    }

    companion object {
        fun from(index: Int): HomeNavigationBarItem {
            return entries.getOrElse(index) { Chats }
        }
    }
}
