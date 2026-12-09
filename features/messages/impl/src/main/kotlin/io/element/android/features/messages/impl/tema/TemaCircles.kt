/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.features.messages.impl.timeline.model.event.TimelineItemVideoContent
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.matrix.api.media.ThumbnailInfo
import io.element.android.libraries.matrix.api.media.VideoInfo
import io.element.android.libraries.matrix.api.timeline.Timeline
import io.element.android.libraries.matrixmedia.api.MediaRequestData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import kotlin.time.Duration.Companion.milliseconds

/** Every round video starts with this file name, which is how all TEMA apps know to draw it as a circle. */
const val TEMA_CIRCLE_PREFIX = "tema_circle_"
private const val MAX_CIRCLE_SECONDS = 60

fun TimelineItemVideoContent.isTemaCircle(): Boolean = filename.startsWith(TEMA_CIRCLE_PREFIX)

/** A round video in the timeline: the first frame in a circle with a play button, a tap opens the player. */
@Composable
fun TemaCircleVideoView(
    content: TimelineItemVideoContent,
    onContentClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(220.dp)
            .clip(CircleShape)
            .background(ElementTheme.colors.bgSubtleSecondary)
            .combinedClickable(
                onClick = { onContentClick?.invoke() },
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = MediaRequestData(
                source = content.thumbnailSource,
                kind = MediaRequestData.Kind.Thumbnail(width = 440, height = 440),
            ),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = CompoundIcons.PlaySolid(),
                contentDescription = stringResource(io.element.android.libraries.ui.strings.CommonStrings.a11y_play),
                tint = Color.White,
            )
        }
        val duration = content.duration
        if (duration.inWholeSeconds > 0) {
            Text(
                text = "%d:%02d".format(duration.inWholeMinutes, duration.inWholeSeconds % 60),
                style = ElementTheme.typography.fontBodyXsMedium,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

private fun Context.hasCirclePermissions(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/**
 * Full-screen recorder for a round video: front camera in a circle, one tap to start, one tap to send.
 * Up to 60 seconds; the ring around the circle fills up while recording.
 */
@Composable
fun TemaCircleRecorderDialog(
    onRecorded: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var hasPermissions by remember { mutableStateOf(context.hasCirclePermissions()) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasPermissions = result.values.all { it }
        if (!hasPermissions) onDismiss()
    }
    LaunchedEffect(Unit) {
        if (!hasPermissions) permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f)),
            contentAlignment = Alignment.Center,
        ) {
            if (hasPermissions) {
                CircleCamera(onRecorded = onRecorded, onDismiss = onDismiss)
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun CircleCamera(
    onRecorded: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val videoCapture = remember {
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.SD, FallbackStrategy.higherQualityOrLowerThan(Quality.SD)))
            .build()
        VideoCapture.withOutput(recorder)
    }
    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        providerFuture.addListener({
            try {
                provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                provider?.unbindAll()
                provider?.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, videoCapture)
            } catch (e: Exception) {
                Timber.e(e, "TEMA: could not open the front camera")
                onDismiss()
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbindAll() }
    }

    var recording by remember { mutableStateOf<Recording?>(null) }
    var cancelled by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    val file = remember {
        File(context.cacheDir, "tema_circles/$TEMA_CIRCLE_PREFIX${System.currentTimeMillis()}.mp4").apply { parentFile?.mkdirs() }
    }
    LaunchedEffect(recording) {
        while (recording != null) {
            delay(1_000)
            seconds++
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            cancelled = true
            recording?.stop()
        }
    }

    fun startRecording() {
        seconds = 0
        recording = videoCapture.output
            .prepareRecording(context, FileOutputOptions.Builder(file).setDurationLimitMillis(MAX_CIRCLE_SECONDS * 1000L).build())
            .withAudioEnabled()
            .start(ContextCompat.getMainExecutor(context)) { event ->
                if (event is VideoRecordEvent.Finalize) {
                    recording = null
                    val ok = !event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED
                    if (cancelled) {
                        file.delete()
                    } else if (ok && file.length() > 0) {
                        onRecorded(file)
                    } else {
                        Timber.w("TEMA: round video failed with error ${event.error}")
                        onDismiss()
                    }
                }
            }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = if (recording == null) {
                stringResource(R.string.screen_tema_circle_hint)
            } else {
                "%d:%02d".format(seconds / 60, seconds % 60)
            },
            style = ElementTheme.typography.fontBodyLgMedium,
            color = Color.White,
        )
        Spacer(Modifier.height(24.dp))
        val accent = ElementTheme.colors.bgAccentRest
        Box(contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .size(290.dp)
                    .clip(CircleShape),
            )
            Canvas(modifier = Modifier.size(306.dp)) {
                val stroke = 6.dp.toPx()
                drawArc(
                    color = Color.White.copy(alpha = 0.2f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke),
                )
                if (recording != null) {
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = 360f * seconds / MAX_CIRCLE_SECONDS,
                        useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke),
                    )
                }
            }
        }
        Spacer(Modifier.height(40.dp))
        // Record / send button
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .border(4.dp, Color.White, CircleShape)
                .clickable {
                    val current = recording
                    if (current == null) startRecording() else current.stop()
                },
            contentAlignment = Alignment.Center,
        ) {
            if (recording == null) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE5484D))
                )
            } else {
                Icon(
                    imageVector = CompoundIcons.SendSolid(),
                    contentDescription = stringResource(io.element.android.libraries.ui.strings.CommonStrings.action_send),
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(io.element.android.libraries.ui.strings.CommonStrings.action_cancel),
            style = ElementTheme.typography.fontBodyLgMedium,
            color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    cancelled = true
                    recording?.stop()
                    onDismiss()
                }
                .padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}

/** Sends a recorded round video with its first frame as thumbnail; the file name marks it as a circle. */
suspend fun sendTemaCircle(timeline: Timeline, file: File): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val retriever = MediaMetadataRetriever()
        val frame: Bitmap?
        val durationMs: Long?
        var width: Long?
        var height: Long?
        try {
            retriever.setDataSource(file.path)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toLongOrNull()
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toLongOrNull()
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                val w = width
                width = height
                height = w
            }
            frame = retriever.getFrameAtTime(0)
        } finally {
            retriever.release()
        }
        val thumbnail = frame?.let { bitmap ->
            File(file.parentFile, file.nameWithoutExtension + "_thumb.jpg").also { thumb ->
                FileOutputStream(thumb).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            }
        }
        val info = VideoInfo(
            duration = durationMs?.milliseconds,
            height = height,
            width = width,
            mimetype = "video/mp4",
            size = file.length(),
            thumbnailInfo = frame?.let { ThumbnailInfo(height = it.height.toLong(), width = it.width.toLong(), mimetype = "image/jpeg", size = thumbnail?.length()) },
            thumbnailSource = null,
            blurhash = null,
        )
        timeline.sendVideo(
            file = file,
            thumbnailFile = thumbnail,
            videoInfo = info,
            caption = null,
            formattedCaption = null,
            inReplyToEventId = null,
        ).getOrThrow().await().getOrThrow()
    }.onFailure { Timber.e(it, "TEMA: could not send the round video") }
}
