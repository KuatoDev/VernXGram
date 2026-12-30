package id.vern.zetagram.feature.chats.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.components.AppAlertDialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.ui.components.gatedMotionScheme
import id.vern.zetagram.core.ui.components.horizontalFadingEdges
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.core.ui.components.verticalScrollWithFadingEdges
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PeerStories
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.models.Story
import id.vern.zetagram.core.models.StoryMediaKind
import id.vern.zetagram.core.models.StoryPrivacy
import id.vern.zetagram.core.models.StoryViewer
import id.vern.zetagram.network.http.MediaRepository
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.LoopingVideo
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.components.toUiMessage
import id.vern.zetagram.core.ui.menu.AppMenuGroup
import id.vern.zetagram.core.ui.menu.AppMenuItem
import id.vern.zetagram.core.ui.menu.AppMenuPopup
import id.vern.zetagram.core.ui.menu.AppMenuSurface
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.SearchField
import id.vern.zetagram.feature.chats.ChatsComponent
import id.vern.zetagram.feature.chats.R
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.core.ui.components.AppDialog

private val storyReactions = listOf("❤️", "🔥", "👏", "😮", "😢", "👍")

private val viewerErrorColor = Color(0xFFFFB4AB)

private enum class StoriesFeedRetry { Feed, More }

private fun isValidStoryMedia(file: File, kind: StoryMediaKind): Boolean {
    if (!file.isFile || file.length() == 0L) return false
    return runCatching {
        when (kind) {
            StoryMediaKind.Photo -> {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    false
                } else {
                    var sample = 1
                    while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) {
                        sample *= 2
                    }
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bitmap = BitmapFactory.decodeFile(file.absolutePath, options)
                    val valid = bitmap != null && bitmap.width > 0 && bitmap.height > 0
                    bitmap?.recycle()
                    valid
                }
            }
            StoryMediaKind.Video -> {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    val width = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH,
                    )?.toIntOrNull() ?: 0
                    val height = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT,
                    )?.toIntOrNull() ?: 0
                    val duration = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION,
                    )?.toLongOrNull() ?: 0L
                    if (width <= 0 || height <= 0 || duration <= 0L) {
                        false
                    } else {
                        val frame = retriever.getFrameAtTime(duration * 500L)
                        val valid = frame != null && frame.width > 0 && frame.height > 0
                        frame?.recycle()
                        valid
                    }
                } finally {
                    retriever.release()
                }
            }
            else -> false
        }
    }.getOrDefault(false)
}

@Composable
private fun StoriesErrorRow(message: String, retryEnabled: Boolean, onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = onRetry, enabled = retryEnabled) {
            Text(stringResource(R.string.stories_retry))
        }
    }
}

