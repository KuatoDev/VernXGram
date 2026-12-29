package id.vern.zetagram.feature.chats.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.groupcall.GroupCallEngine
import id.vern.zetagram.core.groupcall.GroupCallMediaState
import id.vern.zetagram.core.groupcall.GroupCallParticipantSource
import id.vern.zetagram.core.groupcall.GroupCallSession
import id.vern.zetagram.core.groupcall.GroupCallSignaling
import id.vern.zetagram.core.groupcall.GroupCallVideoView
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Story
import id.vern.zetagram.core.models.StoryPrivacy
import id.vern.zetagram.feature.chats.R
import id.vern.zetagram.feature.chats.live.RtmpBroadcastPhase
import id.vern.zetagram.feature.chats.live.RtmpBroadcaster
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.core.ui.components.AppDialog

/** Signaling for one live story call over the MTProto bridge. */
internal class LiveCallSignaling(
    private val client: MtprotoClient,
    private val callId: Long,
    private val accessHash: Long,
    private val onParticipants: (Int) -> Unit = {},
    private val onSelfParticipant: (PeerId) -> Unit = {},
) : GroupCallSignaling {
    override suspend fun join(
        paramsJson: String,
        muted: Boolean,
        videoStopped: Boolean,
    ): String = when (
        val result = client.joinGroupCall(
            callId = callId,
            callAccessHash = accessHash,
            joinAsId = PeerId(0),
            muted = muted,
            videoStopped = videoStopped,
            paramsJson = paramsJson,
        )
    ) {
        is Outcome.Ok -> result.value.paramsJson
        is Outcome.Err -> throw IllegalStateException(result.message)
    }

    override suspend fun participants(): List<GroupCallParticipantSource> =
        when (val result = client.getGroupCall(callId, accessHash, 100)) {
            is Outcome.Ok -> {
                onParticipants(result.value.participantsCount)
                result.value.participants.firstOrNull { it.isSelf }
                    ?.let { onSelfParticipant(it.peerId) }
                result.value.participants
                    .filter { !it.isSelf && !it.left }
                    .map {
                        GroupCallParticipantSource(
                            audioSource = it.source,
                            videoSources = it.videoSources,
                        )
                    }
            }
            is Outcome.Err -> throw IllegalStateException(result.message)
        }

    override suspend fun leave(source: Int) {
        when (val result = client.leaveGroupCall(callId, accessHash, source)) {
            is Outcome.Ok -> Unit
            is Outcome.Err -> throw IllegalStateException(result.message)
        }
    }
}

/**
 * Full-screen live broadcast. With [rtmp] the camera/mic stream goes to
 * the Telegram RTMP ingest; without it the camera joins the live story
 * group call directly. The story is created on the server first
 * (`stories.startLive`); ending discards the call so the live ends for
 * everyone, and a failed start deletes the just-created story instead
 * of leaving a dead live behind.
 */
