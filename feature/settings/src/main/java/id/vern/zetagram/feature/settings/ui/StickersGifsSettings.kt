package id.vern.zetagram.feature.settings.ui

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import id.vern.zetagram.core.ui.components.horizontalScrollWithFadingEdges
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.FavoriteSticker
import id.vern.zetagram.core.models.ManagedStickerPack
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SavedGif
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.components.EmojiStatusMark
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.LoopingVideo
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsCard
import id.vern.zetagram.core.ui.components.SettingsCardRow
import id.vern.zetagram.core.ui.components.animationsEnabled
import id.vern.zetagram.core.ui.components.listStaggerDelayMillis
import id.vern.zetagram.core.ui.videoFile
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.feature.settings.SettingsComponent
import id.vern.zetagram.feature.settings.StickersGifsStore
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.network.http.MediaRepository
import id.vern.zetagram.network.http.mediaThumbCacheKey
import java.io.File
import id.vern.zetagram.core.ui.menu.AppDropdownMenu

internal fun LazyListScope.stickersGifsItems(
    component: SettingsComponent,
    isPremium: Boolean? = null,
) {
    item(key = "stickers-gifs-body") {
        StickersGifsBody(component, isPremium)
    }
}

/** Premium packs hide only from an account known to be free. */
internal fun List<ManagedStickerPack>.visibleFor(isPremium: Boolean?): List<ManagedStickerPack> =
    if (isPremium == false) filterNot { it.premium } else this

internal fun List<FavoriteSticker>.visibleStickersFor(isPremium: Boolean?): List<FavoriteSticker> =
    if (isPremium == false) filterNot { it.premium } else this

private enum class StickersGifsTab {
    Gifs,
    Packs,
    Trending,
    Archived,
    Favorites,
}

