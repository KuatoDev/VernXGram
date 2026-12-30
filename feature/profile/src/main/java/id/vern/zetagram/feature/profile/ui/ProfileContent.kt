package id.vern.zetagram.feature.profile.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import id.vern.zetagram.core.ui.components.AppScaffold
import id.vern.zetagram.core.ui.components.AppTopBarScrollLayout
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.components.AppStatusBanner
import id.vern.zetagram.core.ui.components.AppSyncStatus
import id.vern.zetagram.core.ui.components.MediaPreviewViewer
import id.vern.zetagram.core.ui.components.ProfileSkeleton
import id.vern.zetagram.core.ui.loading.MonogramRefreshBox
import id.vern.zetagram.core.ui.rememberCacheGeneration
import id.vern.zetagram.feature.profile.ProfileComponent
import id.vern.zetagram.feature.profile.ProfilePanel
import id.vern.zetagram.feature.profile.R
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.network.http.MediaRepository
import id.vern.zetagram.network.http.peerPhotoSmallCacheKey
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.AppAnimatedVisibility

private val ProfileAtTopTolerance = 12
private const val ProfileAvatarPullRefreshGraceMillis = 700L

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProfileContent(
    component: ProfileComponent,
    modifier: Modifier = Modifier,
) {
    val rawState by component.state.collectAsStateWithLifecycle()
    val chatLock by ChatLock.state.collectAsStateWithLifecycle()
    // Locked chats stay unnamed in the common-chats panel while the vault
    // is closed, even on a profile that is itself allowed to open.
    val state = remember(rawState, chatLock.lockedIds, chatLock.sessionUnlocked) {
        if (chatLock.sessionUnlocked || chatLock.lockedIds.isEmpty()) {
            rawState
        } else {
            val visible = rawState.commonChats.filter { it.id.value !in chatLock.lockedIds }
            val hidden = rawState.commonChats.size - visible.size
            rawState.copy(
                commonChats = visible,
                commonChatsCount =
                    (rawState.commonChatsCount - hidden).coerceAtLeast(visible.size),
            )
        }
    }
    val profile = state.profile
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    var showAvatar by rememberSaveable { mutableStateOf(false) }
    var showEdit by rememberSaveable { mutableStateOf(false) }
    var managementDialog by remember { mutableStateOf<ManagementDialog?>(null) }
    LaunchedEffect(state.editSavedCount) {
        if (state.editSavedCount > 0) showEdit = false
    }
    var selectedMedia by remember { mutableStateOf<Message?>(null) }
    var avatarAttempt by remember(profile?.id?.value) { mutableIntStateOf(0) }
    val avatarCacheKey = profile?.avatarCacheKey?.let { cacheKey ->
        peerAvatarCacheKey(profile.id, cacheKey)
    }
    val avatarCacheGeneration = rememberCacheGeneration(
        remember(component.mediaRepository, avatarCacheKey) {
            avatarCacheKey?.let { component.mediaRepository?.cacheGeneration(it) }
        },
    )
    val avatar = rememberProfileAvatar(
        repository = component.mediaRepository,
        peer = profile?.id,
        cacheKey = profile?.avatarCacheKey,
        cacheGeneration = avatarCacheGeneration,
        attempt = avatarAttempt,
    )
    val avatarFile = (avatar as? ProfileAvatar.Ready)?.file

    var pullRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(pullRefreshing) {
        if (!pullRefreshing) return@LaunchedEffect
        val started = withTimeoutOrNull(ProfileAvatarPullRefreshGraceMillis) {
            snapshotFlow { component.state.value.loading }.first { it }
        } != null
        if (started) snapshotFlow { component.state.value.loading }.first { !it }
        pullRefreshing = false
    }

    val listState = rememberLazyListState()
    val atTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= ProfileAtTopTolerance
        }
    }

    AppScaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            ProfileTopBar(
                atTop = atTop,
                title = profile?.title,
                onBack = component::onBack,
                // 1:1 calls only: a real user peer, never a bot, group,
                // channel, or the own profile.
                showCallActions = profile != null && profile.id.value > 0 &&
                    !profile.isSelf && !profile.isBot &&
                    profile.kind !in setOf("chat", "group", "channel"),
                onVoiceCall = { component.onStartCall(video = false) },
                onVideoCall = { component.onStartCall(video = true) },
                showEditAction = profile?.isSelf == true,
                onEdit = {
                    component.onClearEditError()
                    showEdit = true
                },
            )
        },
    ) { inner ->
        // The profile list fills the screen and scrolls behind the
        // frosted top bar; the banner rows stay pinned in the header,
        // whose measured height plus the list's own 8.dp is its top
        // content padding, so the resting layout is unchanged.
        AppTopBarScrollLayout(
            modifier = Modifier.fillMaxSize(),
            header = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = inner.calculateTopPadding()),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        AppStatusBanner(
                            sync = AppSyncStatus.Hidden,
                            error = state.error,
                            onRetry = component::onRefresh,
                        )
                        // Invite errors surface here when the invites panel itself is not
                        // shown (for example the rights check failed); the panel header
                        // shows them otherwise.
                        state.inviteError?.takeIf { state.selectedPanel != ProfilePanel.Invites }
                            ?.let { error ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = error,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = component::onClearInviteError) {
                                        Text(stringResource(R.string.profile_edit_cancel))
                                    }
                                }
                            }
                    }
                }
            },
        ) { headerHeight ->
            MonogramRefreshBox(
                isRefreshing = pullRefreshing,
                onRefresh = {
                    pullRefreshing = true
                    component.onRefresh()
                },
                modifier = Modifier.fillMaxSize(),
                indicatorTopPadding = headerHeight,
            ) {
                val animations = animationsEnabled()
                AppAnimatedContent(
                    targetState = profile != null,
                    transitionSpec = {
                        if (animations) {
                            fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                        } else {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        }
                    },
                    label = "profileContentTransition",
                ) { hasProfile ->
                    if (hasProfile && profile != null) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().verticalFadingEdges(listState, topInset = headerHeight),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = headerHeight + 8.dp,
                                bottom = 24.dp,
                            ),
                        ) {
                            item(key = "header") {
                                ProfileHeader(
                                    profile = profile,
                                    avatarFile = avatarFile,
                                    avatarState = avatar,
                                    avatarGeneration = avatarAttempt,
                                    avatarCollapsed = !atTop,
                                    mediaRepository = component.mediaRepository,
                                    onOpenAvatar = { showAvatar = true },
                                    onRetryAvatar = { avatarAttempt++ },
                                    onMessage = component::onMessage,
                                    onCopyUsername = profile.username?.takeIf { it.isNotBlank() }
                                        ?.let { handle ->
                                            {
                                                scope.launch {
                                                    clipboard.setClipEntry(
                                                        ClipEntry(
                                                            android.content.ClipData.newPlainText(
                                                                "text", "@$handle"
                                                            )
                                                        ),
                                                    )
                                                }
                                            }
                                        },
                                    snackbar = snackbar,
                                    clipboard = clipboard,
                                    scope = scope,
                                    modifier = if (animationsEnabled()) Modifier.animateItem() else Modifier,
                                )
                            }
                            item(key = "management") {
                                Box(modifier = if (animationsEnabled()) Modifier.animateItem() else Modifier) {
                                    ProfileManagementSection(
                                        state = state,
                                        component = component,
                                        onOpenDialog = { managementDialog = it },
                                    )
                                }
                            }
                            item(key = "group-manage") {
                                Box(modifier = if (animationsEnabled()) Modifier.animateItem() else Modifier) {
                                    ProfileGroupManageSection(
                                        state = state,
                                        component = component,
                                    )
                                }
                            }
                            item(key = "user-actions") {
                                ProfileUserActions(
                                    profile = profile,
                                    state = state,
                                    onBlock = component::onBlockUser,
                                    onUnblock = component::onUnblockUser,
                                    onAddContact = component::onAddContact,
                                    onStartSecretChat = component::onSecretChat,
                                    onClearError = component::onClearActionError,
                                    modifier = Modifier
                                        .then(if (animationsEnabled()) Modifier.animateItem() else Modifier)
                                        .padding(vertical = 8.dp),
                                )
                            }
                            item(key = "music-albums") {
                                ProfileMusicAlbumsSection(
                                    client = component.manageClient,
                                    peerId = profile.id,
                                    isSelf = profile.isSelf,
                                    modifier = Modifier.then(
                                        if (animationsEnabled()) {
                                            Modifier.animateItem()
                                        } else {
                                            Modifier
                                        },
                                    ),
                                )
                            }
                            item(key = "panels") {
                                Box(modifier = if (animationsEnabled()) Modifier.animateItem() else Modifier) {
                                    ProfilePanelStrip(
                                        state = state,
                                        onSelect = component::onSelectPanel,
                                    )
                                }
                            }
                            profilePanelContent(
                                state = state,
                                component = component,
                                onOpenMedia = { selectedMedia = it },
                                onMemberMenu = { member ->
                                    component.onClearManagementError()
                                    managementDialog = ManagementDialog.MemberMenu(member)
                                },
                            )
                        }
                    } else if (state.loading) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = headerHeight),
                        ) {
                            ProfileSkeleton()
                        }
                    }
                }
            }
        }
    }
    ProfileManagementDialogs(
        state = state,
        component = component,
        dialog = managementDialog,
        onDialogChange = { managementDialog = it },
    )
    // Edit profile is a full screen over the own profile, the way Telegram
    // navigates to it, not a dialog. Back closes the screen first, and the
    // predictive gesture drags it with the finger: progress moves and
    // fades the edit screen, cancel springs it back, commit closes it.
    val editBackProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    PredictiveBackHandler(enabled = showEdit && !state.editSaving) { events ->
        try {
            events.collect { event ->
                editBackProgress.snapTo(event.progress.coerceIn(0f, 1f))
            }
            showEdit = false
            editBackProgress.snapTo(0f)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            // The gesture coroutine is already cancelled here, so an
            // animateTo in it would throw before moving and leave the
            // edit screen shifted and faded. Settle in the composition
            // scope instead, the InstantView pattern.
            scope.launch {
                editBackProgress.animateTo(
                    0f,
                    spring(dampingRatio = 0.85f, stiffness = 380f),
                )
            }
            throw cancelled
        }
    }
    val editAnimations = animationsEnabled()
    AppAnimatedVisibility(
        visible = showEdit && profile != null && profile.isSelf,
        enter = if (editAnimations) {
            slideInVertically(
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
                initialOffsetY = { it / 6 },
            ) + fadeIn(tween(220))
        } else {
            fadeIn(tween(0))
        },
        exit = if (editAnimations) {
            slideOutVertically(
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
                targetOffsetY = { it / 6 },
            ) + fadeOut(tween(180))
        } else {
            fadeOut(tween(0))
        },
    ) {
        if (profile != null) {
            val extrasState by component.extrasState.collectAsStateWithLifecycle()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val progress = editBackProgress.value
                        translationY = progress * size.height / 6f
                        alpha = 1f - progress * 0.5f
                    },
            ) {
            ProfileEditScreen(
                profile = profile,
                avatarFile = avatarFile,
                saving = state.editSaving,
                error = state.editError,
                onClearError = component::onClearEditError,
                onDismiss = { showEdit = false },
                onSave = component::onSaveSelfProfile,
                extrasState = extrasState,
                mediaRepository = component.mediaRepository,
                onExtrasIntent = component::onProfileExtras,
            )
            }
        }
    }
    if (showAvatar) {
        MediaPreviewViewer(
            file = avatarFile,
            stateKey = "avatar:${profile?.id?.value}:${avatarFile?.absolutePath}",
            fallbackTitle = profile?.title.orEmpty(),
            contentDescription = stringResource(R.string.profile_open_photo),
            loop = true,
            onDismiss = { showAvatar = false },
        )
    }
    selectedMedia?.let { message ->
        ProfileMediaViewer(
            message = message,
            repository = component.mediaRepository,
            onDismiss = { selectedMedia = null },
        )
    }
}

