/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.home.impl.tema

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.home.impl.R
import io.element.android.libraries.designsystem.components.avatar.Avatar
import io.element.android.libraries.designsystem.components.avatar.AvatarData
import io.element.android.libraries.designsystem.components.avatar.AvatarSize
import io.element.android.libraries.designsystem.components.avatar.AvatarType
import io.element.android.libraries.designsystem.theme.components.CircularProgressIndicator
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.EventId
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.tema.TemaStories
import io.element.android.libraries.matrix.api.timeline.MatrixTimelineItem
import io.element.android.libraries.matrix.api.timeline.Timeline
import io.element.android.libraries.matrix.api.timeline.item.event.EventOrTransactionId
import io.element.android.libraries.matrix.api.timeline.item.event.ImageMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.MessageContent
import io.element.android.libraries.matrix.api.timeline.item.event.ProfileDetails
import io.element.android.libraries.matrixmedia.api.MediaRequestData
import io.element.android.libraries.mediaupload.api.MediaOptimizationConfig
import io.element.android.libraries.mediaupload.api.MediaSenderRoomFactory
import io.element.android.libraries.preferences.api.store.DisappearingMessagesStore
import io.element.android.libraries.preferences.api.store.VideoCompressionPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.time.Duration.Companion.seconds

data class TemaStory(
    val roomId: RoomId,
    val eventId: EventId,
    val sender: UserId,
    val senderName: String,
    val senderAvatarUrl: String?,
    val source: MediaSource,
    val timestamp: Long,
    val isMine: Boolean,
)

private data class TemaStoryAuthor(
    val userId: UserId,
    val name: String,
    val avatarUrl: String?,
    val stories: List<TemaStory>,
)

private const val PREFS_SEEN = "tema_stories_seen"
private const val STORY_SECONDS = 5

/** Reads the photos of the last 24 hours from every stories room this user is in. */
private suspend fun loadStories(client: MatrixClient): List<TemaStory> {
    val now = System.currentTimeMillis()
    return TemaStories.joinedStoriesRooms(client).flatMap { info ->
        client.getJoinedRoom(info.id)?.use { room ->
            val timeline = room.liveTimeline
            timeline.paginate(Timeline.PaginationDirection.BACKWARDS)
            val items = withTimeoutOrNull(5.seconds) { timeline.timelineItems.first() }.orEmpty()
            items.filterIsInstance<MatrixTimelineItem.Event>().mapNotNull { item ->
                val event = item.event
                val image = (event.content as? MessageContent)?.type as? ImageMessageType ?: return@mapNotNull null
                val eventId = item.eventId ?: return@mapNotNull null
                if (event.timestamp < now - TemaStories.LIFETIME_MILLIS) return@mapNotNull null
                val profile = event.senderProfile as? ProfileDetails.Ready
                TemaStory(
                    roomId = info.id,
                    eventId = eventId,
                    sender = event.sender,
                    senderName = profile?.displayName ?: event.sender.value,
                    senderAvatarUrl = profile?.avatarUrl,
                    source = image.source,
                    timestamp = event.timestamp,
                    isMine = event.isOwn,
                )
            }
        }.orEmpty()
    }
}

/** Posts [uri] as a new story: in the user's own stories room, visible to all their contacts for 24 hours. */
private suspend fun postStory(
    context: Context,
    client: MatrixClient,
    mediaSenderRoomFactory: MediaSenderRoomFactory,
    disappearingMessagesStore: DisappearingMessagesStore,
    uri: Uri,
): Result<Unit> = runCatching {
    val roomId = TemaStories.ownRoom(client).getOrThrow()
    disappearingMessagesStore.addExpiringRoom(roomId.value)
    val room = client.getJoinedRoom(roomId) ?: error("Stories room not available")
    room.use {
        val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
        mediaSenderRoomFactory.create(client, room).sendMedia(
            uri = uri,
            mimeType = mimeType,
            mediaOptimizationConfig = MediaOptimizationConfig(
                compressImages = true,
                videoCompressionPreset = VideoCompressionPreset.STANDARD,
            ),
        ).getOrThrow()
    }
}.onFailure { Timber.e(it, "TEMA: could not post the story") }

