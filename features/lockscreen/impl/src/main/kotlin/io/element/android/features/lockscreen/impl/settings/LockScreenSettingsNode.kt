/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.lockscreen.impl.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.element.android.features.lockscreen.impl.wipe.DuressPinStore
import io.element.android.features.lockscreen.impl.wipe.DecoyPinStore
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import com.bumble.appyx.core.modality.BuildContext
import com.bumble.appyx.core.node.Node
import com.bumble.appyx.core.plugin.Plugin
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedInject
import io.element.android.annotations.ContributesNode
import io.element.android.libraries.architecture.callback
import io.element.android.libraries.di.SessionScope

@ContributesNode(SessionScope::class)
@AssistedInject
class LockScreenSettingsNode(
    @Assisted buildContext: BuildContext,
    @Assisted plugins: List<Plugin>,
    private val presenter: LockScreenSettingsPresenter,
    private val duressPinStore: DuressPinStore,
    private val decoyPinStore: DecoyPinStore,
) : Node(buildContext, plugins = plugins) {
    interface Callback : Plugin {
        fun navigateToSetupPin()
    }

    private val callback: Callback = callback()

    @Composable
    override fun View(modifier: Modifier) {
        val state = presenter.present()
        val isDuressPinSet by remember { duressPinStore.isSetFlow() }.collectAsState(initial = false)
        val isDecoyPinSet by remember { decoyPinStore.isSetFlow() }.collectAsState(initial = false)
        val coroutineScope = rememberCoroutineScope()
        LockScreenSettingsView(
            state = state,
            isDecoyPinSet = isDecoyPinSet,
            onSetDecoyPin = { pin -> coroutineScope.launch { decoyPinStore.set(pin) } },
            onRemoveDecoyPin = { coroutineScope.launch { decoyPinStore.clear() } },
            isDuressPinSet = isDuressPinSet,
            onSetDuressPin = { pin -> coroutineScope.launch { duressPinStore.set(pin) } },
            onRemoveDuressPin = { coroutineScope.launch { duressPinStore.clear() } },
            onBackClick = this::navigateUp,
            onChangePinClick = callback::navigateToSetupPin,
            modifier = modifier,
        )
    }
}