@Composable
private fun StickersGifsBody(component: SettingsComponent, isPremium: Boolean?) {
    val state by component.stickersGifs.collectAsStateWithLifecycle()
    var tabName by rememberSaveable { mutableStateOf(StickersGifsTab.Gifs.name) }
    val tab = StickersGifsTab.entries.firstOrNull { it.name == tabName } ?: StickersGifsTab.Gifs
    LaunchedEffect(Unit) {
        component.onStickersGifs(StickersGifsStore.Intent.Refresh)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScrollWithFadingEdges(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TabChip(
                label = stringResource(R.string.settings_stickers_tab_gifs),
                selected = tab == StickersGifsTab.Gifs,
                onClick = { tabName = StickersGifsTab.Gifs.name },
            )
            TabChip(
                label = stringResource(R.string.settings_stickers_tab_packs),
                selected = tab == StickersGifsTab.Packs,
                onClick = { tabName = StickersGifsTab.Packs.name },
            )
            TabChip(
                label = stringResource(R.string.settings_stickers_tab_trending),
                selected = tab == StickersGifsTab.Trending,
                onClick = { tabName = StickersGifsTab.Trending.name },
            )
            TabChip(
                label = stringResource(R.string.settings_stickers_tab_archived),
                selected = tab == StickersGifsTab.Archived,
                onClick = { tabName = StickersGifsTab.Archived.name },
            )
            TabChip(
                label = stringResource(R.string.settings_stickers_tab_favorites),
                selected = tab == StickersGifsTab.Favorites,
                onClick = { tabName = StickersGifsTab.Favorites.name },
            )
        }
        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        state.error?.let { error ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = { component.onStickersGifs(StickersGifsStore.Intent.Refresh) },
            ) {
                Text(stringResource(R.string.settings_stickers_retry))
            }
        }
        AppAnimatedContent(targetState = tab, label = "stickers-gifs-tab") { current ->
            Column(modifier = Modifier.fillMaxWidth()) {
                when (current) {
                    StickersGifsTab.Gifs -> GifsTab(component, state)
                    StickersGifsTab.Packs -> PacksTab(component, state)
                    StickersGifsTab.Trending -> ManagedPacksTab(
                        component = component,
                        state = state,
                        packs = state.trendingPacks.visibleFor(isPremium),
                        emptyText = stringResource(R.string.settings_stickers_trending_empty),
                    )
                    StickersGifsTab.Archived -> ManagedPacksTab(
                        component = component,
                        state = state,
                        packs = state.archivedPacks.visibleFor(isPremium),
                        emptyText = stringResource(R.string.settings_stickers_archived_empty),
                    )
                    StickersGifsTab.Favorites -> FavoritesTab(component, state, isPremium)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
    )
}

@Composable
private fun GifsTab(component: SettingsComponent, state: StickersGifsStore.State) {
    SectionHeader(stringResource(R.string.settings_stickers_saved_gifs))
    if (state.loaded && state.savedGifs.isEmpty()) {
        EmptyText(stringResource(R.string.settings_stickers_saved_gifs_empty))
    } else {
        GifGrid(
            gifs = state.savedGifs,
            mediaRepository = component.mediaRepository,
            busyKey = state.busyKey,
            remove = true,
            play = true,
            onToggle = { gif ->
                component.onStickersGifs(
                    StickersGifsStore.Intent.SetSavedGif(gif.documentId, unsave = true),
                )
            },
        )
    }
    SectionHeader(stringResource(R.string.settings_stickers_gif_candidates))
    if (state.loaded && state.gifCandidates.isEmpty()) {
        EmptyText(stringResource(R.string.settings_stickers_gif_candidates_empty))
    } else {
        GifGrid(
            gifs = state.gifCandidates,
            mediaRepository = component.mediaRepository,
            busyKey = state.busyKey,
            remove = false,
            play = false,
            onToggle = { gif ->
                component.onStickersGifs(
                    StickersGifsStore.Intent.SetSavedGif(gif.documentId, unsave = false),
                )
            },
        )
    }
}

@Composable
private fun GifGrid(
    gifs: List<SavedGif>,
    mediaRepository: MediaRepository?,
    busyKey: String?,
    remove: Boolean,
    play: Boolean,
    onToggle: (SavedGif) -> Unit,
) {
    val animations = animationsEnabled()
    val gridState = rememberLazyGridState()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 96.dp),
        state = gridState,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp).verticalFadingEdges(gridState),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        itemsIndexed(gifs, key = { _, gif -> gif.documentId }) { index, gif ->
            GifCell(
                gif = gif,
                mediaRepository = mediaRepository,
                busy = busyKey == "gif:${gif.documentId}",
                remove = remove,
                play = play && index < MaxPlayingGifs,
                onToggle = { onToggle(gif) },
                modifier = Modifier.animateItem(
                    fadeInSpec = if (animations) {
                        tween(durationMillis = 300, delayMillis = listStaggerDelayMillis(index))
                    } else {
                        null
                    },
                    fadeOutSpec = if (animations) tween(durationMillis = 140) else null,
                    placementSpec = if (animations) {
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                            visibilityThreshold = IntOffset.VisibilityThreshold,
                        )
                    } else {
                        null
                    },
                ),
            )
        }
    }
}