/** The «Stories» tab: your story first, then your contacts' stories, newest first. */
@Composable
fun TemaStoriesTab(
    client: MatrixClient,
    mediaSenderRoomFactory: MediaSenderRoomFactory,
    disappearingMessagesStore: DisappearingMessagesStore,
    sessionCoroutineScope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var posting by remember { mutableStateOf(false) }
    val stories by produceState<List<TemaStory>?>(initialValue = null, refresh) {
        value = runCatching { loadStories(client) }.getOrElse { emptyList() }
    }
    val seenPrefs = remember { context.getSharedPreferences(PREFS_SEEN, Context.MODE_PRIVATE) }
    var seenVersion by remember { mutableIntStateOf(0) }
    var viewing by remember { mutableStateOf<List<TemaStory>?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            posting = true
            sessionCoroutineScope.launch {
                postStory(context, client, mediaSenderRoomFactory, disappearingMessagesStore, uri)
                    .onSuccess { Toast.makeText(context, context.getString(R.string.screen_tema_stories_posted), Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, context.getString(R.string.screen_tema_stories_failed), Toast.LENGTH_SHORT).show() }
                posting = false
                refresh++
            }
        }
    }
    fun pickPhoto() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    val all = stories.orEmpty().sortedBy { it.timestamp }
    val mine = all.filter { it.isMine }
    val authors = all.filterNot { it.isMine }
        .groupBy { it.sender }
        .map { (userId, list) -> TemaStoryAuthor(userId, list.last().senderName, list.last().senderAvatarUrl, list) }
        .sortedByDescending { it.stories.last().timestamp }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 170.dp),
    ) {
        item {
            StoryRow(
                avatarData = AvatarData(client.sessionId.value, stringResource(R.string.screen_tema_stories_mine), size = AvatarSize.RoomListItem),
                title = stringResource(R.string.screen_tema_stories_mine),
                subtitle = when {
                    posting -> stringResource(R.string.screen_tema_stories_posting)
                    mine.isEmpty() -> stringResource(R.string.screen_tema_stories_add_hint)
                    else -> DateUtils.getRelativeTimeSpanString(mine.last().timestamp).toString()
                },
                ringColor = if (mine.isNotEmpty()) ElementTheme.colors.bgAccentRest else null,
                showPlus = true,
                onClick = { if (mine.isEmpty()) pickPhoto() else viewing = mine },
                onPlusClick = { pickPhoto() },
            )
        }
        item {
            Text(
                text = stringResource(R.string.screen_tema_stories_recent),
                style = ElementTheme.typography.fontBodyMdMedium,
                color = ElementTheme.colors.textSecondary,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
            )
        }
        when {
            stories == null -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            authors.isEmpty() -> item {
                Text(
                    text = stringResource(R.string.screen_tema_stories_empty),
                    style = ElementTheme.typography.fontBodyMdRegular,
                    color = ElementTheme.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            else -> items(authors, key = { it.userId.value }) { author ->
                // seenVersion is read so the rings update after viewing.
                val allSeen = seenVersion >= 0 && author.stories.all { seenPrefs.getBoolean(it.eventId.value, false) }
                StoryRow(
                    avatarData = AvatarData(author.userId.value, author.name, author.avatarUrl, AvatarSize.RoomListItem),
                    title = author.name,
                    subtitle = DateUtils.getRelativeTimeSpanString(author.stories.last().timestamp).toString(),
                    ringColor = if (allSeen) ElementTheme.colors.borderInteractivePrimary else ElementTheme.colors.bgAccentRest,
                    showPlus = false,
                    onClick = { viewing = author.stories },
                )
            }
        }
    }

    viewing?.let { list ->
        TemaStoryViewer(
            stories = list,
            onSeen = { story ->
                seenPrefs.edit().putBoolean(story.eventId.value, true).apply()
                seenVersion++
            },
            onDelete = { story ->
                viewing = null
                scope.launch {
                    client.getJoinedRoom(story.roomId)?.use { room ->
                        room.liveTimeline.redactEvent(EventOrTransactionId.Event(story.eventId), reason = null)
                    }
                    refresh++
                }
            },
            onDismiss = { viewing = null },
        )
    }
}

@Composable
private fun StoryRow(
    avatarData: AvatarData,
    title: String,
    subtitle: String,
    ringColor: Color?,
    showPlus: Boolean,
    onClick: () -> Unit,
    onPlusClick: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .then(if (ringColor != null) Modifier.border(2.5.dp, ringColor, CircleShape) else Modifier)
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Avatar(avatarData = avatarData, avatarType = AvatarType.User)
            }
            if (showPlus) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(ElementTheme.colors.bgAccentRest)
                        .border(2.dp, ElementTheme.colors.bgCanvasDefault, CircleShape)
                        .clickable(onClick = onPlusClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(imageVector = CompoundIcons.Plus(), contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(text = title, style = ElementTheme.typography.fontBodyLgMedium, color = ElementTheme.colors.textPrimary, maxLines = 1)
            Text(text = subtitle, style = ElementTheme.typography.fontBodySmRegular, color = ElementTheme.colors.textSecondary, maxLines = 1)
        }
    }
}

