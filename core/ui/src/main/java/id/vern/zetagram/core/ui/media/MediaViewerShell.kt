package id.vern.zetagram.core.ui.media

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.ui.FileLeases
import id.vern.zetagram.core.ui.R
import kotlin.math.absoluteValue
import id.vern.zetagram.core.ui.AppAnimatedVisibility
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.appAnimateFloatAsState
import id.vern.zetagram.core.ui.components.AppTopBarSurface
import id.vern.zetagram.core.ui.components.LocalTopBarBackdropLayer

/** Chrome auto-hide delay, per the Telegram convention. */
private const val CHROME_HIDE_MILLIS = 3_000L

/** The bottom bar blurs its backdrop at 16.dp, so a small source is enough. */
private const val BACKDROP_MAX_PX = 320
private const val BACKDROP_CAPTURE_ATTEMPTS = 8
private const val BACKDROP_CAPTURE_RETRY_MILLIS = 500L

/**
 * The one media viewer shell. Photos and videos are page types, album membership is
 * the pager data source, and background playback is the same session on another surface.
 */
@Composable
fun MediaViewerShell(
    album: MediaAlbumState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onIndexChange: (Int) -> Unit = {},
    onRequestItem: (MediaViewerItem) -> Unit = {},
    actions: MediaViewerActions = MediaViewerActions(),
    session: MediaPlaybackSession? = null,
    chatKey: String = "",
    headerTitle: String? = null,
    startChromeVisible: Boolean = true,
    allowVerticalDismiss: Boolean = true,
    testTagPrefix: String = "media-video",
    /** Accessibility label bound to the media page root. */
    mediaLabel: String? = null,
    /** Null keeps the per-chat preference; used by single-item callers. */
    startMutedOverride: Boolean? = null,
    isFirstOpen: Boolean = true,
    onFirstOpenConsumed: () -> Unit = {},
) {
    if (album.items.isEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Reserve caption slot height if any album item has a caption to keep layout height stable.
    val albumHasCaption = remember(album.items) { album.items.any { !it.caption.isNullOrBlank() } }
    val touchExploration = remember(context) {
        (context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)
            ?.isTouchExplorationEnabled == true
    }
    val motion = mediaViewerMotionEnabled()
    val chromeEffects = MediaMotion.effects<Float>(motion)
    val chromeSpatial = MediaMotion.spatial<androidx.compose.ui.unit.IntOffset>(motion)

    val pagerState = rememberPagerState(initialPage = album.index.coerceIn(0, album.items.lastIndex)) { album.items.size }
    var chromeVisible by rememberSaveable { mutableStateOf(startChromeVisible) }
    var captionOpen by rememberSaveable { mutableStateOf(false) }
    var overviewOpen by rememberSaveable { mutableStateOf(false) }
    var detent by rememberSaveable { mutableStateOf(CaptionDetent.COLLAPSED) }
    var dragDistance by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var rootHeight by remember { mutableFloatStateOf(1f) }

    val currentIndex = pagerState.currentPage.coerceIn(0, album.items.lastIndex)
    val current = album.items[currentIndex]

    // The pager owns the album position; the caller just observes it.
    LaunchedEffect(pagerState.currentPage) {
        val page = pagerState.currentPage.coerceIn(0, album.items.lastIndex)
        album.index = page
        onIndexChange(page)
    }
    LaunchedEffect(current.id, album.items) {
        val page = currentIndex
        onRequestItem(album.items[page])
        album.items.getOrNull(page + 1)?.let(onRequestItem)
        album.items.getOrNull(page - 1)?.let(onRequestItem)
    }
    LaunchedEffect(album.index, album.items.size) {
        if (album.index != pagerState.currentPage && album.index in album.items.indices) {
            pagerState.scrollToPage(album.index)
        }
    }

    // Video pages mount the shared session; photos pause it but keep it warm.
    LaunchedEffect(current.id, current.source) {
        val target = session ?: return@LaunchedEffect
        val previousItem = target.queue.getOrNull(target.index)
        val previousWasPlayingVideo = previousItem?.isVideo == true && target.playing
        // Album inheritance: a video after a playing video keeps its mute state, a video
        // after a photo starts muted. The very first open uses the caller's preference.
        val initialMute = if (isFirstOpen) {
            startMutedOverride ?: MediaViewerPrefs.muted(context, chatKey)
        } else {
            !previousWasPlayingVideo
        }
        target.setQueue(
            album.items,
            currentIndex,
            autoplay = current.isPlayable && !current.spoiler,
            startMuted = if (current.isAudio) false else initialMute,
            // After the first open the user's mute choice and the album inheritance rule win.
            preserveUserMute = !isFirstOpen,
        )
        target.attachSurface(MediaSurface.VIEWER)
        if (isFirstOpen) onFirstOpenConsumed()
    }
    // Sync pager position when player queue transitions.
    LaunchedEffect(session, pagerState, motion) {
        val target = session ?: return@LaunchedEffect
        target.onVideoQueueStep = { position ->
            scope.launch {
                if (motion) pagerState.animateScrollToPage(position)
                else pagerState.scrollToPage(position)
            }
        }
    }
    LaunchedEffect(current.id, session?.videoHdr) {
        if (current.isVideo && session?.current?.id == current.id) {
            album.setHdr(current.id, session.videoHdr)
        }
    }
    var speedBeforeHold by remember { mutableFloatStateOf(1f) }
    val pageIsVideo by rememberUpdatedState(current.isPlayable)
    DisposableEffect(session) {
        onDispose {
            session?.onVideoQueueStep = null
            if (session?.audioOnly == true || pageIsVideo) {
                session?.attachSurface(MediaSurface.MINI_PLAYER)
            } else {
                session?.stop()
            }
        }
    }

    // Auto-hide chrome during playback when menus and captions are closed.
    var overflowOpen by remember { mutableStateOf(false) }
    val chromeAutoHide = current.isVideo &&
        !touchExploration &&
        !captionOpen &&
        !overviewOpen &&
        !overflowOpen &&
        session?.playing == true
    var chromeTouchedAt by remember { mutableIntStateOf(0) }
    LaunchedEffect(chromeVisible, chromeAutoHide, chromeTouchedAt) {
        if (!chromeVisible || !chromeAutoHide) return@LaunchedEffect
        delay(CHROME_HIDE_MILLIS)
        chromeVisible = false
    }

    val dismiss: () -> Unit = {
        session?.holdPosition()
        if (session != null && !pageIsVideo && !session.audioOnly) {
            session.stop()
        }
        if (allowVerticalDismiss) onDismiss() else chromeVisible = false
    }

    androidx.activity.compose.PredictiveBackHandler(
        enabled = allowVerticalDismiss && !captionOpen && !overviewOpen && !overflowOpen,
    ) { events ->
        try {
            dragging = true
            events.collect { event ->
                dragDistance = event.progress.coerceIn(0f, 1f) * rootHeight
            }
            // Normal completion is the system's commit, even for a short back gesture.
            dismiss()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            dragDistance = 0f
            throw cancelled
        } finally {
            dragging = false
        }
    }
    val settledDrag by appAnimateFloatAsState(
        targetValue = dragDistance,
        animationSpec = if (dragging) snap() else MediaMotion.spatial(motion),
        label = "dragSettle",
    )
    val mediaLayer = rememberGraphicsLayer()
    var mediaPosition by remember { mutableStateOf(Offset.Zero) }
    // The bottom bar cannot sample the pager recording: the photo page is an
    // ImageView and the video page a SurfaceView, and AndroidView content is
    // not drawn into a GraphicsLayer, so that recording is transparent where
    // the media is and the bar showed the sharp media through its container
    // tint. The bottom bar samples its own layer instead: the viewer
    // background with a real image of the current item fitted exactly where
    // the media sits, recorded below and blurred by the same AppTopBarSurface.
    // The image comes from the poster when there is one, else from the local
    // media file itself, else from one captured frame of a streamed video;
    // stopping at the poster left every item without one over a flat layer.
    val bottomBackdropLayer = rememberGraphicsLayer()
    var bottomBackdropRevision by remember { mutableIntStateOf(0) }
    val bottomBackdropLocalFile = (current.source as? MediaSource.Local)?.file
    var bottomBackdropImage by remember(
        current.id,
        current.kind,
        current.preview,
        bottomBackdropLocalFile,
        current.contentRevision,
        current.spoiler,
    ) {
        mutableStateOf<ImageBitmap?>(null)
    }
    // Chrome and playing are keys so a capture that could not run yet, such
    // as a spoiler video still concealed, retries when the bar shows again
    // or playback starts; an image already found is kept as it is.
    LaunchedEffect(
        current.id,
        current.kind,
        current.preview,
        bottomBackdropLocalFile,
        current.contentRevision,
        current.spoiler,
        session,
        chromeVisible,
        session?.playing,
    ) {
        // Below API 31 the surface uses its gradient fallback and the layer
        // is never recorded, so no backdrop source is needed there.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@LaunchedEffect
        if (bottomBackdropImage != null) return@LaunchedEffect
        val item = current
        val decoded = withContext(Dispatchers.IO) {
            decodeBottomBackdrop(item, bottomBackdropLocalFile)
        }
        if (decoded != null) {
            bottomBackdropImage = decoded.asImageBitmap()
            return@LaunchedEffect
        }
        val target = session ?: return@LaunchedEffect
        if (!item.isVideo) return@LaunchedEffect
        for (attempt in 0 until BACKDROP_CAPTURE_ATTEMPTS) {
            if (attempt > 0) delay(BACKDROP_CAPTURE_RETRY_MILLIS)
            val frame = target.captureViewerFrame(item) ?: continue
            // A surface that has not rendered yet captures black; keep
            // trying while attempts remain, then accept the frame as the
            // real one even if the scene itself is black.
            if (attempt < BACKDROP_CAPTURE_ATTEMPTS - 1 && isNearBlack(frame)) {
                frame.recycle()
                continue
            }
            bottomBackdropImage = withContext(Dispatchers.Default) {
                if (item.spoiler) spoilerBlurredBitmap(frame) else limitBackdropBitmap(frame)
            }.asImageBitmap()
            return@LaunchedEffect
        }
    }
    LaunchedEffect(bottomBackdropImage) { bottomBackdropRevision++ }
    val viewerBackground = MaterialTheme.colorScheme.surfaceContainerLowest
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(viewerBackground)
            .onSizeChanged { rootHeight = it.height.toFloat().coerceAtLeast(1f) }
            .graphicsLayer {
                translationY = settledDrag
                alpha = 1f - (settledDrag.absoluteValue / rootHeight * 0.45f).coerceIn(0f, 0.45f)
            },
    ) {
        // Records the bottom bar's backdrop and paints nothing itself: the
        // viewer background (the letterbox around the media) plus the
        // current item's backdrop image fitted and centered like the media
        // page. Until a source above produces that image the layer is the
        // letterbox alone. First child, so the recording lands before the
        // bar samples it in the same frame.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@drawWithContent
                    val image = bottomBackdropImage
                    bottomBackdropLayer.record(
                        IntSize(
                            size.width.toInt().coerceAtLeast(1),
                            size.height.toInt().coerceAtLeast(1),
                        ),
                    ) {
                        drawRect(viewerBackground)
                        if (image != null && image.width > 0 && image.height > 0) {
                            val scale = minOf(
                                size.width / image.width,
                                size.height / image.height,
                            )
                            val fittedWidth = (image.width * scale).toInt().coerceAtLeast(1)
                            val fittedHeight = (image.height * scale).toInt().coerceAtLeast(1)
                            drawImage(
                                image = image,
                                dstOffset = IntOffset(
                                    ((size.width - fittedWidth) / 2f).toInt(),
                                    ((size.height - fittedHeight) / 2f).toInt(),
                                ),
                                dstSize = IntSize(fittedWidth, fittedHeight),
                                filterQuality = FilterQuality.Medium,
                            )
                        }
                    }
                },
        )
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            key = { page -> album.items[page].id },
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { mediaPosition = it.positionInWindow() }
                .drawWithContent {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        mediaLayer.record { this@drawWithContent.drawContent() }
                    }
                    drawContent()
                },
        ) { page ->
            val item = album.items.getOrNull(page) ?: return@HorizontalPager
            val active = page == currentIndex
            val label = pageLabel(item, page, album, mediaLabel)
            when {
                item.isAudio && session != null -> Surface(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                        .semantics { contentDescription = label },
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(item.fileName ?: item.senderName.orEmpty(), style = MaterialTheme.typography.titleLarge)
                        MediaPlayPauseHero(
                            playing = active && session.playing,
                            enabled = active && item.source != null && !session.failed,
                            contentDescriptionPlay = stringResource(R.string.media_video_play),
                            contentDescriptionPause = stringResource(R.string.media_video_pause),
                            onClick = { session.togglePlayPause() },
                        )
                    }
                }
                item.kind == MediaViewerKind.UNKNOWN -> Spacer(Modifier.fillMaxSize().semantics { contentDescription = label })
                item.isVideo && session != null -> MediaVideoPage(
                    item = item,
                    session = session,
                    active = active,
                    chromeVisible = chromeVisible,
                    playing = session.playing && active,
                    onToggleChrome = { chromeVisible = !chromeVisible; chromeTouchedAt++ },
                    onDragProgress = { dragging = true; dragDistance = it },
                    onDragEnd = { shouldDismiss, swipeUp ->
                        dragging = false
                        if (shouldDismiss && allowVerticalDismiss) dismiss()
                        else if (swipeUp && actions.canPictureInPicture && active) actions.onEnterPictureInPicture()
                        else dragDistance = 0f
                    },
                    onDoubleTapSeek = { delta -> session.seekBy(delta) },
                    onHoldSpeed = { fast ->
                        // Restore whatever speed the user picked, not a hard-coded 1x.
                        if (fast) {
                            speedBeforeHold = session.speed
                            session.changeSpeed(2f)
                        } else {
                            session.changeSpeed(speedBeforeHold)
                        }
                    },
                    testTagPrefix = testTagPrefix,
                    modifier = Modifier.mediaViewerSharedBounds(item.id, active),
                    label = label,
                )
                else -> MediaPhotoPage(
                    item = item,
                    active = active,
                    onToggleChrome = { chromeVisible = !chromeVisible; chromeTouchedAt++ },
                    onDragProgress = { dragging = true; dragDistance = it },
                    onDragEnd = { shouldDismiss ->
                        dragging = false
                        if (shouldDismiss && allowVerticalDismiss) dismiss() else dragDistance = 0f
                    },
                    modifier = Modifier.mediaViewerSharedBounds(item.id, active),
                    label = label,
                    onHdrDetected = { album.setHdr(item.id, it) },
                    onDimensionsDetected = { width, height -> album.setDimensions(item.id, width, height) },
                )
            }
        }

        AppAnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(chromeEffects) + slideInVertically(chromeSpatial) { -it / 6 },
            exit = fadeOut(chromeEffects) + slideOutVertically(chromeSpatial) { -it / 6 },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            CompositionLocalProvider(LocalTopBarBackdropLayer provides mediaLayer) {
            MediaTopBar(
                title = headerTitle ?: current.senderName.orEmpty(),
                date = current.dateLabel.orEmpty(),
                counter = if (album.count > 1) {
                    stringResource(R.string.media_viewer_page_position, currentIndex + 1, album.count)
                } else null,
                onClose = dismiss,
                hdr = current.hdr != MediaHdr.None,
                menu = {
                    MediaViewerOverflow(
                        item = current, actions = actions, session = session, chatKey = chatKey,
                        albumSize = album.count,
                        onOpenCaption = { captionOpen = true; detent = CaptionDetent.HALF },
                        onOpenOverview = { overviewOpen = true },
                        onVisibilityChange = { overflowOpen = it; if (it) chromeTouchedAt++ },
                    )
                },
            )
            }
        }

        current.ttlSeconds?.let { ttl ->
            var remainingSeconds by remember(current.id, ttl) {
                mutableStateOf(
                    MediaTtlCountdowns.shared.remainingSeconds(current.id)
                        ?: ttl.takeIf { it != Int.MAX_VALUE }
                )
            }
            LaunchedEffect(current.id, ttl, current.spoiler) {
                if (ttl == Int.MAX_VALUE) return@LaunchedEffect
                // Opening the viewer starts the countdown only when the
                // media is not spoiler-concealed; revealing starts it
                // from the page. Returning to the item never resets it.
                if (!current.spoiler) {
                    MediaTtlCountdowns.shared.start(current.id, ttl)
                }
                while (true) {
                    val remaining = MediaTtlCountdowns.shared.remainingSeconds(current.id)
                    if (remaining != null) {
                        remainingSeconds = remaining
                        if (remaining <= 0) {
                            dismiss()
                            break
                        }
                    }
                    delay(250)
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 76.dp),
            ) {
                Text(
                    text = if (ttl == Int.MAX_VALUE) {
                        stringResource(R.string.media_viewer_view_once)
                    } else {
                        stringResource(R.string.media_viewer_ttl_seconds, remainingSeconds ?: ttl)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        // Caption, timeline, transport and filmstrip share ONE frosted surface, the same
        // AppTopBarSurface as the top bar over the bottom backdrop layer recorded above,
        // so the caption reads as part of the viewer chrome instead of a strip floating
        // over the media. Everything here hides together with the chrome.
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            AppAnimatedVisibility(
                visible = chromeVisible && (!current.caption.isNullOrBlank() || current.isPlayable || album.count > 1),
                enter = fadeIn(chromeEffects) +
                    slideInVertically(MediaMotion.spatial(motion)) { it / 4 },
                exit = fadeOut(chromeEffects) +
                    slideOutVertically(MediaMotion.spatial(motion)) { it / 4 },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.fillMaxWidth().animateContentSize(MediaMotion.quick(motion))) {
                    CompositionLocalProvider(LocalTopBarBackdropLayer provides bottomBackdropLayer) {
                    AppTopBarSurface(
                        lineAtTop = true,
                        backdropOrigin = mediaPosition,
                        backdropRevision = bottomBackdropRevision,
                    ) {
                    CompositionLocalProvider(
                        LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(
                            Modifier.windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                            ),
                        ) {
                            if (!captionOpen) {
                                ViewerCaptionRow(
                                    caption = current.caption,
                                    entities = current.captionEntities,
                                    actions = actions,
                                    reserved = !current.caption.isNullOrBlank(),
                                    onExpand = { captionOpen = true; detent = CaptionDetent.HALF },
                                )
                            }
                            AppAnimatedContent(
                                targetState = current.isPlayable && session != null,
                                transitionSpec = {
                                    fadeIn(chromeEffects) togetherWith
                                        fadeOut(chromeEffects)
                                },
                                label = "controlSet",
                            ) { videoControls ->
                                if (videoControls && session != null) {
                                    VideoControlCluster(
                                        session = session,
                                        chatKey = chatKey,
                                        item = current,
                                        actions = actions,
                                        onOpenCaption = { captionOpen = true; detent = CaptionDetent.HALF },
                                        onScrubStart = { chromeVisible = true; chromeTouchedAt++ },
                                        onOverflowChange = { open ->
                                            overflowOpen = open
                                            if (open) chromeTouchedAt++
                                        },
                                    )
                                } else {
                                    Spacer(Modifier.height(6.dp))
                                }
                            }
                            if (album.count > 1 && !captionOpen) {
                                Filmstrip(
                                    items = album.items,
                                    currentIndex = currentIndex,
                                    onSelect = { target ->
                                        if (album.selection.active) album.toggleSelection(album.items[target].id)
                                        else scope.launch {
                                            if (motion) pagerState.animateScrollToPage(target)
                                            else pagerState.scrollToPage(target)
                                        }
                                    },
                                    selectedIds = album.selection.ids,
                                    onLongPress = { target -> album.toggleSelection(album.items[target].id) },
                                )
                            }
                        }
                    }
                    }
                    }
                }
            }
        }

        if (current.kind == MediaViewerKind.UNKNOWN || (current.failed && current.source == null)) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.media_video_error),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (actions.canRetry && current.kind != MediaViewerKind.UNKNOWN) {
                            TextButton(onClick = { actions.onRetry(current) }) {
                                Text(stringResource(R.string.media_video_retry))
                            }
                        }
                        TextButton(onClick = { actions.onOpenExternally(current) }) {
                            Text(stringResource(R.string.media_action_open_externally))
                        }
                    }
                }
            }
        }

        if (overviewOpen) {
            AlbumOverview(
                album = album,
                onSelect = { target -> scope.launch {
                    if (motion) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)
                } },
                onDismiss = { overviewOpen = false },
            )
        }
        val wideLayout = LocalConfiguration.current.screenWidthDp >= 600
        MediaCaptionSheet(
            visible = captionOpen,
            detent = detent,
            item = current,
            index = currentIndex,
            albumSize = album.count,
            actions = actions,
            sideSheet = wideLayout,
            onDetentChange = { detent = it },
            onCollapse = { captionOpen = false },
            modifier = if (wideLayout) {
                Modifier.align(Alignment.CenterEnd)
            } else {
                Modifier.align(Alignment.BottomCenter)
            },
        )
    }
}

