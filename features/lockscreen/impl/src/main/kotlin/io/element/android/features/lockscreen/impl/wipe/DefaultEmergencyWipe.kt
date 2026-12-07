/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.lockscreen.impl.wipe

import android.app.ActivityManager
import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import io.element.android.features.lockscreen.api.EmergencyWipe
import io.element.android.libraries.di.annotations.AppCoroutineScope
import io.element.android.libraries.di.annotations.ApplicationContext
import io.element.android.libraries.matrix.api.MatrixClientProvider
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.sessionstorage.api.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.time.Duration.Companion.seconds

@ContributesBinding(AppScope::class)
class DefaultEmergencyWipe(
    @ApplicationContext private val context: Context,
    private val sessionStore: SessionStore,
    private val matrixClientProvider: MatrixClientProvider,
    @AppCoroutineScope
    private val coroutineScope: CoroutineScope,
) : EmergencyWipe {
    override fun wipe() {
        coroutineScope.launch {
            Timber.w("Emergency wipe requested")
            // Signing out invalidates the access tokens on the server. Do not let a slow or unreachable server delay the local wipe.
            withTimeoutOrNull(5.seconds) {
                sessionStore.getAllSessions().forEach { session ->
                    try {
                        matrixClientProvider.getOrRestore(SessionId(session.userId)).getOrNull()
                            ?.logout(userInitiated = true, ignoreSdkError = true)
                    } catch (e: Exception) {
                        Timber.w(e, "Emergency wipe: sign out failed")
                    }
                }
            }
            // Deletes databases, keys, preferences and caches, then kills the process.
            context.getSystemService(ActivityManager::class.java).clearApplicationUserData()
        }
    }
}
