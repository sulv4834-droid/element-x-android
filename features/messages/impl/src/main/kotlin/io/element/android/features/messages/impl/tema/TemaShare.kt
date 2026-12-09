/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import io.element.android.features.messages.impl.timeline.model.TimelineItem
import io.element.android.features.messages.impl.timeline.model.event.TimelineItemEventContentWithAttachment
import io.element.android.features.messages.impl.timeline.model.event.TimelineItemTextBasedContent
import io.element.android.libraries.matrix.api.media.MatrixMediaLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/** "Share" from the message menu: the messages screen sends the text or the file to another app. */
object TemaShareRequests {
    val requests = MutableSharedFlow<TimelineItem.Event>(extraBufferCapacity = 4)
}

/**
 * Opens the system share sheet with the text or the file of [event], so it can go to any app of the phone
 * (Telegram, WhatsApp, mail, Files...). Files are downloaded first and keep their real name and type.
 */
suspend fun shareTemaEvent(
    context: Context,
    event: TimelineItem.Event,
    mediaLoader: MatrixMediaLoader,
): Result<Unit> = runCatching {
    val intent = when (val content = event.content) {
        is TimelineItemEventContentWithAttachment -> {
            val file = withContext(Dispatchers.IO) {
                mediaLoader.downloadMediaFile(
                    source = content.mediaSource,
                    mimeType = content.mimeType,
                    filename = content.filename,
                ).getOrThrow().use { mediaFile ->
                    val target = File(context.cacheDir, "temp/share/" + content.filename.ifBlank { "file" })
                    target.parentFile?.mkdirs()
                    File(mediaFile.path()).copyTo(target, overwrite = true)
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND)
                .setTypeAndNormalize(content.mimeType.ifBlank { "application/octet-stream" })
                .putExtra(Intent.EXTRA_STREAM, uri)
                .apply { content.caption?.let { putExtra(Intent.EXTRA_TEXT, it) } }
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        is TimelineItemTextBasedContent -> Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, content.plainText)
        else -> error("Nothing to share")
    }
    withContext(Dispatchers.Main) {
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}.onFailure { Timber.w(it, "TEMA share failed") }
