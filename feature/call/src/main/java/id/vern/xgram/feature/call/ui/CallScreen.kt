package id.vern.xgram.feature.call.ui

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.ScreenShare
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.StopScreenShare
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.xgram.core.ui.components.AppAlertDialog
import id.vern.xgram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import id.vern.xgram.core.common.Outcome
import id.vern.xgram.core.groupcall.GroupCallVideoView
import id.vern.xgram.core.models.SearchPeer
import id.vern.xgram.core.ui.components.PeerAvatar
import id.vern.xgram.feature.call.AudioRoute
import id.vern.xgram.feature.call.CallComponent
import id.vern.xgram.feature.call.CallControlError
import id.vern.xgram.feature.call.CallRatingState
import id.vern.xgram.feature.call.CallState
import id.vern.xgram.feature.call.R
import id.vern.xgram.feature.call.SignalingMessage
import id.vern.xgram.feature.call.isLive
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import id.vern.xgram.core.ui.menu.AppDropdownMenu

private enum class PendingPermissionAction { StartOutgoing, Accept, EnableVideo, BluetoothRoute }

@Composable
fun CallScreen(component: CallComponent, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by component.state.collectAsStateWithLifecycle()
    val engine by component.engineState.collectAsStateWithLifecycle()
    val rating by component.ratingState.collectAsStateWithLifecycle()
    val discardInFlight by component.discardInFlight.collectAsStateWithLifecycle()
    val discardError by component.discardError.collectAsStateWithLifecycle()
    val remoteScreencastTrack by component.remoteScreencastTrack
        .collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val peer by component.peerInfo.collectAsStateWithLifecycle()
    val conference by component.session.conference.state
        .collectAsStateWithLifecycle()
    val conferenceEngine by component.session.conference.engine.state
        .collectAsStateWithLifecycle()
    var pickerOpen by remember { mutableStateOf(false) }
    var contacts by remember { mutableStateOf<List<SearchPeer>>(emptyList()) }
    var contactsError by remember { mutableStateOf<String?>(null) }
    var contactsLoading by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<PendingPermissionAction?>(null) }
    var deniedAction by remember { mutableStateOf<PendingPermissionAction?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }

    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED

    fun runAction(action: PendingPermissionAction) {
        permissionDenied = false
        deniedAction = null
        when (action) {
            PendingPermissionAction.StartOutgoing -> component.startOutgoing()
            PendingPermissionAction.Accept -> component.accept()
            PendingPermissionAction.EnableVideo -> component.setVideoEnabled(true)
            PendingPermissionAction.BluetoothRoute ->
                component.setAudioRoute(AudioRoute.BLUETOOTH)
        }
        component.session.ensureService()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val action = pendingAction
        pendingAction = null
        if (action == null) return@rememberLauncherForActivityResult
        val micGranted = grants[Manifest.permission.RECORD_AUDIO]
            ?: hasPermission(Manifest.permission.RECORD_AUDIO)
        val cameraNeeded = when (action) {
            PendingPermissionAction.EnableVideo -> true
            PendingPermissionAction.StartOutgoing -> component.video
            PendingPermissionAction.Accept ->
                (state as? CallState.Incoming)?.video == true

            PendingPermissionAction.BluetoothRoute -> false
        }
        val cameraGranted = grants[Manifest.permission.CAMERA]
            ?: hasPermission(Manifest.permission.CAMERA)
        val bluetoothGranted = action != PendingPermissionAction.BluetoothRoute ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            grants[Manifest.permission.BLUETOOTH_CONNECT] == true ||
            hasPermission(Manifest.permission.BLUETOOTH_CONNECT)
        // A video call without the camera grant would fail in the media
        // engine, so it is required up front instead of degrading silently.
        if (micGranted && (!cameraNeeded || cameraGranted) && bluetoothGranted) {
            runAction(action)
        } else {
            permissionDenied = true
            deniedAction = action
        }
    }

    fun requestThen(action: PendingPermissionAction, video: Boolean) {
        val needed = buildList {
            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (video && !hasPermission(Manifest.permission.CAMERA)) {
                add(Manifest.permission.CAMERA)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)
            ) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        if (needed.isEmpty()) {
            runAction(action)
        } else {
            pendingAction = action
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(Unit) {
        component.session.ensureService()
        if (component.consumeOutgoingStart()) {
            requestThen(PendingPermissionAction.StartOutgoing, component.video)
        }
    }
    // Screen-share grant: the mediaProjection foreground service must be
    // running before capture starts, so upgrade it first and only then
    // hand the grant to the engine.
    val screenShareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            scope.launch {
                // Capture starts only after the service proves it is
                // foreground with the mediaProjection type claimed.
                if (component.session.ensureScreenShareService()) {
                    component.startScreenShare(data)
                } else {
                    component.controller.engine.reportControlError(
                        CallControlError.ScreenShare,
                    )
                }
            }
        }
    }
    fun requestScreenShare() {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        val intent = manager?.createScreenCaptureIntent() ?: return
        screenShareLauncher.launch(intent)
    }

    // Auto-close only once no rating prompt is pending and no discard
    // RPC is still in flight: its result may carry need_rating, and the
    // prompt must not be lost to the 1.8s close.
    LaunchedEffect(state, rating, discardInFlight, conference.active, conference.connecting) {
        if ((state is CallState.Ended || state is CallState.Failed) &&
            rating is CallRatingState.Idle && discardInFlight == 0 &&
            !conference.active && !conference.connecting
        ) {
            delay(1800)
            component.close()
        }
    }

    val title = peer.title ?: stringResource(R.string.call_unknown_peer)
    val active = state as? CallState.Active
    // The track itself is proof of a screencast; MediaState can lag or
    // be lost, so the renderer never depends on it alone.
    val showRemoteScreencast = active != null &&
        (engine.remoteScreencastState == SignalingMessage.VideoState.ACTIVE ||
            remoteScreencastTrack != null)
    val showRemoteVideo = !showRemoteScreencast &&
        active != null && engine.remoteVideoState == SignalingMessage.VideoState.ACTIVE
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        if (showRemoteScreencast) {
            VideoRenderer(
                attach = { component.controller.engine.attachScreencastRenderer(it) },
                detach = { component.controller.engine.attachScreencastRenderer(null) },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (showRemoteVideo) {
            VideoRenderer(
                attach = { component.controller.engine.attachRemoteRenderer(it) },
                detach = { component.controller.engine.attachRemoteRenderer(null) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!showRemoteVideo && !showRemoteScreencast) {
                Spacer(Modifier.height(48.dp))
                PeerAvatar(title = title, size = 112.dp, imageFile = peer.avatarFile)
                Spacer(Modifier.height(20.dp))
            } else {
                Spacer(Modifier.weight(1f))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            CallStatusText(state)
            val emoji = active?.emojiFingerprint
                ?: (state as? CallState.Connecting)?.emojiFingerprint.orEmpty()
            if (emoji.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = emoji.joinToString(" "),
                    style = MaterialTheme.typography.headlineLarge,
                )
                Text(
                    text = stringResource(R.string.call_emoji_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (engine.remoteMuted && active != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.call_remote_muted),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (permissionDenied) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.call_permission_denied),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Retry re-asks; a denied outgoing call is never a
                    // dead end with only a settings detour.
                    deniedAction?.let { action ->
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val video = when (action) {
                                    PendingPermissionAction.EnableVideo -> true
                                    PendingPermissionAction.StartOutgoing -> component.video
                                    PendingPermissionAction.Accept ->
                                        (state as? CallState.Incoming)?.video == true

                                    PendingPermissionAction.BluetoothRoute -> false
                                }
                                requestThen(action, video)
                            },
                        ) {
                            Text(stringResource(R.string.call_retry))
                        }
                    }
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            runCatching { context.startActivity(intent) }
                        },
                    ) {
                        Text(stringResource(R.string.call_open_settings))
                    }
                    if (state is CallState.Idle || state is CallState.Ended ||
                        state is CallState.Failed
                    ) {
                        OutlinedButton(
                            onClick = component::close,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.call_close))
                        }
                    }
                }
            }
            if (discardError != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.call_discard_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            engine.controlError?.let { error ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(
                        when (error) {
                            CallControlError.CameraSwitch ->
                                R.string.call_camera_switch_failed

                            CallControlError.ScreenShare ->
                                R.string.call_screen_share_failed

                            CallControlError.AudioRoute ->
                                R.string.call_audio_route_unavailable
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            if (state is CallState.Incoming && Build.VERSION.SDK_INT >= 34) {
                val manager = remember(context) {
                    context.getSystemService(NotificationManager::class.java)
                }
                if (manager?.canUseFullScreenIntent() == false) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            runCatching { context.startActivity(intent) }
                        },
                    ) {
                        Text(stringResource(R.string.call_full_screen_permission))
                    }
                }
            }
            if (conference.active || conference.connecting) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(
                        if (conference.connecting) {
                            R.string.call_conference_connecting
                        } else {
                            R.string.call_conference_title
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                conference.error?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
                if (conference.active) {
                    Spacer(Modifier.height(12.dp))
                    GroupCallVideoView(
                        attach = {
                            component.session.conference.engine
                                .attachRemoteRenderer(it)
                        },
                        detach = {
                            component.session.conference.engine
                                .attachRemoteRenderer(null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                    val unknownParticipant =
                        stringResource(R.string.call_unknown_peer)
                    conference.participants.forEach { participant ->
                        Text(
                            text = participant.title.ifBlank {
                                unknownParticipant
                            } + if (participant.isSelf) {
                                " · " + stringResource(R.string.call_conference_you)
                            } else {
                                ""
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (conference.active || conference.connecting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallActionButton(
                        icon = if (conferenceEngine.muted) {
                            Icons.Outlined.MicOff
                        } else {
                            Icons.Outlined.Mic
                        },
                        description = stringResource(
                            if (conferenceEngine.muted) {
                                R.string.call_unmute
                            } else {
                                R.string.call_mute
                            },
                        ),
                        container = MaterialTheme.colorScheme.surfaceVariant,
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            component.session.conference
                                .setMuted(!conferenceEngine.muted)
                        },
                        size = 52.dp,
                    )
                    CallActionButton(
                        icon = if (conferenceEngine.videoEnabled) {
                            Icons.Outlined.Videocam
                        } else {
                            Icons.Outlined.VideocamOff
                        },
                        description = stringResource(
                            if (conferenceEngine.videoEnabled) {
                                R.string.call_video_off
                            } else {
                                R.string.call_video_on
                            },
                        ),
                        container = MaterialTheme.colorScheme.surfaceVariant,
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            component.session.conference
                                .setVideoEnabled(!conferenceEngine.videoEnabled)
                        },
                        size = 52.dp,
                    )
                    CallActionButton(
                        icon = Icons.Outlined.PersonAdd,
                        description = stringResource(R.string.call_add_participant),
                        container = MaterialTheme.colorScheme.surfaceVariant,
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            pickerOpen = true
                            contactsLoading = true
                            contactsError = null
                            scope.launch {
                                when (
                                    val result =
                                        component.session.conference.contacts()
                                ) {
                                    is Outcome.Ok -> contacts = result.value
                                    is Outcome.Err -> contactsError = result.message
                                }
                                contactsLoading = false
                            }
                        },
                        size = 52.dp,
                    )
                    CallActionButton(
                        icon = Icons.Outlined.CallEnd,
                        description = stringResource(R.string.call_conference_leave),
                        container = MaterialTheme.colorScheme.error,
                        content = MaterialTheme.colorScheme.onError,
                        onClick = {
                            component.session.conference.leave()
                            component.close()
                        },
                    )
                }
            } else CallControls(
                component = component,
                state = state,
                muted = engine.muted,
                videoEnabled = engine.videoEnabled,
                screenSharing = engine.screenSharing,
                audioRoute = engine.audioRoute,
                onToggleScreenShare = {
                    if (engine.screenSharing) {
                        component.stopScreenShare()
                    } else {
                        requestScreenShare()
                    }
                },
                onAddParticipant = {
                    pickerOpen = true
                    contactsLoading = true
                    contactsError = null
                    scope.launch {
                        when (val result = component.session.conference.contacts()) {
                            is Outcome.Ok -> contacts = result.value
                            is Outcome.Err -> contactsError = result.message
                        }
                        contactsLoading = false
                    }
                },
                onAccept = {
                    val incoming = state as? CallState.Incoming
                    requestThen(PendingPermissionAction.Accept, incoming?.video == true)
                },
                onEnableVideo = {
                    requestThen(PendingPermissionAction.EnableVideo, video = true)
                },
                onSelectRoute = { route ->
                    if (route == AudioRoute.BLUETOOTH &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    ) {
                        requestThen(PendingPermissionAction.BluetoothRoute, video = false)
                    } else {
                        component.setAudioRoute(route)
                    }
                },
            )
            Spacer(Modifier.height(24.dp))
        }
        if (active != null && engine.videoEnabled) {
            VideoRenderer(
                attach = { component.controller.engine.attachLocalRenderer(it) },
                detach = { component.controller.engine.attachLocalRenderer(null) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .width(108.dp)
                    .height(144.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
        }
    }
    if (pickerOpen) {
        AppAlertDialog(
            onDismissRequest = { pickerOpen = false },
            title = { Text(stringResource(R.string.call_add_participant)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalFadingEdges().verticalScroll(rememberScrollState()),
                ) {
                    when {
                        contactsLoading -> CircularProgressIndicator()
                        contactsError != null -> Text(
                            text = contactsError!!,
                            color = MaterialTheme.colorScheme.error,
                        )
                        contacts.isEmpty() -> Text(
                            stringResource(R.string.call_add_participant_empty),
                        )
                        else -> contacts.forEach { contact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        pickerOpen = false
                                        component.session.conference
                                            .addParticipant(contact.id)
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PeerAvatar(title = contact.title, size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = contact.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                Button(onClick = { pickerOpen = false }) {
                    Text(stringResource(R.string.call_close))
                }
            },
        )
    }
    // A queued prompt stays hidden while a newer call is live and
    // reappears when that call ends; it is never deleted by the new call.
    if (rating !is CallRatingState.Idle && !state.isLive()) {
        CallRatingDialog(
            rating = rating,
            onSubmit = component::submitRating,
            onDismiss = {
                component.dismissRating()
                component.close()
            },
        )
    }
}

@Composable
private fun CallRatingDialog(
    rating: CallRatingState,
    onSubmit: (Int, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var stars by remember { mutableStateOf(0) }
    var comment by remember { mutableStateOf("") }
    val submitting = rating is CallRatingState.Submitting
    AppAlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text(stringResource(R.string.call_rating_title)) },
        text = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    for (value in 1..5) {
                        IconButton(
                            onClick = { stars = value },
                            enabled = !submitting,
                        ) {
                            Icon(
                                imageVector = if (value <= stars) {
                                    Icons.Outlined.Star
                                } else {
                                    Icons.Outlined.StarBorder
                                },
                                contentDescription = stringResource(
                                    R.string.call_rating_stars,
                                    value,
                                ),
                                tint = if (value <= stars) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text(stringResource(R.string.call_rating_comment)) },
                    enabled = !submitting,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (rating is CallRatingState.Failed) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.call_rating_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (submitting) {
                    Spacer(Modifier.height(12.dp))
                    CircularProgressIndicator()
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(stars, comment) },
                enabled = stars > 0 && !submitting,
            ) {
                Text(stringResource(R.string.call_rating_send))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, enabled = !submitting) {
                Text(stringResource(R.string.call_rating_skip))
            }
        },
    )
}

@Composable
private fun CallStatusText(state: CallState) {
    val active = state as? CallState.Active
    if (active != null) {
        var now by remember(active.startedAtMillis) {
            mutableLongStateOf(System.currentTimeMillis())
        }
        LaunchedEffect(active.startedAtMillis) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1000)
            }
        }
        Text(
            text = formatCallDuration((now - active.startedAtMillis).coerceAtLeast(0)),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val text = when (state) {
        is CallState.Incoming -> stringResource(
            if (state.video) R.string.call_incoming_video else R.string.call_incoming_voice,
        )

        is CallState.Outgoing -> stringResource(R.string.call_outgoing)
        is CallState.Connecting -> stringResource(R.string.call_connecting)
        is CallState.Ended -> stringResource(R.string.call_ended)
        is CallState.Failed -> stringResource(R.string.call_failed)
        // Active returned above with the running duration; this branch only
        // satisfies exhaustiveness.
        is CallState.Active -> stringResource(R.string.call_connecting)
        CallState.Idle -> stringResource(R.string.call_connecting)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CallControls(
    component: CallComponent,
    state: CallState,
    muted: Boolean,
    videoEnabled: Boolean,
    screenSharing: Boolean,
    audioRoute: AudioRoute,
    onToggleScreenShare: () -> Unit,
    onAddParticipant: () -> Unit,
    onAccept: () -> Unit,
    onEnableVideo: () -> Unit,
    onSelectRoute: (AudioRoute) -> Unit,
) {
    when (state) {
        is CallState.Incoming -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                CallActionButton(
                    icon = Icons.Outlined.CallEnd,
                    description = stringResource(R.string.call_decline),
                    container = MaterialTheme.colorScheme.error,
                    content = MaterialTheme.colorScheme.onError,
                    onClick = component::decline,
                )
                CallActionButton(
                    icon = Icons.Outlined.Call,
                    description = stringResource(R.string.call_accept),
                    container = Color(0xFF2E7D32),
                    content = Color.White,
                    onClick = onAccept,
                )
            }
        }

        is CallState.Ended, is CallState.Failed -> {
            Button(onClick = component::close, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.call_close))
            }
        }

        else -> {
            val inCall = state is CallState.Active
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (inCall) {
                    CallActionButton(
                        icon = if (muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                        description = stringResource(
                            if (muted) R.string.call_unmute else R.string.call_mute,
                        ),
                        container = if (muted) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        content = if (muted) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = { component.setMuted(!muted) },
                        size = 52.dp,
                    )
                    AudioRouteButton(
                        route = audioRoute,
                        onSelect = onSelectRoute,
                    )
                    CallActionButton(
                        icon = if (videoEnabled) {
                            Icons.Outlined.Videocam
                        } else {
                            Icons.Outlined.VideocamOff
                        },
                        description = stringResource(
                            if (videoEnabled) R.string.call_video_off else R.string.call_video_on,
                        ),
                        container = if (videoEnabled) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        content = if (videoEnabled) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = {
                            if (videoEnabled) {
                                component.setVideoEnabled(false)
                            } else {
                                onEnableVideo()
                            }
                        },
                        size = 52.dp,
                    )
                    if (videoEnabled) {
                        CallActionButton(
                            icon = Icons.Outlined.Cameraswitch,
                            description = stringResource(R.string.call_switch_camera),
                            container = MaterialTheme.colorScheme.surfaceVariant,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { component.switchCamera() },
                            size = 52.dp,
                        )
                    }
                }
                CallActionButton(
                    icon = Icons.Outlined.CallEnd,
                    description = stringResource(R.string.call_end),
                    container = MaterialTheme.colorScheme.error,
                    content = MaterialTheme.colorScheme.onError,
                    onClick = component::end,
                )
            }
            if (inCall) {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallActionButton(
                        icon = if (screenSharing) {
                            Icons.Outlined.StopScreenShare
                        } else {
                            Icons.Outlined.ScreenShare
                        },
                        description = stringResource(
                            if (screenSharing) {
                                R.string.call_screen_share_stop
                            } else {
                                R.string.call_screen_share
                            },
                        ),
                        container = if (screenSharing) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        content = if (screenSharing) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = onToggleScreenShare,
                        size = 52.dp,
                    )
                    CallActionButton(
                        icon = Icons.Outlined.PersonAdd,
                        description = stringResource(R.string.call_add_participant),
                        container = MaterialTheme.colorScheme.surfaceVariant,
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onAddParticipant,
                        size = 52.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioRouteButton(route: AudioRoute, onSelect: (AudioRoute) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        CallActionButton(
            size = 52.dp,
            icon = when (route) {
                AudioRoute.EARPIECE -> Icons.Outlined.Hearing
                AudioRoute.SPEAKER -> Icons.Outlined.VolumeUp
                AudioRoute.BLUETOOTH -> Icons.Outlined.Bluetooth
            },
            description = stringResource(R.string.call_route),
            container = if (route == AudioRoute.EARPIECE) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            },
            content = if (route == AudioRoute.EARPIECE) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSecondaryContainer
            },
            onClick = { expanded = true },
        )
        AppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 3.dp,
            shadowElevation = 3.dp,
        ) {
            RouteItem(
                icon = Icons.Outlined.Hearing,
                label = stringResource(R.string.call_earpiece),
                selected = route == AudioRoute.EARPIECE,
            ) {
                expanded = false
                onSelect(AudioRoute.EARPIECE)
            }
            RouteItem(
                icon = Icons.Outlined.VolumeUp,
                label = stringResource(R.string.call_speaker),
                selected = route == AudioRoute.SPEAKER,
            ) {
                expanded = false
                onSelect(AudioRoute.SPEAKER)
            }
            RouteItem(
                icon = Icons.Outlined.Bluetooth,
                label = stringResource(R.string.call_bluetooth),
                selected = route == AudioRoute.BLUETOOTH,
            ) {
                expanded = false
                onSelect(AudioRoute.BLUETOOTH)
            }
        }
    }
}

@Composable
private fun RouteItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val itemShape = RoundedCornerShape(12.dp)
    DropdownMenuItem(
        modifier = Modifier
            .clip(itemShape)
            .then(
                if (selected) {
                    Modifier.background(
                        MaterialTheme.colorScheme.secondaryContainer,
                        itemShape,
                    )
                } else {
                    Modifier
                },
            ),
        colors = MenuDefaults.itemColors(
            textColor = MaterialTheme.colorScheme.onSurface,
            leadingIconColor = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            trailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon = if (selected) {
            { Icon(Icons.Outlined.Check, contentDescription = null) }
        } else {
            null
        },
        onClick = onClick,
    )
}

@Composable
private fun CallActionButton(
    icon: ImageVector,
    description: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 64.dp,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(size),
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = container,
            contentColor = content,
        ),
    ) {
        Icon(
            icon,
            contentDescription = description,
            modifier = Modifier.size(size * 0.44f),
        )
    }
}

@Composable
private fun VideoRenderer(
    attach: (SurfaceViewRenderer) -> Unit,
    detach: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rendererRef = remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    AndroidView(
        factory = { context ->
            SurfaceViewRenderer(context).apply {
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                rendererRef.value = this
                attach(this)
            }
        },
        modifier = modifier,
    )
    DisposableEffect(Unit) {
        onDispose {
            detach()
            rendererRef.value?.release()
            rendererRef.value = null
        }
    }
}

internal fun formatCallDuration(millis: Long): String {
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