/** Full-screen story viewer: one photo after another, 5 seconds each; tap the left or right side to go back or forward. */
@Composable
private fun TemaStoryViewer(
    stories: List<TemaStory>,
    onSeen: (TemaStory) -> Unit,
    onDelete: (TemaStory) -> Unit,
    onDismiss: () -> Unit,
) {
    var index by remember { mutableIntStateOf(0) }
    var progress by remember { mutableIntStateOf(0) }
    val story = stories.getOrNull(index)
    LaunchedEffect(index) {
        if (story == null) {
            onDismiss()
            return@LaunchedEffect
        }
        onSeen(story)
        progress = 0
        repeat(STORY_SECONDS * 10) {
            delay(100)
            progress++
        }
        index++
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (story != null) {
                AsyncImage(
                    model = MediaRequestData(source = story.source, kind = MediaRequestData.Kind.Content),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                // Tap zones: left third goes back, the rest goes forward.
                Row(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(interactionSource = null, indication = null) { if (index > 0) index-- }
                    )
                    Box(
                        Modifier
                            .weight(2f)
                            .fillMaxSize()
                            .clickable(interactionSource = null, indication = null) { index++ }
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        stories.forEachIndexed { i, _ ->
                            val fraction = when {
                                i < index -> 1f
                                i == index -> progress / (STORY_SECONDS * 10f)
                                else -> 0f
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.3f))
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(fraction)
                                        .height(3.dp)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(text = story.senderName, style = ElementTheme.typography.fontBodyLgMedium, color = Color.White, maxLines = 1)
                            Text(
                                text = DateUtils.getRelativeTimeSpanString(story.timestamp).toString(),
                                style = ElementTheme.typography.fontBodySmRegular,
                                color = Color.White.copy(alpha = 0.7f),
                            )
                        }
                        if (story.isMine) {
                            Icon(
                                imageVector = CompoundIcons.Delete(),
                                contentDescription = stringResource(io.element.android.libraries.ui.strings.CommonStrings.action_remove),
                                tint = Color.White,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onDelete(story) }
                                    .padding(10.dp),
                            )
                        }
                        Icon(
                            imageVector = CompoundIcons.Close(),
                            contentDescription = stringResource(io.element.android.libraries.ui.strings.CommonStrings.action_close),
                            tint = Color.White,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss)
                                .padding(10.dp),
                        )
                    }
                }
            }
        }
    }
}
