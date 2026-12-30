package id.vern.zetagram.feature.profile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import id.vern.zetagram.core.ui.components.horizontalFadingEdges
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.ProfileMusicTrack
import id.vern.zetagram.core.models.Story
import id.vern.zetagram.core.models.StoryAlbum
import id.vern.zetagram.core.models.StoryMediaKind
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.LoopingVideo
import id.vern.zetagram.feature.profile.R
import id.vern.zetagram.network.bridge.MtprotoClient

/**
 * Profile music and story albums of the viewed peer. Music tracks come
 * from `users.getSavedMusic`; on another peer's profile each track can be
 * saved to (or removed from) the own profile music. Albums come from
 * `stories.getAlbums` and open their stories.
 */
@Composable
internal fun ProfileMusicAlbumsSection(
    client: MtprotoClient,
    peerId: PeerId,
    isSelf: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var tracks by remember(peerId) { mutableStateOf<List<ProfileMusicTrack>?>(null) }
    var albums by remember(peerId) { mutableStateOf<List<StoryAlbum>?>(null) }
    var ownTrackIds by remember(peerId) { mutableStateOf<Set<Long>>(emptySet()) }
    var error by remember(peerId) { mutableStateOf<String?>(null) }
    var busyTrackId by remember(peerId) { mutableStateOf<Long?>(null) }
    var openAlbum by remember(peerId) { mutableStateOf<StoryAlbum?>(null) }

    fun load() {
        scope.launch {
            when (val result = client.getPeerProfileMusic(peerId)) {
                is Outcome.Ok -> tracks = result.value
                is Outcome.Err -> error = result.message
            }
            when (val result = client.getStoryAlbums(peerId)) {
                is Outcome.Ok -> albums = result.value
                is Outcome.Err -> error = result.message
            }
            if (!isSelf) {
                when (val result = client.getPeerProfileMusic(PeerId(0))) {
                    is Outcome.Ok ->
                        ownTrackIds = result.value.map { it.documentId }.toSet()
                    is Outcome.Err -> Unit
                }
            }
        }
    }

    LaunchedEffect(peerId) { load() }

    val shownTracks = tracks.orEmpty()
    val shownAlbums = albums.orEmpty()
    if (shownTracks.isEmpty() && shownAlbums.isEmpty()) {
        if (error != null && tracks != null && albums != null) {
            Column(modifier = modifier.padding(vertical = 8.dp)) {
                Text(
                    text = error!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { load() }) {
                    Text(stringResource(R.string.profile_music_albums_retry))
                }
            }
        }
        return
    }

    Column(modifier = modifier.padding(vertical = 8.dp)) {
        if (shownAlbums.isNotEmpty()) {
            Text(
                text = stringResource(R.string.profile_story_albums),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            val listState = rememberLazyListState()
            LazyRow(modifier = Modifier.horizontalFadingEdges(listState), state = listState, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                itemsIndexed(shownAlbums, key = { _, album -> album.id }) { index, album ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = listItemMotion(index = index)
                            .width(72.dp)
                            .clickable { openAlbum = album }
                            .padding(vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    MaterialTheme.shapes.large,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CollectionsBookmark,
                                contentDescription = album.title,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = album.title,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (shownTracks.isNotEmpty()) {
            Text(
                text = stringResource(R.string.profile_extras_profile_music),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            shownTracks.forEach { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title.ifBlank {
                                stringResource(R.string.profile_extras_music_untitled)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = listOfNotNull(
                            track.performer.takeIf { it.isNotBlank() },
                            track.duration.takeIf { it > 0 }?.let {
                                "%d:%02d".format(it / 60, it % 60)
                            },
                        ).joinToString(" · ")
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!isSelf) {
                        val saved = track.documentId in ownTrackIds
                        if (busyTrackId == track.documentId) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        } else {
                            TextButton(
                                onClick = {
                                    busyTrackId = track.documentId
                                    error = null
                                    scope.launch {
                                        when (
                                            val result = client.setProfileMusic(
                                                track.documentId,
                                                unsave = saved,
                                            )
                                        ) {
                                            is Outcome.Ok -> {
                                                ownTrackIds = if (saved) {
                                                    ownTrackIds - track.documentId
                                                } else {
                                                    ownTrackIds + track.documentId
                                                }
                                            }
                                            is Outcome.Err -> error = result.message
                                        }
                                        busyTrackId = null
                                    }
                                },
                            ) {
                                Text(
                                    stringResource(
                                        if (saved) {
                                            R.string.profile_extras_profile_music_remove
                                        } else {
                                            R.string.profile_extras_profile_music_add
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
        error?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
    }

    openAlbum?.let { album ->
        StoryAlbumSheet(
            client = client,
            peerId = peerId,
            album = album,
            onDismiss = { openAlbum = null },
        )
    }
}

@Composable
private fun StoryAlbumSheet(
    client: MtprotoClient,
    peerId: PeerId,
    album: StoryAlbum,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stories by remember(album.id) { mutableStateOf<List<Story>?>(null) }
    var error by remember(album.id) { mutableStateOf<String?>(null) }
    var preview by remember(album.id) { mutableStateOf<Pair<Story, File>?>(null) }
    var downloadingId by remember(album.id) { mutableStateOf<Int?>(null) }

    fun load() {
        scope.launch {
            when (val result = client.getAlbumStories(peerId, album.id)) {
                is Outcome.Ok -> {
                    stories = result.value
                    error = null
                }
                is Outcome.Err -> error = result.message
            }
        }
    }

    LaunchedEffect(album.id) { load() }

    AppModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            error?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            val loaded = stories
            when {
                loaded == null && error == null -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                loaded.isNullOrEmpty() -> Column {
                    Text(
                        text = stringResource(R.string.profile_story_album_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                    if (error != null) {
                        TextButton(onClick = { load() }) {
                            Text(stringResource(R.string.profile_music_albums_retry))
                        }
                    }
                }
                else -> {
                    val listState2 = rememberLazyListState()
                    LazyColumn(modifier = Modifier.weight(1f).verticalFadingEdges(listState2), state = listState2) {
                        itemsIndexed(
                            loaded,
                            key = { _, story -> story.storyId },
                        ) { index, story ->
                            Column(
                                modifier = listItemMotion(index = index)
                                    .fillMaxWidth()
                                    .clickable(enabled = downloadingId == null) {
                                        if (story.mediaKind != StoryMediaKind.Photo &&
                                            story.mediaKind != StoryMediaKind.Video
                                        ) {
                                            return@clickable
                                        }
                                        downloadingId = story.storyId
                                        scope.launch {
                                            val ext = if (
                                                story.mediaKind == StoryMediaKind.Video
                                            ) {
                                                "mp4"
                                            } else {
                                                "jpg"
                                            }
                                            val dest = File(
                                                File(context.cacheDir, "stories"),
                                                "album_${peerId.value}_${story.storyId}.$ext",
                                            )
                                            val ready = withContext(Dispatchers.IO) {
                                                dest.parentFile?.mkdirs()
                                                dest.isFile && dest.length() > 0
                                            }
                                            if (ready) {
                                                preview = story to dest
                                            } else {
                                                when (
                                                    val result = client.downloadStoryMedia(
                                                        peerId,
                                                        story.storyId,
                                                        dest.absolutePath,
                                                    )
                                                ) {
                                                    is Outcome.Ok ->
                                                        preview = story to File(result.value)
                                                    is Outcome.Err -> error = result.message
                                                }
                                            }
                                            downloadingId = null
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(
                                    text = story.caption?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.profile_story_album_story),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = DateFormat.getDateTimeInstance()
                                        .format(Date(story.date * 1000L)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (downloadingId == story.storyId) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp).padding(top = 4.dp),
                                    )
                                }
                                preview?.takeIf { it.first.storyId == story.storyId }
                                    ?.let { (_, file) ->
                                        if (story.mediaKind == StoryMediaKind.Photo) {
                                            AsyncImage(
                                                model = file,
                                                contentDescription = story.caption,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(320.dp)
                                                    .padding(top = 8.dp),
                                                contentScale = ContentScale.Fit,
                                            )
                                        } else if (story.mediaKind == StoryMediaKind.Video) {
                                            LoopingVideo(
                                                file = file,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(320.dp)
                                                    .padding(top = 8.dp),
                                                loop = true,
                                                muted = false,
                                            )
                                        }
                                    }
                            }
                        }
                    }
                }
            }
        }
    }
}