/** Formats accessibility description for a media page item. */
@Composable
private fun pageLabel(
    item: MediaViewerItem,
    index: Int,
    album: MediaAlbumState,
    explicit: String?,
): String {
    if (explicit != null) return explicit
    val kind = stringResource(
        when (item.kind) {
            MediaViewerKind.PHOTO -> R.string.media_badge_photo_lower
            MediaViewerKind.VIDEO -> R.string.media_badge_video_lower
            MediaViewerKind.VIDEO_NOTE -> R.string.media_kind_video_note
            MediaViewerKind.VOICE -> R.string.media_kind_voice
            MediaViewerKind.AUDIO -> R.string.media_kind_audio
            MediaViewerKind.UNKNOWN -> R.string.media_kind_unknown
        },
    )
    val kindAndHdr = if (item.hdr != MediaHdr.None) {
        stringResource(R.string.media_viewer_kind_hdr, kind, stringResource(R.string.media_info_hdr))
    } else kind
    val position = stringResource(R.string.media_viewer_page_position, index + 1, album.count)
    val sender = item.senderName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.media_sender_unknown)
    return stringResource(R.string.media_viewer_page_item, position, kindAndHdr, sender, item.dateLabel.orEmpty())
}

/**
 * The bottom bar's blur source from files: the poster when it decodes as an
 * image, else the local media file itself (a photo decoded small, a video
 * frame), else the preview file when that file is the video. Spoiler items
 * only ever produce the 12x12 spoiler blur. Null when no file yields an
 * image; the caller then captures a streamed video's frame instead.
 */