internal sealed interface ProfileAvatar {
    data object Idle : ProfileAvatar

    data object Loading : ProfileAvatar

    data class Ready(
        val file: java.io.File,
    ) : ProfileAvatar

    data object Failed : ProfileAvatar
}

@Composable
private fun rememberProfileAvatar(
    repository: MediaRepository?,
    peer: PeerId?,
    cacheKey: String?,
    cacheGeneration: Long,
    attempt: Int,
): ProfileAvatar {
    if (peer == null || cacheKey == null) return ProfileAvatar.Idle
    var state by remember(repository, peer, cacheKey, attempt) {
        mutableStateOf<ProfileAvatar>(
            ProfileAvatar.Loading
        )
    }
    LaunchedEffect(peer, cacheKey, attempt, cacheGeneration, repository) {
        val repo = repository ?: return@LaunchedEffect
        val key = peerAvatarCacheKey(peer, cacheKey)
        val smallKey = peerPhotoSmallCacheKey(key)

        suspend fun showCachedFull(): Boolean {
            val full = withContext(Dispatchers.IO) { repo.cachedFile(key) } ?: return false
            state = ProfileAvatar.Ready(full)
            return true
        }
        if (showCachedFull()) return@LaunchedEffect
        repeat(3) { attempt ->
            if (showCachedFull()) return@LaunchedEffect
            withContext(Dispatchers.IO) { repo.cachedFile(smallKey) }?.let { state = ProfileAvatar.Ready(it) } ?: run {
                state = ProfileAvatar.Loading
            }
            when (repo.ensureLocalAvatar(
                peer, key, MediaPriority.USER, allowStaleFallback = false
            )) {
                is Outcome.Ok -> {
                    if (showCachedFull()) return@LaunchedEffect
                    withContext(Dispatchers.IO) { repo.cachedFile(smallKey) }?.let {
                        state = ProfileAvatar.Ready(it)
                        return@LaunchedEffect
                    }
                    if (attempt == 2) {
                        state = ProfileAvatar.Failed
                    } else {
                        delay(400L * (attempt + 1))
                    }
                }

                is Outcome.Err -> {
                    if (showCachedFull() || state is ProfileAvatar.Ready) return@LaunchedEffect
                    if (attempt == 2) {
                        state = ProfileAvatar.Failed
                    } else {
                        delay(400L * (attempt + 1))
                    }
                }
            }
        }
    }
    return state
}
