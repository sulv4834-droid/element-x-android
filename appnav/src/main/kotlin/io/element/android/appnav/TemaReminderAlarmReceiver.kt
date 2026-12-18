/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.appnav

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

/** At the time of a reminder: runs the sending job now (it still waits for the internet if there is none). */
class TemaReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getStringExtra(TemaReminderWorker.SESSION_ID_PARAM) ?: return
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val request = OneTimeWorkRequestBuilder<TemaReminderWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(TemaReminderWorker.SESSION_ID_PARAM to sessionId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("tema-alarm-$id", ExistingWorkPolicy.REPLACE, request)
    }

    companion object {
        const val EXTRA_ID = "id"
    }
}