private fun decodeBottomBackdrop(
    item: MediaViewerItem,
    localFile: java.io.File?,
): android.graphics.Bitmap? {
    val preview = item.preview
    if (preview != null) {
        val poster = if (item.spoiler) decodeSpoilerPreview(preview)
        else decodeBackdropImage(preview)
        if (poster != null) return poster
    }
    if (localFile != null) {
        val local = when {
            item.isVideo -> extractBackdropFrame(localFile)?.let { frame ->
                if (item.spoiler) spoilerBlurredBitmap(frame) else frame
            }
            item.spoiler -> decodeSpoilerPreview(localFile)
            else -> decodeBackdropImage(localFile)
        }
        if (local != null) return local
    }
    if (preview != null && item.isVideo) {
        return extractBackdropFrame(preview)?.let { frame ->
            if (item.spoiler) spoilerBlurredBitmap(frame) else frame
        }
    }
    return null
}

/** An image file decoded small, since the bar blurs it at 16.dp. */
private fun decodeBackdropImage(file: java.io.File): android.graphics.Bitmap? =
    FileLeases.hold(file) {
        val bounds = android.graphics.BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        try {
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
        } catch (_: IllegalArgumentException) {
            return@hold null
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@hold null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > BACKDROP_MAX_PX) sample *= 2
        val decoded = try {
            android.graphics.BitmapFactory.decodeFile(
                file.absolutePath,
                android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
            )
        } catch (_: IllegalArgumentException) {
            null
        } ?: return@hold null
        orientBackdropImage(file, decoded)
    }

