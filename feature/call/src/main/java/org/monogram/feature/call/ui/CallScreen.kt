package org.monogram.feature.call.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.delay
import org.monogram.core.ui.components.PeerAvatar
import org.monogram.core.ui.theme.LocalAppearanceTokens
import org.monogram.core.ui.theme.appearanceBorder
import org.monogram.core.ui.theme.appearanceElevation
import org.monogram.core.ui.theme.appearanceOutline
import org.monogram.feature.call.AudioRoute
import org.monogram.feature.call.CallComponent
import org.monogram.feature.call.CallState
import org.monogram.feature.call.R
import org.monogram.feature.call.SignalingMessage
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

private enum class PendingPermissionAction { StartOutgoing, Accept, EnableVideo, BluetoothRoute }

@Composable
fun CallScreen(component: CallComponent, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by component.state.collectAsStateWithLifecycle()
    val engine by component.engineState.collectAsStateWithLifecycle()
    val peer by component.peerInfo.collectAsStateWithLifecycle()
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
    LaunchedEffect(state) {
        if (state is CallState.Ended || state is CallState.Failed) {
            delay(1800)
            component.close()
        }
    }

    val title = peer.title ?: stringResource(R.string.call_unknown_peer)
    val active = state as? CallState.Active
    val showRemoteVideo =
        active != null && engine.remoteVideoState == SignalingMessage.VideoState.ACTIVE
    val tokens = LocalAppearanceTokens.current
    val callButtonBorder = if (tokens.borderWidth > 0.dp) {
        BorderStroke(tokens.borderWidth, tokens.borderColor)
    } else {
        null
    }
    val callOutlinedBorder = callButtonBorder
        ?: ButtonDefaults.outlinedButtonBorder(enabled = true)
    val callButtonModifier = Modifier
        .fillMaxWidth()
        .appearanceOutline(tokens.borderWidth, tokens.borderColor, tokens.pillCornerRadius)
        .appearanceElevation(tokens, tokens.pillShape)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.surface),
    ) {
        if (showRemoteVideo) {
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
            if (!showRemoteVideo) {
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
                            modifier = callButtonModifier,
                            border = callButtonBorder,
                        ) {
                            Text(stringResource(R.string.call_retry))
                        }
                    }
                    OutlinedButton(
                        modifier = callButtonModifier,
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        border = callOutlinedBorder,
                    ) {
                        Text(stringResource(R.string.call_open_settings))
                    }
                    if (state is CallState.Idle || state is CallState.Ended ||
                        state is CallState.Failed
                    ) {
                        OutlinedButton(
                            onClick = component::close,
                            modifier = callButtonModifier,
                            border = callOutlinedBorder,
                        ) {
                            Text(stringResource(R.string.call_close))
                        }
                    }
                }
            }
            engine.controlError?.let { error ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = error,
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
                        modifier = callButtonModifier,
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        border = callOutlinedBorder,
                    ) {
                        Text(stringResource(R.string.call_full_screen_permission))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            CallControls(
                component = component,
                state = state,
                muted = engine.muted,
                videoEnabled = engine.videoEnabled,
                audioRoute = engine.audioRoute,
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
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .width(108.dp)
                    .height(144.dp),
            ) {
                VideoRenderer(
                    attach = { component.controller.engine.attachLocalRenderer(it) },
                    detach = { component.controller.engine.attachLocalRenderer(null) },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(tokens.cornerRadius)),
                )
                if (tokens.borderWidth > 0.dp) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .appearanceBorder(tokens, RoundedCornerShape(tokens.cornerRadius)),
                    )
                }
            }
        }
    }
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
    if (state is CallState.Failed && state.message.isNotBlank()) {
        Text(
            text = state.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CallControls(
    component: CallComponent,
    state: CallState,
    muted: Boolean,
    videoEnabled: Boolean,
    audioRoute: AudioRoute,
    onAccept: () -> Unit,
    onEnableVideo: () -> Unit,
    onSelectRoute: (AudioRoute) -> Unit,
) {
    val tokens = LocalAppearanceTokens.current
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
            Button(
                onClick = component::close,
                modifier = Modifier
                    .fillMaxWidth()
                    .appearanceOutline(
                        tokens.borderWidth,
                        tokens.borderColor,
                        tokens.pillCornerRadius,
                    )
                    .appearanceElevation(tokens, tokens.pillShape),
                border = if (tokens.borderWidth > 0.dp) {
                    BorderStroke(tokens.borderWidth, tokens.borderColor)
                } else {
                    null
                },
            ) {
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
                            tokens.selectedTint
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        content = if (muted) {
                            tokens.accent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        selected = muted,
                        onClick = { component.setMuted(!muted) },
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
                            tokens.selectedTint
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        content = if (videoEnabled) {
                            tokens.accent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        selected = videoEnabled,
                        onClick = {
                            if (videoEnabled) {
                                component.setVideoEnabled(false)
                            } else {
                                onEnableVideo()
                            }
                        },
                    )
                    if (videoEnabled) {
                        CallActionButton(
                            icon = Icons.Outlined.Cameraswitch,
                            description = stringResource(R.string.call_switch_camera),
                            container = MaterialTheme.colorScheme.surfaceVariant,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { component.switchCamera() },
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
        }
    }
}

@Composable
private fun AudioRouteButton(route: AudioRoute, onSelect: (AudioRoute) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val tokens = LocalAppearanceTokens.current
    Box {
        CallActionButton(
            icon = when (route) {
                AudioRoute.EARPIECE -> Icons.Outlined.Hearing
                AudioRoute.SPEAKER -> Icons.Outlined.VolumeUp
                AudioRoute.BLUETOOTH -> Icons.Outlined.Bluetooth
            },
            description = stringResource(R.string.call_route),
            container = if (route == AudioRoute.EARPIECE) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                tokens.selectedTint
            },
            content = if (route == AudioRoute.EARPIECE) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                tokens.accent
            },
            selected = route != AudioRoute.EARPIECE,
            onClick = { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .clip(RoundedCornerShape(tokens.menuCornerRadius))
                .appearanceOutline(
                    tokens.borderWidth,
                    tokens.borderColor,
                    tokens.menuCornerRadius,
                )
                .appearanceElevation(
                    tokens,
                    RoundedCornerShape(tokens.menuCornerRadius),
                ),
            shape = RoundedCornerShape(tokens.menuCornerRadius),
            containerColor = tokens.floatingColor(tokens.surfaceContainer),
            tonalElevation = if (tokens.isMaterial) 3.dp else 0.dp,
            shadowElevation = if (tokens.isMaterial) 3.dp else 0.dp,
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
    val tokens = LocalAppearanceTokens.current
    val itemShape = RoundedCornerShape(tokens.itemCornerRadius)
    DropdownMenuItem(
        modifier = Modifier
            .clip(itemShape)
            .then(
                if (selected) {
                    Modifier
                        .background(tokens.selectedTint, itemShape)
                        .appearanceOutline(
                            width = tokens.selectedBorderWidth,
                            color = tokens.accent,
                            cornerRadius = tokens.itemCornerRadius,
                        )
                } else {
                    Modifier
                },
            ),
        colors = MenuDefaults.itemColors(
            textColor = tokens.onSurface,
            leadingIconColor = if (selected) {
                tokens.accent
            } else {
                tokens.onSurfaceVariant
            },
            trailingIconColor = tokens.accent,
        ),
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon = if (selected) {
            { Icon(Icons.Outlined.Call, contentDescription = null) }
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
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val tokens = LocalAppearanceTokens.current
    Box(modifier = Modifier.size(64.dp)) {
        FilledIconButton(
            onClick = onClick,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .appearanceElevation(tokens, CircleShape),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = container,
                contentColor = content,
            ),
        ) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(28.dp))
        }
        if (selected || !tokens.isMaterial) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .appearanceBorder(
                        tokens.copy(
                            borderColor = when {
                                selected -> tokens.accent
                                tokens.borderWidth > 0.dp -> tokens.borderColor
                                else -> MaterialTheme.colorScheme.outlineVariant
                            },
                            borderWidth = if (selected) {
                                tokens.selectedBorderWidth
                            } else {
                                maxOf(tokens.borderWidth, 1.dp)
                            },
                        ),
                        CircleShape,
                    ),
            )
        }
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