/** Same decoder budget the dialog GIF picker uses on low-RAM devices. */
private const val MaxPlayingGifs = 8

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GifCell(
    gif: SavedGif,
    mediaRepository: MediaRepository?,
    busy: Boolean,
    remove: Boolean,
    play: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var full by remember(mediaRepository, gif.documentId) { mutableStateOf<File?>(null) }
    var poster by remember(mediaRepository, gif.documentId) { mutableStateOf<File?>(null) }
    var menuOpen by remember(gif.documentId) { mutableStateOf(false) }
    LaunchedEffect(mediaRepository, gif.documentId) {
        val repo = mediaRepository ?: return@LaunchedEffect
        val thumbKey = gif.thumbCacheKey ?: mediaThumbCacheKey(gif.cacheKey)
        // The stripped thumb is only a placeholder: it is a few dozen pixels
        // wide and reads as blur stretched over the cell. The full document
        // is what the dialog GIF picker renders, so load that instead.
        poster = repo.cachedFile(thumbKey)
        full = repo.cachedFile(gif.cacheKey)
        if (full == null) {
            val result = repo.ensureIndexedMedia(
                PeerId(gif.documentId),
                0,
                gif.cacheKey,
                thumb = false,
                priority = MediaPriority.GIF_GRID_EDGE,
                mediaKind = "gif",
            )
            if (result is Outcome.Ok) full = result.value
        }
        if (full == null && poster == null) {
            val result = repo.ensureIndexedMedia(
                PeerId(gif.documentId),
                0,
                thumbKey,
                thumb = gif.thumbCacheKey != gif.cacheKey,
                priority = MediaPriority.THUMB,
                mediaKind = "gif",
            )
            if (result is Outcome.Ok) poster = result.value
        }
    }
    val local = full
    val isVideo by produceState(false, local) {
        value = withContext(Dispatchers.IO) { videoFile(local) }
    }
    val frame by produceState<Bitmap?>(null, local, isVideo) {
        value = if (local != null && isVideo) {
            withContext(Dispatchers.IO) { gifFrame(local) }
        } else {
            null
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(busy) {
                if (!busy) {
                    detectTapGestures(onLongPress = { menuOpen = true })
                }
            }
            .semantics {
                if (!busy) {
                    onLongClick {
                        menuOpen = true
                        true
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            local != null && isVideo && play -> LoopingVideo(
                file = local,
                modifier = Modifier.fillMaxSize(),
            )
            frame != null -> Image(
                bitmap = frame!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            local != null && !isVideo -> AsyncImage(
                model = local,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            poster != null -> AsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Icon(
                Icons.Outlined.Gif,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
        }
        AppDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (remove) {
                                R.string.settings_stickers_gif_remove
                            } else {
                                R.string.settings_stickers_gif_save
                            },
                        ),
                    )
                },
                leadingIcon = {
                    Icon(
                        if (remove) Icons.Outlined.Delete else Icons.Outlined.Add,
                        contentDescription = null,
                    )
                },
                onClick = {
                    menuOpen = false
                    onToggle()
                },
            )
        }
    }
}

private fun gifFrame(file: File): Bitmap? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } finally {
        retriever.release()
    }
}.getOrNull()

@Composable
private fun PacksTab(component: SettingsComponent, state: StickersGifsStore.State) {
    SectionHeader(stringResource(R.string.settings_stickers_installed))
    if (state.loaded && state.installedPacks.isEmpty()) {
        EmptyText(stringResource(R.string.settings_stickers_installed_empty))
    }
    state.installedPacks.forEachIndexed { index, pack ->
        PackRow(
            component = component,
            pack = pack,
            position = positionOf(index, state.installedPacks.size),
            busy = state.busyKey == "pack:${pack.id}",
            actions = PackActions.ArchiveAndRemove,
        )
    }
    SectionHeader(stringResource(R.string.settings_stickers_emoji_packs))
    if (state.loaded && state.emojiPacks.isEmpty()) {
        EmptyText(stringResource(R.string.settings_stickers_emoji_packs_empty))
    }
    state.emojiPacks.forEachIndexed { index, pack ->
        PackRow(
            component = component,
            pack = pack,
            position = positionOf(index, state.emojiPacks.size),
            busy = state.busyKey == "pack:${pack.id}",
            actions = PackActions.ArchiveAndRemove,
        )
    }
}

@Composable
private fun ManagedPacksTab(
    component: SettingsComponent,
    state: StickersGifsStore.State,
    packs: List<ManagedStickerPack>,
    emptyText: String,
) {
    Spacer(Modifier.height(8.dp))
    if (state.loaded && packs.isEmpty()) {
        EmptyText(emptyText)
    }
    packs.forEachIndexed { index, row ->
        PackRow(
            component = component,
            pack = row.pack,
            position = positionOf(index, packs.size),
            busy = state.busyKey == "pack:${row.pack.id}",
            actions = when {
                row.archived -> PackActions.UnarchiveAndRemove
                row.installed -> PackActions.ArchiveAndRemove
                else -> PackActions.Add
            },
        )
    }
}