@Composable
internal fun StoriesBar(component: ChatsComponent) {
    val client = component.storiesClient
    val scope = rememberCoroutineScope()
    var peers by remember { mutableStateOf<List<PeerStories>>(emptyList()) }
    var stateToken by remember { mutableStateOf<String?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var feedError by remember { mutableStateOf<TelegramError?>(null) }
    var feedRetryKind by remember { mutableStateOf<StoriesFeedRetry?>(null) }
    var viewing by remember { mutableStateOf<PeerStories?>(null) }
    var posting by remember { mutableStateOf(false) }
    var archiveOpen by remember { mutableStateOf(false) }
    var myStoryLoading by remember { mutableStateOf(false) }
    var myStoryError by remember { mutableStateOf<TelegramError?>(null) }
    var loadInFlight by remember { mutableStateOf(false) }

    fun load(next: Boolean) {
        if (loadInFlight) return
        loadInFlight = true
        scope.launch {
            loading = true
            when (val result = client.getAllStories(if (next) stateToken else null)) {
                is Outcome.Ok -> {
                    peers = if (next) {
                        (peers + result.value.peers).distinctBy { it.peerId }
                    } else {
                        result.value.peers
                    }
                    stateToken = result.value.state
                    hasMore = result.value.hasMore
                    feedError = null
                    feedRetryKind = null
                }
                is Outcome.Err -> {
                    feedError = result.telegramError
                    feedRetryKind = if (next) StoriesFeedRetry.More else StoriesFeedRetry.Feed
                }
            }
            loading = false
            loadInFlight = false
        }
    }

    fun openMyStory() {
        if (myStoryLoading) return
        myStoryLoading = true
        scope.launch {
            when (val result = client.getPeerStories(PeerId(0))) {
                is Outcome.Ok -> {
                    myStoryError = null
                    if (result.value.stories.isNotEmpty()) {
                        viewing = result.value
                    } else {
                        posting = true
                    }
                }
                is Outcome.Err -> {
                    myStoryError = result.telegramError
                }
            }
            myStoryLoading = false
        }
    }

    LaunchedEffect(client) { load(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        val listState = rememberLazyListState()
        LazyRow(
            modifier = Modifier.fillMaxWidth().horizontalFadingEdges(listState),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 12.dp,
                vertical = 8.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "my-story") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = listItemMotion(index = 0)
                        .width(68.dp)
                        .clickable(enabled = !myStoryLoading) { openMyStory() },
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        PeerAvatar(
                            title = stringResource(R.string.stories_my_story),
                            size = 56.dp,
                        )
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clickable(enabled = !myStoryLoading) { posting = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (myStoryLoading) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(12.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = stringResource(
                                            R.string.stories_add,
                                        ),
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.stories_my_story),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            itemsIndexed(
                peers.filter { it.stories.isNotEmpty() },
                key = { _, peer -> peer.peerId.value },
            ) { index, peer ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = listItemMotion(index = index + 1)
                        .width(68.dp)
                        .clickable { viewing = peer },
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .border(
                                width = 2.dp,
                                color = if (peer.hasUnread) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        PeerAvatar(title = peer.title, size = 54.dp)
                        if (peer.stories.any { it.mediaKind == StoryMediaKind.Live }) {
                            Text(
                                text = stringResource(R.string.stories_live_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onError,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        text = peer.title,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (loading) {
                item(key = "stories-loading") {
                    CircularProgressIndicator(
                        modifier = listItemMotion(index = 0).size(24.dp),
                    )
                }
            }
            if (hasMore && !loading && feedError == null) {
                item(key = "stories-more") {
                    TextButton(
                        onClick = { load(true) },
                        modifier = listItemMotion(index = 0),
                    ) {
                        Text(stringResource(R.string.stories_load_more))
                    }
                }
            }
        }
        feedError?.let { failure ->
            StoriesErrorRow(message = failure.toUiMessage(), retryEnabled = !loading) {
                when (feedRetryKind) {
                    StoriesFeedRetry.More -> load(true)
                    else -> load(false)
                }
            }
        }
        myStoryError?.let { failure ->
            StoriesErrorRow(
                message = failure.toUiMessage(),
                retryEnabled = !myStoryLoading,
            ) {
                openMyStory()
            }
        }
        if (!loading && feedError == null && peers.none { it.stories.isNotEmpty() }) {
            Text(
                text = stringResource(R.string.stories_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }
    }

    viewing?.let { peer ->
        StoryViewer(
            client = client,
            peer = peer,
            onDismiss = {
                viewing = null
                load(false)
            },
            mediaRepository = component.mediaRepository,
        )
    }
    if (posting) {
        StoryPostSheet(
            client = client,
            onDismiss = { posting = false },
            onPosted = {
                posting = false
                load(false)
            },
            onOpenArchive = {
                posting = false
                archiveOpen = true
            },
        )
    }
    if (archiveOpen) {
        StoryArchiveDialog(
            client = client,
            onDismiss = { archiveOpen = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoryViewer(
    client: MtprotoClient,
    peer: PeerStories,
    onDismiss: () -> Unit,
    onMutated: () -> Unit = {},
    mediaRepository: MediaRepository? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var index by remember(peer.peerId) { mutableIntStateOf(0) }
    var mediaFile by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var actionBusy by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    var viewersOpen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var readError by remember { mutableStateOf<TelegramError?>(null) }
    var telegramError by remember { mutableStateOf<TelegramError?>(null) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var mediaRetry by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    var reply by remember { mutableStateOf("") }
    var sentReaction by remember { mutableStateOf<String?>(null) }
    val story = peer.stories.getOrNull(index)
    val replySentText = stringResource(R.string.stories_reply_sent)
    val reactionSentText = stringResource(R.string.stories_reaction_sent)
    val reactionRemovedText = stringResource(R.string.stories_reaction_removed)
    val mediaDownloadFailedText = stringResource(R.string.stories_media_download_failed)
    val pinFailedText = stringResource(R.string.stories_pin_failed)
    val deleteFailedText = stringResource(R.string.stories_delete_failed)

    LaunchedEffect(story?.storyId) {
        notice = null
        error = null
        telegramError = null
        readError = null
        sentReaction = story?.sentReaction
        val current = story ?: return@LaunchedEffect
        if (!current.out) {
            when (val result = client.readStories(peer.peerId, current.storyId)) {
                is Outcome.Ok -> Unit
                is Outcome.Err -> readError = result.telegramError
            }
        }
    }
    LaunchedEffect(story?.storyId, mediaRetry) {
        mediaFile = null
        mediaError = null
        busy = false
        if (story != null &&
            (story.mediaKind == StoryMediaKind.Photo || story.mediaKind == StoryMediaKind.Video)
        ) {
            busy = true
            val ext = if (story.mediaKind == StoryMediaKind.Video) "mp4" else "jpg"
            val dest = File(
                File(context.cacheDir, "stories"),
                "${peer.peerId.value}_${story.storyId}.$ext",
            )
            val cached = withContext(Dispatchers.IO) {
                dest.parentFile?.mkdirs()
                if (isValidStoryMedia(dest, story.mediaKind)) {
                    dest
                } else {
                    dest.delete()
                    null
                }
            }
            if (cached != null) {
                mediaFile = cached
            } else {
                val part = File(dest.parentFile, dest.name + ".part")
                withContext(Dispatchers.IO) { part.delete() }
                when (val result = client.downloadStoryMedia(
                    peer.peerId,
                    story.storyId,
                    part.absolutePath,
                )) {
                    is Outcome.Ok -> {
                        val installed = withContext(Dispatchers.IO) {
                            val downloaded = File(result.value)
                            if (!isValidStoryMedia(downloaded, story.mediaKind)) {
                                downloaded.delete()
                                part.delete()
                                null
                            } else {
                                dest.delete()
                                if (downloaded.renameTo(dest)) {
                                    dest
                                } else {
                                    downloaded.delete()
                                    part.delete()
                                    null
                                }
                            }
                        }
                        if (installed != null) {
                            mediaFile = installed
                        } else {
                            mediaError = mediaDownloadFailedText
                        }
                    }
                    is Outcome.Err -> {
                        withContext(Dispatchers.IO) { part.delete() }
                        mediaError = mediaDownloadFailedText
                    }
                }
            }
            busy = false
        }
    }

    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PeerAvatar(title = peer.title, size = 40.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = peer.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    story?.let {
                        Text(
                            text = DateFormat.getDateTimeInstance().format(Date(it.date * 1000L)),
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.stories_close),
                        tint = Color.White,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                peer.stories.forEachIndexed { i, _ ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(
                                if (i <= index) Color.White else Color.White.copy(alpha = 0.35f),
                            )
                            .clickable { index = i },
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    story == null -> Unit
                    story.mediaKind == StoryMediaKind.Live -> LiveWatchView(
                        client = client,
                        story = story,
                        modifier = Modifier.fillMaxSize(),
                    )
                    mediaError != null -> Unit
                    busy -> CircularProgressIndicator(color = Color.White)
                    mediaFile != null && story.mediaKind == StoryMediaKind.Photo -> AsyncImage(
                        model = mediaFile,
                        contentDescription = story.caption,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                    mediaFile != null && story.mediaKind == StoryMediaKind.Video -> LoopingVideo(
                        file = mediaFile!!,
                        modifier = Modifier.fillMaxSize(),
                        loop = true,
                        muted = false,
                    )
                    else -> Text(
                        text = stringResource(R.string.stories_unsupported),
                        color = Color.White,
                    )
                }
                // Live stories keep their own controls reachable; the
                // tap-to-navigate zones only cover photo/video stories.
                if (story?.mediaKind != StoryMediaKind.Live) Row(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable { if (index > 0) index -= 1 },
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable {
                                if (index < peer.stories.lastIndex) index += 1 else onDismiss()
                            },
                    )
                }
                mediaError?.let { message ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                    ) {
                        Text(
                            text = message,
                            color = viewerErrorColor,
                            textAlign = TextAlign.Center,
                        )
                        TextButton(
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = Color.White,
                            ),
                            onClick = { mediaRetry += 1 },
                            enabled = !busy,
                        ) {
                            Text(stringResource(R.string.stories_retry))
                        }
                    }
                }
            }
            story?.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                Text(
                    text = caption,
                    color = Color.White,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            if (story?.out == true) {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                    onClick = { viewersOpen = true },
                ) {
                    Text(
                        text = stringResource(R.string.stories_views, story.viewsCount),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                        onClick = {
                            scope.launch {
                                actionBusy = true
                                when (val result = client.toggleStoryPinned(
                                    peer.peerId,
                                    listOf(story.storyId),
                                    !story.pinned,
                                )) {
                                    is Outcome.Ok -> {
                                        if (story.storyId in result.value) {
                                            onMutated()
                                            onDismiss()
                                        } else {
                                            error = pinFailedText
                                        }
                                    }
                                    is Outcome.Err -> telegramError = result.telegramError
                                }
                                actionBusy = false
                            }
                        },
                        enabled = !actionBusy,
                    ) {
                        Text(
                            stringResource(
                                if (story.pinned) R.string.stories_unpin else R.string.stories_pin,
                            ),
                        )
                    }
                    TextButton(
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                        onClick = { confirmingDelete = true },
                        enabled = !actionBusy,
                    ) {
                        Text(stringResource(R.string.stories_delete))
                    }
                }
            } else if (story != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    storyReactions.forEach { emoticon ->
                        FilterChip(
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.White.copy(alpha = 0.15f),
                                labelColor = Color.White,
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            selected = sentReaction == emoticon,
                            onClick = {
                                if (actionBusy) return@FilterChip
                                scope.launch {
                                    actionBusy = true
                                    val next = if (sentReaction == emoticon) "" else emoticon
                                    when (val result = client.sendStoryReaction(
                                        peer.peerId,
                                        story.storyId,
                                        next,
                                    )) {
                                        is Outcome.Ok -> {
                                            sentReaction = next.ifEmpty { null }
                                            notice = if (next.isEmpty()) {
                                                reactionRemovedText
                                            } else {
                                                reactionSentText
                                            }
                                            error = null
                                        }
                                        is Outcome.Err -> telegramError = result.telegramError
                                    }
                                    actionBusy = false
                                }
                            },
                            label = { Text(emoticon) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = reply,
                        onValueChange = { reply = it },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                            focusedPlaceholderColor = Color.White.copy(alpha = 0.6f),
                            unfocusedPlaceholderColor = Color.White.copy(alpha = 0.6f),
                            cursorColor = Color.White,
                        ),
                        placeholder = { Text(stringResource(R.string.stories_reply_hint)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    IconButton(
                        onClick = {
                            val text = reply.trim()
                            if (text.isEmpty()) return@IconButton
                            scope.launch {
                                actionBusy = true
                                when (val result = client.replyToStory(
                                    peer.peerId,
                                    story.storyId,
                                    text,
                                )) {
                                    is Outcome.Ok -> {
                                        reply = ""
                                        notice = replySentText
                                        error = null
                                    }
                                    is Outcome.Err -> telegramError = result.telegramError
                                }
                                actionBusy = false
                            }
                        },
                        enabled = !actionBusy && reply.isNotBlank(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = stringResource(R.string.stories_send),
                            tint = Color.White,
                        )
                    }
                }
            }
            notice?.let {
                Text(
                    text = it,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            readError?.let {
                Text(
                    text = it.toUiMessage(),
                    color = viewerErrorColor,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            error?.let {
                Text(
                    text = it,
                    color = viewerErrorColor,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            telegramError?.let {
                Text(
                    text = it.toUiMessage(),
                    color = viewerErrorColor,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
    if (viewersOpen && story != null) {
        StoryViewersDialog(
            client = client,
            peerId = peer.peerId,
            storyId = story.storyId,
            mediaRepository = mediaRepository,
            onDismiss = { viewersOpen = false },
        )
    }
    if (confirmingDelete && story != null) {
        AppAlertDialog(
            onDismissRequest = { confirmingDelete = false },
            text = { Text(stringResource(R.string.stories_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        scope.launch {
                            actionBusy = true
                            when (val result = client.deleteStories(
                                peer.peerId,
                                listOf(story.storyId),
                            )) {
                                is Outcome.Ok -> {
                                    if (story.storyId in result.value) {
                                        onMutated()
                                        onDismiss()
                                    } else {
                                        error = deleteFailedText
                                    }
                                }
                                is Outcome.Err -> telegramError = result.telegramError
                            }
                            actionBusy = false
                        }
                    },
                    enabled = !actionBusy,
                ) {
                    Text(stringResource(R.string.stories_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) {
                    Text(stringResource(R.string.stories_close))
                }
            },
        )
    }
}

private data class PickedStoryMedia(
    val item: UploadItem,
    val displayName: String,
)

private suspend fun copyPickedMedia(
    context: Context,
    uri: Uri,
    kind: String,
): PickedStoryMedia? = withContext(Dispatchers.IO) {
    var dest: File? = null
    try {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty()
        var name = if (kind == "video") "story.mp4" else "story.jpg"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { name = it }
            }
        }
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(
            File(context.cacheDir, "stories"),
            "post-${System.nanoTime()}-$safeName",
        )
        dest = target
        target.parentFile?.mkdirs()
        val copied = resolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
            true
        } ?: false
        if (!copied || target.length() == 0L) {
            target.delete()
            return@withContext null
        }
        var width = 0
        var height = 0
        var duration = 0
        if (kind == "video") {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(target.absolutePath)
                    width = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH,
                    )?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT,
                    )?.toIntOrNull() ?: 0
                    duration = ((retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION,
                    )?.toLongOrNull() ?: 0L) / 1000L).toInt()
                } finally {
                    retriever.release()
                }
            }
        }
        PickedStoryMedia(
            item = UploadItem(
                path = target.absolutePath,
                kind = kind,
                mimeType = mime,
                fileName = safeName,
                width = width,
                height = height,
                duration = duration,
            ),
            displayName = name,
        )
    } catch (e: CancellationException) {
        dest?.delete()
        throw e
    } catch (e: Exception) {
        dest?.delete()
        null
    }
}

/** One-row dropdown for a single choice among many options. */
@Composable
private fun <T> StoryChoiceDropdown(
    label: String,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { open = true }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(options.first { it.first == selected }.second),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AppMenuPopup(expanded = open, onDismiss = { open = false }) {
            AppMenuSurface {
                AppMenuGroup {
                    options.forEach { (value, labelRes) ->
                        AppMenuItem(
                            text = stringResource(labelRes),
                            selected = value == selected,
                            onClick = {
                                onSelect(value)
                                open = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StoryPostSheet(
    client: MtprotoClient,
    onDismiss: () -> Unit,
    onPosted: () -> Unit,
    onOpenArchive: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<PickedStoryMedia?>(null) }
    var caption by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(StoryPrivacy.Contacts) }
    var period by remember { mutableIntStateOf(24 * 3600) }
    var noforwards by remember { mutableStateOf(false) }
    var pinToProfile by remember { mutableStateOf(false) }
    var rtmp by remember { mutableStateOf(false) }
    var liveMessages by remember { mutableStateOf(true) }
    var liveOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var telegramError by remember { mutableStateOf<TelegramError?>(null) }
    var contacts by remember { mutableStateOf<List<SearchPeer>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<PeerId>>(emptySet()) }
    var contactQuery by remember { mutableStateOf("") }
    val pickFailedText = stringResource(R.string.stories_pick_failed)

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val media = copyPickedMedia(context, uri, "photo")
                if (media == null) error = pickFailedText else picked = media
            }
        }
    }
    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val media = copyPickedMedia(context, uri, "video")
                if (media == null) error = pickFailedText else picked = media
            }
        }
    }

    LaunchedEffect(privacy) {
        if (privacy == StoryPrivacy.Selected && contacts.isEmpty()) {
            when (val result = client.getContacts()) {
                is Outcome.Ok -> contacts = result.value.filter { !it.isGroup && !it.isChannel }
                is Outcome.Err -> telegramError = result.telegramError
            }
        }
    }

    AppModalSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.92f),
    ) {
        val listState2 = rememberLazyListState()
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalFadingEdges(listState2),
            state = listState2,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 20.dp,
                vertical = 8.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "story-post-top", contentType = "story-post") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.stories_add),
                style = MaterialTheme.typography.titleLarge,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        try {
                            photoPicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                                ),
                            )
                        } catch (e: Exception) {
                            error = pickFailedText
                        }
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.stories_post_photo))
                }
                OutlinedButton(
                    onClick = {
                        try {
                            videoPicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.VideoOnly,
                                ),
                            )
                        } catch (e: Exception) {
                            error = pickFailedText
                        }
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.stories_post_video))
                }
                OutlinedButton(onClick = onOpenArchive, enabled = !busy) {
                    Text(stringResource(R.string.stories_archive))
                }
            }
            picked?.let { media ->
                Text(
                    text = stringResource(R.string.stories_add),
                    style = MaterialTheme.typography.titleLarge,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            try {
                                photoPicker.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly,
                                    ),
                                )
                            } catch (e: Exception) {
                                error = pickFailedText
                            }
                        },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.stories_post_photo))
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                videoPicker.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.VideoOnly,
                                    ),
                                )
                            } catch (e: Exception) {
                                error = pickFailedText
                            }
                        },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.stories_post_video))
                    }
                    OutlinedButton(onClick = onOpenArchive, enabled = !busy) {
                        Text(stringResource(R.string.stories_archive))
                    }
                }
            }
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                label = { Text(stringResource(R.string.stories_caption)) },
                modifier = Modifier.fillMaxWidth(),
            )
            StoryChoiceDropdown(
                label = stringResource(R.string.stories_privacy),
                options = listOf(
                    StoryPrivacy.Everyone to R.string.stories_privacy_everyone,
                    StoryPrivacy.Contacts to R.string.stories_privacy_contacts,
                    StoryPrivacy.CloseFriends to R.string.stories_privacy_close_friends,
                    StoryPrivacy.Selected to R.string.stories_privacy_selected,
                ),
                selected = privacy,
                onSelect = { privacy = it },
            )
                }
            }
            if (privacy == StoryPrivacy.Selected) {
                item(key = "story-post-selected", contentType = "story-post") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.stories_privacy_selected_count, selected.size),
                    style = MaterialTheme.typography.bodySmall,
                )
                SearchField(
                    query = contactQuery,
                    onQueryChanged = { contactQuery = it },
                    placeholder = stringResource(R.string.chats_contacts_search),
                    closeLabel = stringResource(R.string.chats_search_close),
                )
                    }
                }
                    itemsIndexed(
                        contacts.filter { contact ->
                            contactQuery.isBlank() ||
                                contact.title.contains(contactQuery, ignoreCase = true) ||
                                contact.username?.contains(contactQuery, ignoreCase = true) == true
                        },
                        key = { _, contact -> contact.id.value },
                        contentType = { _, _ -> "contact" },
                    ) { index, contact ->
                        PeerPickerRow(
                            modifier = listItemMotion(index = index),
                            title = contact.title,
                            subtitle = contact.username?.takeIf { it.isNotBlank() }
                                ?.let { "@$it" },
                            selected = contact.id in selected,
                            onClick = {
                                selected = if (contact.id in selected) {
                                    selected - contact.id
                                } else {
                                    selected + contact.id
                                }
                            },
                        )
                    }
            }
            item(key = "story-post-rest", contentType = "story-post") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Custom story expiration is Premium; free posts last 24h.
            val download by DownloadSettings.state.collectAsStateWithLifecycle()
            StoryChoiceDropdown(
                label = stringResource(R.string.stories_period),
                options = listOf(
                    6 * 3600 to R.string.stories_period_6h,
                    12 * 3600 to R.string.stories_period_12h,
                    24 * 3600 to R.string.stories_period_24h,
                    48 * 3600 to R.string.stories_period_48h,
                ).filter { download.premium != false || it.first == 24 * 3600 },
                selected = period,
                onSelect = { period = it },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.stories_live),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.stories_pin_profile),
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = pinToProfile, onCheckedChange = { pinToProfile = it })
            }
            Button(
                onClick = {
                    val media = picked ?: return@Button
                    scope.launch {
                        busy = true
                        error = null
                        when (val result = client.sendStory(
                            peerId = PeerId(0),
                            item = media.item.copy(caption = caption),
                            privacy = privacy,
                            selectedPeerIds = selected.toList(),
                            periodSeconds = period,
                            pinned = pinToProfile,
                            noforwards = noforwards,
                        )) {
                            is Outcome.Ok -> onPosted()
                            is Outcome.Err -> telegramError = result.telegramError
                        }
                        busy = false
                    }
                },
                enabled = !busy && picked != null &&
                    (privacy != StoryPrivacy.Selected || selected.isNotEmpty()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(
                        if (busy) R.string.stories_posting else R.string.stories_post,
                    ),
                )
            }
            Text(
                text = stringResource(R.string.stories_live),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.stories_live_rtmp),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = rtmp,
                    onCheckedChange = { rtmp = it },
                    enabled = !busy,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.stories_live_messages),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = liveMessages,
                    onCheckedChange = { liveMessages = it },
                    enabled = !busy,
                )
            }
            Button(
                onClick = { liveOpen = true },
                enabled = !busy &&
                    (privacy != StoryPrivacy.Selected || selected.isNotEmpty()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.stories_live_start))
            }
            error?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            telegramError?.let {
                Text(
                    text = it.toUiMessage(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
    if (liveOpen) {
        LiveBroadcastDialog(
            client = client,
            caption = caption,
            privacy = privacy,
            selectedPeerIds = selected.toList(),
            rtmp = rtmp,
            messagesEnabled = liveMessages,
            onDismiss = {
                liveOpen = false
                onPosted()
            },
        )
    }
}

@Composable
private fun StoryArchiveDialog(
    client: MtprotoClient,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var stories by remember { mutableStateOf<List<Story>>(emptyList()) }
    var count by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var telegramError by remember { mutableStateOf<TelegramError?>(null) }
    var viewing by remember { mutableStateOf<Story?>(null) }
    var confirmingDelete by remember { mutableStateOf<Story?>(null) }
    var lastOffsetId by remember { mutableIntStateOf(0) }
    var failedOffset by remember { mutableStateOf<Int?>(null) }
    var actionBusy by remember { mutableStateOf(false) }
    var loadInFlight by remember { mutableStateOf(false) }
    var pendingReload by remember { mutableStateOf(false) }
    val pinFailedText = stringResource(R.string.stories_pin_failed)
    val deleteFailedText = stringResource(R.string.stories_delete_failed)
    val myStoryTitle = stringResource(R.string.stories_my_story)

    fun load(offsetId: Int) {
        if (loadInFlight) {
            if (offsetId == 0) pendingReload = true
            return
        }
        loadInFlight = true
        if (offsetId == 0) lastOffsetId = 0
        scope.launch {
            loading = true
            when (val result = client.getStoriesArchive(PeerId(0), offsetId, 50)) {
                is Outcome.Ok -> {
                    count = result.value.count
                    val merged = if (offsetId == 0) {
                        result.value.stories
                    } else {
                        (stories + result.value.stories).distinctBy { it.storyId }
                    }
                    if (offsetId != 0 && merged.size == stories.size) {
                        count = merged.size
                    }
                    stories = merged
                    if (offsetId != 0) lastOffsetId = offsetId
                    error = null
                    failedOffset = null
                }
                is Outcome.Err -> {
                    telegramError = result.telegramError
                    failedOffset = offsetId
                }
            }
            loading = false
            loadInFlight = false
            if (pendingReload) {
                pendingReload = false
                load(0)
            }
        }
    }

    LaunchedEffect(client) { load(0) }

    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.stories_archive),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.stories_close),
                    )
                }
            }
            if (loading && stories.isEmpty()) {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp))
            }
            if (!loading && error == null && telegramError == null && stories.isEmpty()) {
                Text(stringResource(R.string.stories_archive_empty))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScrollWithFadingEdges(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stories.forEach { story ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewing = story },
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = DateFormat.getDateTimeInstance()
                                    .format(Date(story.date * 1000L)),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            story.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                                Text(
                                    text = caption,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.stories_views,
                                    story.viewsCount,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    actionBusy = true
                                    when (val result = client.toggleStoryPinned(
                                        PeerId(0),
                                        listOf(story.storyId),
                                        !story.pinned,
                                    )) {
                                        is Outcome.Ok -> {
                                            if (story.storyId in result.value) {
                                                stories = stories.map {
                                                    if (it.storyId == story.storyId) {
                                                        it.copy(pinned = !story.pinned)
                                                    } else {
                                                        it
                                                    }
                                                }
                                                error = null
                                                load(0)
                                            } else {
                                                error = pinFailedText
                                                failedOffset = null
                                            }
                                        }
                                        is Outcome.Err -> {
                                            telegramError = result.telegramError
                                            failedOffset = null
                                        }
                                    }
                                    actionBusy = false
                                }
                            },
                            enabled = !loading && !actionBusy,
                        ) {
                            Text(
                                stringResource(
                                    if (story.pinned) {
                                        R.string.stories_unpin
                                    } else {
                                        R.string.stories_pin
                                    },
                                ),
                            )
                        }
                        TextButton(
                            onClick = { confirmingDelete = story },
                            enabled = !loading && !actionBusy,
                        ) {
                            Text(stringResource(R.string.stories_delete))
                        }
                    }
                }
                if (stories.size < count && failedOffset == null &&
                    (stories.lastOrNull()?.storyId ?: 0) != lastOffsetId
                ) {
                    OutlinedButton(
                        onClick = { load(stories.lastOrNull()?.storyId ?: 0) },
                        enabled = !loading && !actionBusy,
                    ) {
                        Text(stringResource(R.string.stories_load_more))
                    }
                }
            }
            val archiveError = telegramError?.toUiMessage() ?: error
            archiveError?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    failedOffset?.let { offset ->
                        TextButton(
                            onClick = { load(offset) },
                            enabled = !loading && !actionBusy,
                        ) {
                            Text(stringResource(R.string.stories_retry))
                        }
                    }
                }
            }
        }
    }
    confirmingDelete?.let { story ->
        AppAlertDialog(
            onDismissRequest = { confirmingDelete = null },
            text = { Text(stringResource(R.string.stories_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = null
                        scope.launch {
                            actionBusy = true
                            when (val result = client.deleteStories(
                                PeerId(0),
                                listOf(story.storyId),
                            )) {
                                is Outcome.Ok -> {
                                    if (story.storyId in result.value) {
                                        stories = stories.filterNot {
                                            it.storyId == story.storyId
                                        }
                                        count = (count - 1).coerceAtLeast(stories.size)
                                        error = null
                                        lastOffsetId = 0
                                        load(0)
                                    } else {
                                        error = deleteFailedText
                                        failedOffset = null
                                    }
                                }
                                is Outcome.Err -> {
                                    telegramError = result.telegramError
                                    failedOffset = null
                                }
                            }
                            actionBusy = false
                        }
                    },
                    enabled = !actionBusy,
                ) {
                    Text(stringResource(R.string.stories_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = null }) {
                    Text(stringResource(R.string.stories_close))
                }
            },
        )
    }
    viewing?.let { story ->
        StoryViewer(
            client = client,
            peer = PeerStories(
                peerId = story.peerId,
                title = myStoryTitle,
                stories = listOf(story),
            ),
            onDismiss = { viewing = null },
            onMutated = {
                lastOffsetId = 0
                load(0)
            },
        )
    }
}