/** BitmapFactory ignores EXIF orientation; the photo page does not. */
private fun orientBackdropImage(
    file: java.io.File,
    bitmap: android.graphics.Bitmap,
): android.graphics.Bitmap {
    val orientation = try {
        android.media.ExifInterface(file.absolutePath).getAttributeInt(
            android.media.ExifInterface.TAG_ORIENTATION,
            android.media.ExifInterface.ORIENTATION_NORMAL,
        )
    } catch (_: java.io.IOException) {
        return bitmap
    } catch (_: RuntimeException) {
        return bitmap
    }
    val matrix = android.graphics.Matrix()
    when (orientation) {
        android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        else -> return bitmap
    }
    val oriented = try {
        android.graphics.Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true,
        )
    } catch (_: RuntimeException) {
        return bitmap
    }
    if (oriented !== bitmap) bitmap.recycle()
    return oriented
}

/** One small frame from a local video file, near its start. */
private fun extractBackdropFrame(file: java.io.File): android.graphics.Bitmap? =
    FileLeases.hold(file) {
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever
                .extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            val timeUs = minOf(1_000_000L, durationMs * 500L)
            val width = retriever
                .extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?: 0
            val height = retriever
                .extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?: 0
            val scaled = if (width > 0 && height > 0 && maxOf(width, height) > BACKDROP_MAX_PX) {
                val scale = BACKDROP_MAX_PX.toFloat() / maxOf(width, height)
                runCatching {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        (width * scale).toInt().coerceAtLeast(1),
                        (height * scale).toInt().coerceAtLeast(1),
                    )
                }.getOrNull()
            } else {
                null
            }
            val frame = scaled
                ?: runCatching {
                    retriever.getFrameAtTime(
                        timeUs,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    )
                }.getOrNull()
                ?: runCatching {
                    retriever.getFrameAtTime(
                        0L,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    )
                }.getOrNull()
            frame?.let(::limitBackdropBitmap)
        } catch (_: RuntimeException) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

/** Scales [bitmap] down to the backdrop size, recycling the original. */
private fun limitBackdropBitmap(bitmap: android.graphics.Bitmap): android.graphics.Bitmap {
    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest <= BACKDROP_MAX_PX) return bitmap
    val scale = BACKDROP_MAX_PX.toFloat() / longest
    val scaled = android.graphics.Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true,
    )
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
}

private fun isNearBlack(bitmap: android.graphics.Bitmap): Boolean {
    val steps = 8
    for (y in 0 until steps) {
        for (x in 0 until steps) {
            val pixel = bitmap.getPixel(
                (bitmap.width * (x + 0.5f) / steps).toInt().coerceIn(0, bitmap.width - 1),
                (bitmap.height * (y + 0.5f) / steps).toInt().coerceIn(0, bitmap.height - 1),
            )
            if (android.graphics.Color.red(pixel) > 16 ||
                android.graphics.Color.green(pixel) > 16 ||
                android.graphics.Color.blue(pixel) > 16
            ) {
                return false
            }
        }
    }
    return true
}