@Composable
internal fun LiveBroadcastDialog(
    client: MtprotoClient,
    caption: String,
    privacy: StoryPrivacy,
    selectedPeerIds: List<PeerId>,
    rtmp: Boolean,
    messagesEnabled: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val broadcaster = remember { RtmpBroadcaster(context) }
    val broadcastState by broadcaster.state.collectAsState()
    val engine = remember { GroupCallEngine(context) }
    var session by remember { mutableStateOf<GroupCallSession?>(null) }
    val engineState by engine.state.collectAsState()
    var story by remember { mutableStateOf<Story?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var starting by remember { mutableStateOf(false) }
    var ending by remember { mutableStateOf(false) }
    var viewers by remember { mutableIntStateOf(0) }
    var selfPeerId by remember { mutableStateOf<PeerId?>(null) }
    var pendingMuted by remember { mutableStateOf<Boolean?>(null) }
    var pendingMutedGeneration by remember { mutableIntStateOf(0) }
    var joined by remember { mutableStateOf(false) }
    val muteMutex = remember { Mutex() }
    val permissionDeniedText = stringResource(R.string.stories_live_permission_denied)

    fun hasPermissions(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun flushPendingMute() {
        val currentStory = story ?: return
        if (currentStory.liveCallId == 0L || !joined) return
        scope.launch {
            muteMutex.withLock {
                while (joined && pendingMuted != null &&
                    story?.liveCallId == currentStory.liveCallId
                ) {
                    val targetMuted = pendingMuted ?: break
                    val generation = pendingMutedGeneration
                    var selfResolved = false
                    try {
                        var self = selfPeerId
                        if (self == null) {
                            when (
                                val result = client.getGroupCall(
                                    currentStory.liveCallId,
                                    currentStory.liveCallAccessHash,
                                    100,
                                )
                            ) {
                                is Outcome.Ok -> {
                                    self = result.value.participants
                                        .firstOrNull { it.isSelf }?.peerId
                                    if (self != null) selfPeerId = self
                                }
                                is Outcome.Err -> throw IllegalStateException(
                                    result.message,
                                )
                            }
                        }
                        if (self == null) {
                            error = "Mute state was not " +
                                "updated for viewers: " +
                                "own participant not found"
                            return@withLock
                        }
                        selfResolved = true
                        if (!joined ||
                            story?.liveCallId != currentStory.liveCallId
                        ) {
                            return@withLock
                        }
                        when (
                            val result = client.editGroupCallParticipant(
                                callId = currentStory.liveCallId,
                                callAccessHash =
                                    currentStory.liveCallAccessHash,
                                peerId = self,
                                muted = targetMuted,
                                raiseHand = null,
                                volume = null,
                                videoStopped = null,
                            )
                        ) {
                            is Outcome.Ok -> error = null
                            is Outcome.Err -> throw IllegalStateException(
                                result.message,
                            )
                        }
                        if (pendingMuted == targetMuted &&
                            pendingMutedGeneration == generation
                        ) {
                            pendingMuted = null
                        }
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (failure: Exception) {
                        error = "Mute state was not " +
                            "updated for viewers: " +
                            (failure.message ?: "unknown error")
                        if (!selfResolved) return@withLock
                        if (pendingMuted == targetMuted &&
                            pendingMutedGeneration == generation
                        ) {
                            pendingMuted = null
                        }
                    }
                }
            }
        }
    }

    fun start() {
        if (starting) return
        starting = true
        error = null
        scope.launch {
            try {
                if (rtmp) {
                    val ingest = when (val result = client.getLiveStoryRtmpUrl(PeerId(0))) {
                        is Outcome.Ok -> result.value
                        is Outcome.Err -> throw IllegalStateException(result.message)
                    }
                    val created = when (
                        val result = client.startLiveStory(
                            peerId = PeerId(0),
                            caption = caption,
                            privacy = privacy,
                            selectedPeerIds = selectedPeerIds,
                            rtmpStream = true,
                            messagesEnabled = messagesEnabled,
                        )
                    ) {
                        is Outcome.Ok -> result.value
                        is Outcome.Err -> throw IllegalStateException(result.message)
                    }
                    story = created
                    broadcaster.start(ingest.url, ingest.key)
                } else {
                    val created = when (
                        val result = client.startLiveStory(
                            peerId = PeerId(0),
                            caption = caption,
                            privacy = privacy,
                            selectedPeerIds = selectedPeerIds,
                            rtmpStream = false,
                            messagesEnabled = messagesEnabled,
                        )
                    ) {
                        is Outcome.Ok -> result.value
                        is Outcome.Err -> throw IllegalStateException(result.message)
                    }
                    story = created
                    if (created.liveCallId == 0L) {
                        throw IllegalStateException(
                            "stories.startLive returned no live call",
                        )
                    }
                    val mediaSession = GroupCallSession(
                        engine,
                        LiveCallSignaling(
                            client = client,
                            callId = created.liveCallId,
                            accessHash = created.liveCallAccessHash,
                            onParticipants = { count -> viewers = count },
                            onSelfParticipant = { selfPeerId = it },
                        ),
                    )
                    session = mediaSession
                    val joinMuted = pendingMuted ?: false
                    mediaSession.join(video = true, muted = joinMuted)
                    joined = true
                    // A toggle made while the join was still preparing
                    // ran before the tracks existed, so prepareJoin
                    // overwrote the engine with joinMuted. Re-apply the
                    // latest pending state before it is cleared/flushed.
                    pendingMuted?.let { engine.setMuted(it) }
                    if (pendingMuted == joinMuted) {
                        pendingMuted = null
                    } else {
                        flushPendingMute()
                    }
                }
            } catch (failure: Exception) {
                error = failure.message ?: "live start failed"
                story?.let { created ->
                    client.deleteStories(PeerId(0), listOf(created.storyId))
                    story = null
                }
                session?.leave()
                session = null
                joined = false
                pendingMuted = null
            }
            starting = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.all { it }) {
            start()
        } else {
            error = permissionDeniedText
        }
    }

    LaunchedEffect(Unit) {
        if (hasPermissions()) {
            start()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.RECORD_AUDIO,
                ),
            )
        }
    }

    // A failed RTMP ingest after the story was created must not leave a
    // dead live story on the profile.
    LaunchedEffect(broadcastState.phase) {
        if (broadcastState.phase == RtmpBroadcastPhase.Failed) {
            error = broadcastState.message
            story?.let { created ->
                client.deleteStories(PeerId(0), listOf(created.storyId))
                story = null
            }
        }
    }

    LaunchedEffect(session) {
        val active = session ?: return@LaunchedEffect
        while (true) {
            delay(5_000)
            runCatching { active.refreshParticipants() }
        }
    }

    LaunchedEffect(selfPeerId) {
        if (selfPeerId != null) flushPendingMute()
    }

    fun end() {
        if (ending) return
        ending = true
        pendingMuted = null
        joined = false
        val created = story
        story = null
        scope.launch {
            broadcaster.stop()
            session?.leave()
            session = null
            if (created != null && created.liveCallId != 0L) {
                client.discardGroupCall(
                    created.liveCallId,
                    created.liveCallAccessHash,
                )
            }
            onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            broadcaster.stop()
            val active = session
            if (active != null) {
                scope.launch { active.leave() }
            }
        }
    }

    val live = if (rtmp) {
        broadcastState.phase == RtmpBroadcastPhase.Live
    } else {
        engineState.mediaState == GroupCallMediaState.Connected
    }
    val connecting = starting ||
        (rtmp && broadcastState.phase == RtmpBroadcastPhase.Connecting) ||
        (!rtmp && engineState.mediaState == GroupCallMediaState.Connecting)

    AppDialog(
        onDismissRequest = { end() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (rtmp) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) {
                                    broadcaster.setPreviewSurface(holder.surface)
                                }

                                override fun surfaceChanged(
                                    holder: SurfaceHolder,
                                    format: Int,
                                    width: Int,
                                    height: Int,
                                ) = Unit

                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                    broadcaster.setPreviewSurface(null)
                                }
                            })
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                GroupCallVideoView(
                    attach = { engine.attachLocalRenderer(it) },
                    detach = { engine.attachLocalRenderer(null) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (live) {
                        Text(
                            text = stringResource(R.string.stories_live_badge),
                            color = MaterialTheme.colorScheme.onError,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                        Spacer(Modifier.padding(horizontal = 6.dp))
                    }
                    Text(
                        text = when {
                            live && rtmp -> stringResource(
                                R.string.stories_live_streaming_kbps,
                                (broadcastState.bytesSent / 1024).toInt(),
                            )
                            live -> stringResource(
                                R.string.stories_live_viewers,
                                viewers,
                            )
                            connecting -> stringResource(
                                R.string.stories_live_connecting,
                            )
                            else -> stringResource(R.string.stories_live)
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (connecting && !live) {
                    Spacer(Modifier.height(16.dp))
                    CircularProgressIndicator(color = Color.White)
                }
                error?.let { message ->
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            if (rtmp) {
                                broadcaster.setMuted(!broadcastState.muted)
                            } else {
                                val nextMuted = !engineState.muted
                                engine.setMuted(nextMuted)
                                pendingMuted = nextMuted
                                pendingMutedGeneration += 1
                                flushPendingMute()
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            stringResource(
                                if (broadcastState.muted || engineState.muted) {
                                    R.string.stories_live_unmute
                                } else {
                                    R.string.stories_live_mute
                                },
                            ),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (rtmp) broadcaster.switchCamera()
                            else engine.switchCamera()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.stories_live_switch_camera))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { end() },
                    enabled = !ending,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.stories_live_end))
                }
            }
        }
    }
}