private enum class PackActions {
    Add,
    ArchiveAndRemove,
    UnarchiveAndRemove,
}

@Composable
private fun PackRow(
    component: SettingsComponent,
    pack: StickerPack,
    position: ItemPosition,
    busy: Boolean,
    actions: PackActions,
) {
    SettingsCard(position = position) {
        SettingsCardRow(
            icon = Icons.Outlined.EmojiEmotions,
            title = pack.title.ifBlank { pack.shortName },
            subtitle = packSubtitle(pack),
            iconColor = MaterialTheme.colorScheme.primary,
            leadingContent = {
                PackPreview(
                    component = component,
                    pack = pack,
                )
            },
            trailingContent = {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                }
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            // Adding an emoji pack is Premium; sticker packs stay free.
            val download by DownloadSettings.state.collectAsStateWithLifecycle()
            when (actions) {
                PackActions.Add -> {
                    if (download.premium != false || !pack.isEmoji) TextButton(
                        onClick = {
                            component.onStickersGifs(
                                StickersGifsStore.Intent.InstallPack(pack),
                            )
                        },
                        enabled = !busy,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Text(stringResource(R.string.settings_stickers_pack_add))
                    }
                }
                PackActions.ArchiveAndRemove -> {
                    TextButton(
                        onClick = {
                            component.onStickersGifs(
                                StickersGifsStore.Intent.SetPackArchived(pack, archived = true),
                            )
                        },
                        enabled = !busy,
                    ) {
                        Icon(Icons.Outlined.Archive, contentDescription = null)
                        Text(stringResource(R.string.settings_stickers_pack_archive))
                    }
                    TextButton(
                        onClick = {
                            component.onStickersGifs(
                                StickersGifsStore.Intent.UninstallPack(pack),
                            )
                        },
                        enabled = !busy,
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null)
                        Text(stringResource(R.string.settings_stickers_pack_remove))
                    }
                }
                PackActions.UnarchiveAndRemove -> {
                    TextButton(
                        onClick = {
                            component.onStickersGifs(
                                StickersGifsStore.Intent.SetPackArchived(pack, archived = false),
                            )
                        },
                        enabled = !busy,
                    ) {
                        Icon(Icons.Outlined.Unarchive, contentDescription = null)
                        Text(stringResource(R.string.settings_stickers_pack_unarchive))
                    }
                    TextButton(
                        onClick = {
                            component.onStickersGifs(
                                StickersGifsStore.Intent.UninstallPack(pack),
                            )
                        },
                        enabled = !busy,
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null)
                        Text(stringResource(R.string.settings_stickers_pack_remove))
                    }
                }
            }
        }
    }
}

@Composable
private fun packSubtitle(pack: StickerPack): String {
    val count = stringResource(R.string.settings_stickers_pack_count, pack.count)
    return if (pack.shortName.isBlank()) count else "$count · ${pack.shortName}"
}

// Visible rows resolve their pack preview through the full-set load;
// bound that work like the dialog picker bounds pack loads.
private val PackPreviewPermits = Semaphore(3)