private enum class StoryViewersFilter { All, Contacts, ReactionsFirst, ForwardsFirst }

/** Viewers of an own story: display name and avatar, never a raw user id. */
@Composable
private fun StoryViewersDialog(
    client: MtprotoClient,
    peerId: PeerId,
    storyId: Int,
    mediaRepository: MediaRepository?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(StoryViewersFilter.All) }
    var viewers by remember { mutableStateOf<List<StoryViewer>>(emptyList()) }
    var nextOffset by remember { mutableStateOf<String?>(null) }
    var total by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<TelegramError?>(null) }

    fun load(reset: Boolean) {
        if (loading && !reset) return
        loading = true
        scope.launch {
            val result = client.getStoryViewsList(
                peerId = peerId,
                storyId = storyId,
                offset = if (reset) "" else nextOffset.orEmpty(),
                limit = 50,
                justContacts = filter == StoryViewersFilter.Contacts,
                reactionsFirst = filter == StoryViewersFilter.ReactionsFirst,
                forwardsFirst = filter == StoryViewersFilter.ForwardsFirst,
            )
            when (result) {
                is Outcome.Ok -> {
                    viewers = if (reset) {
                        result.value.viewers
                    } else {
                        (viewers + result.value.viewers).distinctBy { it.userId }
                    }
                    total = result.value.viewsCount
                    nextOffset = result.value.nextOffset
                    error = null
                }
                is Outcome.Err -> error = result.telegramError
            }
            loading = false
        }
    }

    LaunchedEffect(filter) { load(reset = true) }

    AppModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.stories_viewers_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.stories_views, total),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StoryChoiceDropdown(
                label = stringResource(R.string.stories_viewers_filter),
                options = listOf(
                    StoryViewersFilter.All to R.string.stories_viewers_all,
                    StoryViewersFilter.Contacts to R.string.stories_viewers_contacts,
                    StoryViewersFilter.ReactionsFirst to R.string.stories_viewers_reactions_first,
                    StoryViewersFilter.ForwardsFirst to R.string.stories_viewers_forwards_first,
                ),
                selected = filter,
                onSelect = { filter = it },
            )
            when {
                loading && viewers.isEmpty() -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                error != null && viewers.isEmpty() -> Column(
                    modifier = Modifier.padding(vertical = 16.dp),
                ) {
                    Text(
                        text = error!!.toUiMessage(),
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = { load(reset = true) }) {
                        Text(stringResource(R.string.stories_retry))
                    }
                }
                viewers.isEmpty() -> Text(
                    text = stringResource(R.string.stories_viewers_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                else -> {
                    val listState3 = rememberLazyListState()
                    LazyColumn(modifier = Modifier.weight(1f).verticalFadingEdges(listState3), state = listState3) {
                        itemsIndexed(
                            viewers,
                            key = { _, viewer -> viewer.userId.value },
                        ) { index, viewer ->
                            StoryViewerRow(
                                viewer,
                                mediaRepository,
                                modifier = listItemMotion(index = index),
                            )
                        }
                        if (nextOffset != null) {
                            item(key = "viewers-more") {
                                TextButton(
                                    onClick = { load(reset = false) },
                                    enabled = !loading,
                                    modifier = listItemMotion(index = 0).fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.stories_load_more))
                                }
                            }
                        }
                        error?.let { failure ->
                            item(key = "viewers-error") {
                                Text(
                                    text = failure.toUiMessage(),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = listItemMotion(index = 0)
                                        .padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryViewerRow(
    viewer: StoryViewer,
    mediaRepository: MediaRepository?,
    modifier: Modifier = Modifier,
) {
    val title = viewer.title?.takeIf { it.isNotBlank() }
        ?: viewer.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
        ?: stringResource(R.string.stories_viewer_unknown)
    var avatarFile by remember(viewer.userId, viewer.avatarCacheKey) {
        mutableStateOf<File?>(null)
    }
    LaunchedEffect(viewer.userId, viewer.avatarCacheKey, mediaRepository) {
        val repo = mediaRepository ?: return@LaunchedEffect
        val key = viewer.avatarCacheKey ?: return@LaunchedEffect
        avatarFile = withContext(Dispatchers.IO) { repo.cachedSmallAvatar(key) }
            ?: (repo.ensureLocalAvatar(viewer.userId, key) as? Outcome.Ok)?.value
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PeerAvatar(title = title, size = 44.dp, imageFile = avatarFile)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                viewer.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
                DateFormat.getDateTimeInstance().format(Date(viewer.date * 1000L)),
            ).joinToString(" · ")
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        viewer.reactionEmoticon?.let { emoticon ->
            Text(text = emoticon, style = MaterialTheme.typography.titleMedium)
        }
    }
}
