/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.preferences.impl.callhistory

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.bumble.appyx.core.modality.BuildContext
import com.bumble.appyx.core.node.Node
import com.bumble.appyx.core.plugin.Plugin
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedInject
import io.element.android.annotations.ContributesNode
import io.element.android.libraries.di.SessionScope
import io.element.android.libraries.preferences.api.store.CallHistoryStore
import kotlinx.coroutines.launch

@ContributesNode(SessionScope::class)
@AssistedInject
class CallHistoryNode(
    @Assisted buildContext: BuildContext,
    @Assisted plugins: List<Plugin>,
    private val callHistoryStore: CallHistoryStore,
) : Node(buildContext, plugins = plugins) {
    @Composable
    override fun View(modifier: Modifier) {
        val entries by remember { callHistoryStore.entriesFlow() }.collectAsState(initial = emptyList())
        val coroutineScope = rememberCoroutineScope()
        CallHistoryView(
            entries = entries,
            onBackClick = ::navigateUp,
            onClearClick = { coroutineScope.launch { callHistoryStore.clear() } },
            modifier = modifier,
        )
    }
}