@Composable
private fun PackPreview(component: SettingsComponent, pack: StickerPack) {
    val mediaRepository = component.mediaRepository
    var file by remember(mediaRepository, pack.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(mediaRepository, pack.id) {
        val repo = mediaRepository ?: return@LaunchedEffect
        suspend fun download(documentId: Long): File? {
            repo.cachedFile("emoji:$documentId")?.let { return it }
            val result = repo.ensureCustomEmoji(documentId, MediaPriority.THUMB)
            return (result as? Outcome.Ok)?.value
        }
        pack.previewDocumentIds.firstOrNull()?.let { file = download(it) }
        if (file == null) {
            val documentId = PackPreviewPermits.withPermit {
                component.stickerPackPreviewDocument(pack)
            }
            if (documentId != null) file = download(documentId)
        }
    }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) {
            EmojiStatusMark(file = file, size = 36.dp)
        } else {
            Icon(
                Icons.Outlined.EmojiEmotions,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StickerPreview(documentId: Long?, mediaRepository: MediaRepository?) {
    var file by remember(mediaRepository, documentId) { mutableStateOf<File?>(null) }
    LaunchedEffect(mediaRepository, documentId) {
        val repo = mediaRepository ?: return@LaunchedEffect
        val id = documentId ?: return@LaunchedEffect
        file = repo.cachedFile("emoji:$id")
        if (file == null) {
            val result = repo.ensureCustomEmoji(id, MediaPriority.THUMB)
            if (result is Outcome.Ok) file = result.value
        }
    }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) {
            EmojiStatusMark(file = file, size = 36.dp)
        } else {
            Icon(
                Icons.Outlined.EmojiEmotions,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FavoritesTab(
    component: SettingsComponent,
    state: StickersGifsStore.State,
    isPremium: Boolean?,
) {
    val favorites = state.favoriteStickers.visibleStickersFor(isPremium)
    val candidates = state.stickerCandidates.visibleStickersFor(isPremium)
    SectionHeader(stringResource(R.string.settings_stickers_favorites))
    if (state.loaded && favorites.isEmpty()) {
        EmptyText(stringResource(R.string.settings_stickers_favorites_empty))
    } else {
        StickerGrid(
            stickers = favorites,
            mediaRepository = component.mediaRepository,
            busyKey = state.busyKey,
            favorite = true,
            onToggle = { sticker ->
                component.onStickersGifs(
                    StickersGifsStore.Intent.SetFavoriteSticker(
                        sticker.documentId,
                        unfave = true,
                    ),
                )
            },
        )
    }
    SectionHeader(stringResource(R.string.settings_stickers_sticker_candidates))
    if (state.loaded && candidates.isEmpty()) {
        EmptyText(stringResource(R.string.settings_stickers_sticker_candidates_empty))
    } else {
        StickerGrid(
            stickers = candidates,
            mediaRepository = component.mediaRepository,
            busyKey = state.busyKey,
            favorite = false,
            onToggle = { sticker ->
                component.onStickersGifs(
                    StickersGifsStore.Intent.SetFavoriteSticker(
                        sticker.documentId,
                        unfave = false,
                    ),
                )
            },
        )
    }
}

@Composable
private fun StickerGrid(
    stickers: List<FavoriteSticker>,
    mediaRepository: MediaRepository?,
    busyKey: String?,
    favorite: Boolean,
    onToggle: (FavoriteSticker) -> Unit,
) {
    val gridState2 = rememberLazyGridState()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 80.dp),
        state = gridState2,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp).verticalFadingEdges(gridState2),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(stickers, key = { it.documentId }) { sticker ->
            Column(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                StickerPreview(
                    documentId = sticker.documentId,
                    mediaRepository = mediaRepository,
                )
                if (sticker.alt.isNotBlank()) {
                    Text(sticker.alt, style = MaterialTheme.typography.bodyLarge)
                }
                IconButton(
                    onClick = { onToggle(sticker) },
                    enabled = busyKey != "sticker:${sticker.documentId}",
                ) {
                    if (busyKey == "sticker:${sticker.documentId}") {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    } else {
                        Icon(
                            if (favorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(
                                if (favorite) {
                                    R.string.settings_stickers_favorite_remove
                                } else {
                                    R.string.settings_stickers_favorite_add
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

private fun positionOf(index: Int, size: Int): ItemPosition = when {
    size <= 1 -> ItemPosition.STANDALONE
    index == 0 -> ItemPosition.TOP
    index == size - 1 -> ItemPosition.BOTTOM
    else -> ItemPosition.MIDDLE
}