/**
 * Watches one live story by joining its group call muted; remote video
 * renders full-bleed, audio plays through the call audio path. Leaving
 * the story leaves the call.
 */
@Composable
internal fun LiveWatchView(
    client: MtprotoClient,
    story: Story,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember(story.storyId) { GroupCallEngine(context) }
    var session by remember(story.storyId) { mutableStateOf<GroupCallSession?>(null) }
    val engineState by engine.state.collectAsState()
    var error by remember(story.storyId) { mutableStateOf<String?>(null) }
    var joining by remember(story.storyId) { mutableStateOf(false) }
    var viewers by remember(story.storyId) { mutableIntStateOf(0) }
    var retry by remember(story.storyId) { mutableIntStateOf(0) }

    LaunchedEffect(story.storyId, retry) {
        if (story.liveCallId == 0L) {
            error = "live story carries no call reference"
            return@LaunchedEffect
        }
        joining = true
        error = null
        val mediaSession = GroupCallSession(
            engine,
            LiveCallSignaling(
                client = client,
                callId = story.liveCallId,
                accessHash = story.liveCallAccessHash,
                onParticipants = { count -> viewers = count },
            ),
        )
        session = mediaSession
        try {
            mediaSession.join(video = false, muted = true)
        } catch (failure: Exception) {
            error = failure.message ?: "joining the live failed"
            mediaSession.leave()
            session = null
        }
        joining = false
    }

    LaunchedEffect(session) {
        val active = session ?: return@LaunchedEffect
        while (true) {
            delay(5_000)
            runCatching { active.refreshParticipants() }
        }
    }

    DisposableEffect(story.storyId) {
        onDispose {
            val active = session
            if (active != null) {
                scope.launch { active.leave() }
            }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        GroupCallVideoView(
            attach = { engine.attachRemoteRenderer(it) },
            detach = { engine.attachRemoteRenderer(null) },
            modifier = Modifier.fillMaxSize(),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.stories_live_badge),
                color = MaterialTheme.colorScheme.onError,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
            Spacer(Modifier.height(8.dp))
            when {
                error != null -> {
                    Text(
                        text = error!!,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { retry += 1 },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color.White,
                        ),
                    ) {
                        Text(stringResource(R.string.stories_retry))
                    }
                }
                joining ||
                    engineState.mediaState == GroupCallMediaState.Connecting -> {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.stories_live_connecting),
                        color = Color.White,
                    )
                }
                else -> Text(
                    text = stringResource(R.string.stories_live_viewers, viewers),
                    color = Color.White,
                )
            }
        }
    }
}
