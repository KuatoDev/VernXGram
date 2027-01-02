package id.vern.zetagram.feature.settings.ui

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.push.PeerNotificationMode
import id.vern.zetagram.core.common.push.PushProviderMode
import id.vern.zetagram.core.common.push.fcmErrorLog
import id.vern.zetagram.core.common.push.showsUnifiedPushSettings
import id.vern.zetagram.core.ui.R as CoreR
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.SearchField
import id.vern.zetagram.core.ui.components.peerStatusLabel
import id.vern.zetagram.core.ui.components.rememberPeerStatusNow
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsCard
import id.vern.zetagram.core.ui.components.SettingsCardRow
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.core.ui.components.navSettingsTitleKey
import id.vern.zetagram.core.ui.components.verticalScrollWithFadingEdges
import id.vern.zetagram.feature.settings.NotificationsStore
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.feature.settings.SettingsComponent

private fun LazyListScope.notificationDeliveryItems(
    component: SettingsComponent,
    state: NotificationsStore.State,
) {
    val showUnifiedPush = showsUnifiedPushSettings(
        state.providerMode,
        state.debug.gmsAvailable,
        state.debug.transport,
    )
    val needsRetry = state.providerMode != PushProviderMode.Off &&
        state.debug.lastRegister.isNotBlank() &&
        !state.debug.lastRegister.endsWith("ok")
    item { SectionHeader(stringResource(R.string.settings_notifications_provider)) }
    item {
        val modes = listOf(
            PushProviderMode.Auto,
            PushProviderMode.ForceFcm,
            PushProviderMode.ForceUnifiedPush,
            PushProviderMode.Off,
        )
        SettingsDropdownTile(
            icon = Icons.Outlined.Notifications,
            iconColor = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.settings_notifications_provider),
            options = modes.map { stringResource(providerLabel(it)) },
            selectedIndex = modes.indexOf(state.providerMode).coerceAtLeast(0),
            onSelect = { index ->
                component.onNotification(
                    NotificationsStore.Intent.SetProviderMode(modes[index]),
                )
            },
            position = ItemPosition.TOP,
        )
    }
    if (needsRetry) {
        item {
            val log = state.debug.lastRegister
            val pureLog = fcmErrorLog(log)
            val fcmError = pureLog != null
            var showLog by remember { mutableStateOf(false) }
            val clipboard = LocalClipboard.current
            val scope = rememberCoroutineScope()
            SettingsTile(
                icon = Icons.Outlined.Refresh,
                title = stringResource(R.string.settings_notifications_retry),
                subtitle = if (fcmError) {
                    stringResource(R.string.settings_notifications_fcm_error)
                } else {
                    log
                },
                iconColor = MaterialTheme.colorScheme.error,
                position = ItemPosition.MIDDLE,
                onClick = {
                    if (fcmError) {
                        showLog = true
                    } else {
                        component.onNotification(NotificationsStore.Intent.Reregister)
                    }
                },
            )
            if (showLog) {
                AppAlertDialog(
                    onDismissRequest = { showLog = false },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.settings_notifications_fcm_error),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        clipboard.setClipEntry(
                                            ClipEntry(
                                                ClipData.newPlainText("", pureLog ?: log),
                                            ),
                                        )
                                    }
                                },
                            ) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    stringResource(R.string.settings_notifications_copy_log_error),
                                )
                            }
                        }
                    },
                    text = {
                        Column(modifier = Modifier.verticalScrollWithFadingEdges()) {
                            Text(pureLog ?: log)
                        }
                    },
                    confirmButton = {
                        SettingsSecondaryButton(onClick = {
                            showLog = false
                            component.onNotification(NotificationsStore.Intent.Reregister)
                        }) { Text(stringResource(R.string.settings_notifications_retry)) }
                    },
                    dismissButton = {
                        SettingsSecondaryButton(onClick = { showLog = false }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    },
                )
            }
        }
    }
    if (showUnifiedPush) {
        if (state.distributors.isEmpty()) {
            item {
                SettingsTile(
                    icon = Icons.Outlined.Notifications,
                    title = stringResource(R.string.settings_notifications_distributor),
                    subtitle = stringResource(R.string.settings_notifications_distributor_none),
                    iconColor = MaterialTheme.colorScheme.tertiary,
                    position = ItemPosition.MIDDLE,
                    onClick = { component.onNotification(NotificationsStore.Intent.Reregister) },
                )
            }
        } else {
            item {
                SettingsDropdownTile(
                    icon = Icons.Outlined.Notifications,
                    iconColor = MaterialTheme.colorScheme.tertiary,
                    title = stringResource(R.string.settings_notifications_distributor),
                    options = state.distributors,
                    selectedIndex = state.distributors
                        .indexOf(state.distributorPackage),
                    onSelect = { index ->
                        component.onNotification(
                            NotificationsStore.Intent.SelectDistributor(
                                state.distributors[index],
                            ),
                        )
                    },
                    position = ItemPosition.MIDDLE,
                )
            }
        }
        item {
            var open by remember { mutableStateOf(false) }
            var draft by remember(state.gateway) { mutableStateOf(state.gateway) }
            SettingsTile(
                icon = Icons.Outlined.Notifications,
                title = stringResource(R.string.settings_notifications_gateway),
                subtitle = state.gateway.ifBlank { stringResource(R.string.settings_notifications_gateway_sub) },
                iconColor = MaterialTheme.colorScheme.primary,
                position = ItemPosition.MIDDLE,
                onClick = {
                    draft = state.gateway
                    open = true
                },
            )
            if (open) {
                AppAlertDialog(
                    onDismissRequest = { open = false },
                    title = { Text(stringResource(R.string.settings_notifications_gateway)) },
                    text = {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = { Text(stringResource(R.string.settings_notifications_gateway_sub)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    confirmButton = {
                        SettingsSecondaryButton(onClick = {
                            component.onNotification(NotificationsStore.Intent.SetGateway(draft.trim()))
                            open = false
                        }) { Text(stringResource(R.string.settings_save)) }
                    },
                    dismissButton = {
                        SettingsSecondaryButton(onClick = { open = false }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    },
                )
            }
        }
    }
    noMutedRow(component, state, ItemPosition.MIDDLE)
    item {
        SettingsTile(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.settings_notifications_bubbles),
            subtitle = stringResource(R.string.settings_notifications_bubbles_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.BOTTOM,
            onClick = { component.onNotification(NotificationsStore.Intent.SetBubbles(!state.bubbles)) },
            trailingContent = {
                Switch(checked = state.bubbles, onCheckedChange = null, colors = settingsSwitchColors())
            },
        )
    }
}

@Composable
private fun callsVibrateLabel(value: String): String = when (value) {
    "off" -> stringResource(R.string.settings_notifications_off)
    "short" -> stringResource(R.string.settings_notifications_vibrate_short)
    else -> stringResource(R.string.settings_notifications_sound_default)
}

@Composable
private fun callsRingtoneLabel(value: String): String = when (value) {
    "none" -> stringResource(R.string.settings_notifications_sound_none)
    else -> stringResource(R.string.settings_notifications_sound_default)
}

private fun providerLabel(mode: PushProviderMode): Int = when (mode) {
    PushProviderMode.Auto -> R.string.settings_notifications_provider_auto
    PushProviderMode.ForceFcm -> R.string.settings_notifications_provider_fcm
    PushProviderMode.ForceUnifiedPush -> R.string.settings_notifications_provider_up
    PushProviderMode.Off -> R.string.settings_notifications_provider_off
}

private fun LazyListScope.noMutedRow(
    component: SettingsComponent,
    state: NotificationsStore.State,
    position: ItemPosition,
) {
    item {
        SettingsTile(
            icon = Icons.Outlined.NotificationsOff,
            title = stringResource(R.string.settings_notifications_nomuted),
            subtitle = stringResource(R.string.settings_notifications_nomuted_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = position,
            onClick = { component.onNotification(NotificationsStore.Intent.SetNoMuted(!state.noMuted)) },
            trailingContent = {
                Switch(checked = state.noMuted, onCheckedChange = null, colors = settingsSwitchColors())
            },
        )
    }
}

internal fun LazyListScope.notificationsItems(
    component: SettingsComponent,
    state: NotificationsStore.State,
    hiddenLockedIds: Set<Long>,
    debug: Boolean,
    onOpenDebug: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenExceptions: () -> Unit,
) {
    val now = (System.currentTimeMillis() / 1000L).toInt()
    notificationDeliveryItems(component, state)
    item { SectionHeader(stringResource(R.string.settings_notifications_section_global)) }
    globalRow(component, "users", R.string.settings_notifications_private, state.users, now, 0, 2, onOpenCategory)
    globalRow(component, "chats", R.string.settings_notifications_groups, state.chats, now, 1, 2, onOpenCategory)
    globalRow(component, "broadcasts", R.string.settings_notifications_channels, state.broadcasts, now, 2, 2, onOpenCategory)
    switchRow(component, "stories", R.string.settings_notifications_stories, state.stories, ItemPosition.MIDDLE)
    switchValueRow(
        titleRes = R.string.settings_notifications_stories_popup,
        checked = state.storiesPopup,
        position = ItemPosition.MIDDLE,
        onToggle = { component.onNotification(NotificationsStore.Intent.SetCategoryPopup("stories", it)) },
    )
    switchRow(component, "reactions", R.string.settings_notifications_reactions, state.reactions, ItemPosition.MIDDLE)
    switchValueRow(
        titleRes = R.string.settings_notifications_reactions_popup,
        checked = state.reactionsPopup,
        position = ItemPosition.MIDDLE,
        onToggle = { component.onNotification(NotificationsStore.Intent.SetCategoryPopup("reactions", it)) },
    )
    switchRow(component, "gifts", R.string.settings_notifications_gifts, state.gifts, ItemPosition.BOTTOM)
    item { SectionHeader(stringResource(R.string.settings_notifications_exceptions)) }
    item {
        SettingsTile(
            icon = Icons.Outlined.Notifications,
            title = stringResource(
                R.string.settings_notifications_exceptions_count,
                state.exceptions.count { it.chatId.value !in hiddenLockedIds },
            ),
            subtitle = stringResource(R.string.settings_notifications_exceptions_sub),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.STANDALONE,
            onClick = onOpenExceptions,
            sharedKey = navSettingsTitleKey("notifications:exceptions"),
        )
    }
    state.folders.forEach { folder ->
        val muted = folder.id in state.mutedFolders
        val prefs = state.folderPrefs[folder.id] ?: NotificationsStore.FolderPrefs()
        val key = "folder_${folder.id}"
        item(key = "folder-header-${folder.id}") { SectionHeader(folder.title) }
        item(key = "folder-${folder.id}") {
            SettingsCard(position = ItemPosition.STANDALONE) {
                SettingsCardRow(
                    icon = Icons.Outlined.Folder,
                    title = stringResource(R.string.settings_notifications_provider),
                    iconColor = MaterialTheme.colorScheme.tertiary,
                    toggle = !muted,
                    onToggle = {
                        component.onNotification(NotificationsStore.Intent.ToggleFolder(folder.id, !it))
                    },
                )
                FolderCardDivider()
                FolderPrefRow(
                    titleRes = R.string.settings_notifications_vibrate,
                    checked = prefs.vibrate,
                    onToggle = { component.onNotification(NotificationsStore.Intent.SetCategoryVibrate(key, it)) },
                )
                FolderCardDivider()
                FolderPrefRow(
                    titleRes = R.string.settings_notifications_led,
                    checked = prefs.led,
                    onToggle = { component.onNotification(NotificationsStore.Intent.SetCategoryLed(key, it)) },
                )
                FolderCardDivider()
                FolderPrefRow(
                    titleRes = R.string.settings_notifications_popup,
                    checked = prefs.popup,
                    onToggle = { component.onNotification(NotificationsStore.Intent.SetCategoryPopup(key, it)) },
                )
                FolderCardDivider()
                NotificationSoundRow(
                    component,
                    key,
                    if (state.soundUris[key] == "none") "none" else "default",
                    state.soundUris[key]?.takeIf { it != "none" },
                )
            }
        }
    }
    item { SectionHeader(stringResource(R.string.settings_notifications_calls)) }
    item {
        val vibrateValues = listOf("default", "short", "off")
        SettingsDropdownTile(
            icon = Icons.Outlined.Phone,
            iconColor = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.settings_notifications_calls_vibrate),
            options = vibrateValues.map { callsVibrateLabel(it) },
            selectedIndex = vibrateValues.indexOf(state.callsVibrate).coerceAtLeast(0),
            onSelect = { index ->
                component.onNotification(
                    NotificationsStore.Intent.SetCallsVibrate(vibrateValues[index]),
                )
            },
            position = ItemPosition.TOP,
        )
    }
    item {
        val ringtoneValues = listOf("default", "none")
        SettingsDropdownTile(
            icon = Icons.Outlined.Phone,
            iconColor = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.settings_notifications_calls_ringtone),
            options = ringtoneValues.map { callsRingtoneLabel(it) },
            selectedIndex = ringtoneValues.indexOf(state.callsRingtone).coerceAtLeast(0),
            onSelect = { index ->
                component.onNotification(
                    NotificationsStore.Intent.SetCallsRingtone(ringtoneValues[index]),
                )
            },
            position = ItemPosition.BOTTOM,
        )
    }
    item { SectionHeader(stringResource(R.string.settings_notifications_inapp)) }
    switchRow(component, "sound", R.string.settings_notifications_inapp_sound, state.inAppSound, ItemPosition.TOP)
    switchRow(component, "vibrate", R.string.settings_notifications_inapp_vibrate, state.inAppVibrate, ItemPosition.MIDDLE)
    switchRow(component, "preview", R.string.settings_notifications_inapp_preview, state.inAppPreview, ItemPosition.MIDDLE)
    switchRow(component, "inchat", R.string.settings_notifications_inchat_sound, state.inChatSound, ItemPosition.MIDDLE)
    switchRow(component, "priority", R.string.settings_notifications_inapp_priority, state.inAppPriority, ItemPosition.BOTTOM)
    item { SectionHeader(stringResource(R.string.settings_notifications_events)) }
    switchRow(component, "joined", R.string.settings_notifications_contact_joined, state.contactJoined, ItemPosition.TOP, Icons.Outlined.PersonAdd)
    switchRow(component, "pinned", R.string.settings_notifications_pinned, state.pinned, ItemPosition.BOTTOM, Icons.Outlined.PushPin)
    item { SectionHeader(stringResource(R.string.settings_notifications_badge)) }
    switchRow(component, "badge", R.string.settings_notifications_badge_show, state.badge, ItemPosition.TOP)
    switchRow(component, "badgeMuted", R.string.settings_notifications_badge_muted, state.badgeMuted, ItemPosition.MIDDLE)
    switchRow(component, "badgeMessages", R.string.settings_notifications_badge_messages, state.badgeMessages, ItemPosition.BOTTOM)
    item { SectionHeader(stringResource(R.string.settings_notifications_other)) }
    item {
        val repeatValues = listOf(0, 5, 10, 30)
        SettingsDropdownTile(
            icon = Icons.Outlined.Refresh,
            iconColor = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.settings_notifications_repeat),
            options = repeatValues.map { minutes ->
                if (minutes == 0) {
                    stringResource(R.string.settings_notifications_repeat_off)
                } else {
                    stringResource(R.string.settings_notifications_repeat_min, minutes)
                }
            },
            selectedIndex = repeatValues.indexOf(state.repeatMinutes).coerceAtLeast(0),
            onSelect = { index ->
                component.onNotification(
                    NotificationsStore.Intent.SetRepeatMinutes(repeatValues[index]),
                )
            },
            position = ItemPosition.TOP,
        )
    }
    item {
        val context = LocalContext.current
        SettingsTile(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.settings_system_notifications),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            },
        )
    }
    item {
        SettingsTile(
            icon = Icons.Outlined.Refresh,
            title = stringResource(R.string.settings_notifications_reset),
            subtitle = stringResource(R.string.settings_notifications_reset_sub),
            iconColor = MaterialTheme.colorScheme.error,
            position = if (debug) ItemPosition.MIDDLE else ItemPosition.BOTTOM,
            onClick = { component.onNotification(NotificationsStore.Intent.Reset) },
        )
    }
    if (debug) {
        item {
            SettingsTile(
                icon = Icons.Outlined.BugReport,
                title = stringResource(R.string.settings_notifications_debug),
                iconColor = MaterialTheme.colorScheme.tertiary,
                position = ItemPosition.BOTTOM,
                onClick = onOpenDebug,
                sharedKey = navSettingsTitleKey("notifications:debug"),
            )
        }
    }
}

internal fun LazyListScope.notificationDebugItems(component: SettingsComponent, state: NotificationsStore.State) {
    val debug = state.debug
    item { SectionHeader(stringResource(R.string.settings_notifications_debug)) }
    item {
        val none = stringResource(R.string.settings_notifications_debug_none)
        val type = if (debug.tokenType == 0) {
            none
        } else {
            stringResource(R.string.settings_notifications_debug_token_type, debug.tokenType)
        }
        SettingsTile(
            icon = Icons.Outlined.BugReport,
            title = stringResource(
                R.string.settings_notifications_debug_summary,
                stringResource(providerLabel(state.providerMode)),
                debug.distributor.ifBlank { none },
                type,
            ),
            subtitle = stringResource(
                R.string.settings_notifications_debug_detail,
                debug.tokenRedacted.ifBlank { none },
                debug.lastRegister.ifBlank { none },
                debug.lastLocKey.ifBlank { none },
                if (debug.permissionGranted) {
                    stringResource(R.string.settings_notifications_debug_granted)
                } else {
                    stringResource(R.string.settings_notifications_debug_missing)
                },
            ),
            iconColor = MaterialTheme.colorScheme.tertiary,
            position = ItemPosition.TOP,
            onClick = { component.onNotification(NotificationsStore.Intent.Refresh) },
        )
    }
    item {
        SettingsTile(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.settings_notifications_debug_last, debug.lastLocKey.ifBlank {
                stringResource(R.string.settings_notifications_debug_none)
            }),
            subtitle = debug.lastRegister.ifBlank { stringResource(R.string.settings_notifications_debug_none) },
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.MIDDLE,
            onClick = null,
        )
    }
    item {
        SettingsTile(
            icon = Icons.Outlined.Refresh,
            title = stringResource(R.string.settings_notifications_debug_reregister),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { component.onNotification(NotificationsStore.Intent.Reregister) },
        )
    }
    item {
        SettingsTile(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.settings_notifications_debug_permission),
            subtitle = if (debug.permissionGranted) stringResource(R.string.settings_notifications_debug_granted) else stringResource(R.string.settings_notifications_debug_missing),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { component.onNotification(NotificationsStore.Intent.RequestPermission) },
        )
    }
    item {
        SettingsTile(
            icon = Icons.AutoMirrored.Outlined.VolumeUp,
            title = stringResource(R.string.settings_notifications_debug_simulate),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.BOTTOM,
            onClick = { component.onNotification(NotificationsStore.Intent.Simulate("MESSAGE_TEXT")) },
        )
    }
}

internal fun LazyListScope.notificationCategoryItems(
    component: SettingsComponent,
    state: NotificationsStore.State,
    hiddenLockedIds: Set<Long>,
    kind: String,
    onOpenExceptions: () -> Unit,
) {
    val now = (System.currentTimeMillis() / 1000L).toInt()
    val settings = when (kind) {
        "chats" -> state.chats
        "broadcasts" -> state.broadcasts
        else -> state.users
    }
    val enabled = settings.muteUntil <= now
    val vibrate = when (kind) {
        "chats" -> state.chatsVibrate
        "broadcasts" -> state.broadcastsVibrate
        else -> state.usersVibrate
    }
    val led = when (kind) {
        "chats" -> state.chatsLed
        "broadcasts" -> state.broadcastsLed
        else -> state.usersLed
    }
    val priority = when (kind) {
        "chats" -> state.chatsPriority
        "broadcasts" -> state.broadcastsPriority
        else -> state.usersPriority
    }
    val popup = when (kind) {
        "chats" -> state.chatsPopup
        "broadcasts" -> state.broadcastsPopup
        else -> state.usersPopup
    }
    item { SectionHeader(stringResource(R.string.settings_notifications_section_global)) }
    switchValueRow(
        titleRes = R.string.settings_notifications,
        checked = enabled,
        position = ItemPosition.TOP,
        onToggle = { component.onNotification(NotificationsStore.Intent.ToggleGlobal(kind, it)) },
    )
    switchValueRow(
        titleRes = R.string.settings_notifications_preview,
        checked = settings.showPreviews,
        position = ItemPosition.MIDDLE,
        onToggle = { component.onNotification(NotificationsStore.Intent.SetPreview(kind, it)) },
    )
    item {
        NotificationSoundRow(component, kind, settings.sound, state.soundUris[kind])
    }
    switchValueRow(
        titleRes = R.string.settings_notifications_vibrate,
        checked = vibrate,
        position = ItemPosition.MIDDLE,
        onToggle = { component.onNotification(NotificationsStore.Intent.SetCategoryVibrate(kind, it)) },
    )
    switchValueRow(
        titleRes = R.string.settings_notifications_led,
        checked = led,
        position = ItemPosition.MIDDLE,
        onToggle = { component.onNotification(NotificationsStore.Intent.SetCategoryLed(kind, it)) },
    )
    item {
        SettingsDropdownTile(
            icon = Icons.Outlined.Notifications,
            iconColor = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.settings_notifications_priority),
            options = listOf(
                stringResource(R.string.settings_notifications_priority_default),
                stringResource(R.string.settings_notifications_priority_high),
            ),
            selectedIndex = if (priority) 1 else 0,
            onSelect = { index ->
                component.onNotification(
                    NotificationsStore.Intent.SetCategoryPriority(kind, index == 1),
                )
            },
            position = ItemPosition.MIDDLE,
        )
    }
    switchValueRow(
        titleRes = R.string.settings_notifications_popup,
        checked = popup,
        position = ItemPosition.BOTTOM,
        onToggle = { component.onNotification(NotificationsStore.Intent.SetCategoryPopup(kind, it)) },
    )
    item { SectionHeader(stringResource(R.string.settings_notifications_exceptions)) }
    item {
        SettingsTile(
            icon = Icons.Outlined.Notifications,
            title = stringResource(
                R.string.settings_notifications_exceptions_count,
                state.exceptions.count { it.chatId.value !in hiddenLockedIds },
            ),
            subtitle = stringResource(R.string.settings_notifications_exceptions_sub),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.STANDALONE,
            onClick = onOpenExceptions,
            sharedKey = navSettingsTitleKey("notifications:exceptions"),
        )
    }
}

internal fun LazyListScope.notificationExceptionItems(
    component: SettingsComponent,
    state: NotificationsStore.State,
    hiddenLockedIds: Set<Long>,
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    onEditChat: (Long) -> Unit = {},
) {
    val now = (System.currentTimeMillis() / 1000L).toInt()
    // Locked chats stay unnamed in notification settings while the vault is
    // locked. The caller collects the vault state, so relocking re-runs
    // this list instead of leaving the names on screen.
    val needle = query.trim()
    val exceptions = state.exceptions.filter { exception ->
        exception.chatId.value !in hiddenLockedIds &&
            (needle.isEmpty() ||
                (state.chatsById[exception.chatId.value] ?: "")
                    .contains(needle, ignoreCase = true))
    }
    val addableChats = state.addableChats.filter { chat ->
        chat.id.value !in hiddenLockedIds &&
            (needle.isEmpty() || chat.title.contains(needle, ignoreCase = true))
    }
    item(key = "exceptions-search") {
        SearchField(
            query = query,
            onQueryChanged = onQueryChange,
            placeholder = stringResource(R.string.settings_picker_search),
            closeLabel = stringResource(CoreR.string.search_close),
        )
    }
    item { SectionHeader(stringResource(R.string.settings_notifications_exceptions)) }
    if (exceptions.isEmpty()) {
        item {
            SettingsTile(
                icon = Icons.Outlined.NotificationsOff,
                title = stringResource(R.string.settings_notifications_exceptions_empty),
                iconColor = MaterialTheme.colorScheme.secondary,
                position = ItemPosition.STANDALONE,
                onClick = null,
            )
        }
    } else {
        exceptions.forEach { exception ->
            val title = state.chatsById[exception.chatId.value] ?: exception.chatId.value.toString()
            val muted = exception.settings.isMuted(now)
            val mode = state.peerModes[exception.chatId.value]
            item(key = "exception-${exception.chatId.value}") {
                PeerPickerRow(
                    title = title,
                    subtitle = chatModeSummary(mode, muted),
                    onClick = { onEditChat(exception.chatId.value) },
                )
            }
        }
    }
    if (addableChats.isNotEmpty()) {
        item { SectionHeader(stringResource(R.string.settings_notifications_exceptions_add)) }
        addableChats.forEach { chat ->
            item(key = "exception-add-${chat.id.value}") {
                val presenceNow = rememberPeerStatusNow(chat.peerStatus, chat.peerStatusAt)
                PeerPickerRow(
                    title = chat.title.ifBlank { chat.id.value.toString() },
                    subtitle = peerStatusLabel(chat.peerStatus, chat.peerStatusAt, presenceNow)
                        ?: chat.lastMessagePreview?.takeIf { it.isNotBlank() },
                    onClick = {
                        component.onNotification(NotificationsStore.Intent.AddException(chat.id.value))
                    },
                )
            }
        }
    }
}

private fun LazyListScope.globalRow(
    component: SettingsComponent,
    kind: String,
    titleRes: Int,
    settings: id.vern.zetagram.core.models.NotifySettings,
    now: Int,
    index: Int,
    last: Int,
    onOpenCategory: (String) -> Unit,
) {
    val enabled = settings.muteUntil <= now
    item {
        SettingsTile(
            icon = if (enabled) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff,
            title = stringResource(titleRes),
            iconColor = MaterialTheme.colorScheme.primary,
            position = position(index, last + 3),
            onClick = { onOpenCategory(kind) },
            sharedKey = navSettingsTitleKey("notifications:$kind"),
            trailingContent = {
                Switch(
                    colors = settingsSwitchColors(),
                    checked = enabled,
                    onCheckedChange = { component.onNotification(NotificationsStore.Intent.ToggleGlobal(kind, it)) },
                )
            },
        )
    }
}

private fun LazyListScope.switchValueRow(
    titleRes: Int,
    checked: Boolean,
    position: ItemPosition,
    onToggle: (Boolean) -> Unit,
) {
    item {
        SettingsTile(
            icon = Icons.Outlined.Notifications,
            title = stringResource(titleRes),
            iconColor = MaterialTheme.colorScheme.primary,
            position = position,
            onClick = { onToggle(!checked) },
            trailingContent = { Switch(checked = checked, onCheckedChange = null, colors = settingsSwitchColors()) },
        )
    }
}

@Composable
private fun FolderCardDivider() {
    Box(
        modifier = Modifier
            .padding(start = 72.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    )
}

@Composable
private fun FolderPrefRow(
    titleRes: Int,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    SettingsCardRow(
        icon = Icons.Outlined.Notifications,
        title = stringResource(titleRes),
        iconColor = MaterialTheme.colorScheme.primary,
        toggle = checked,
        onToggle = onToggle,
    )
}

private fun LazyListScope.switchRow(
    component: SettingsComponent,
    key: String,
    titleRes: Int,
    checked: Boolean,
    position: ItemPosition,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.Notifications,
) {
    item {
        SettingsTile(
            icon = icon,
            title = stringResource(titleRes),
            iconColor = MaterialTheme.colorScheme.primary,
            position = position,
            onClick = { component.onNotification(NotificationsStore.Intent.ToggleInApp(key, !checked)) },
            trailingContent = {
                Switch(checked = checked, onCheckedChange = null, colors = settingsSwitchColors())
            },
        )
    }
}

private fun position(index: Int, size: Int): ItemPosition = when {
    size <= 1 -> ItemPosition.STANDALONE
    index == 0 -> ItemPosition.TOP
    index == size - 1 -> ItemPosition.BOTTOM
    else -> ItemPosition.MIDDLE
}

/** Mute options offered per chat; [seconds] of 0 clears the mute and [Int.MAX_VALUE] mutes forever. */
private data class ChatMuteChoice(val labelRes: Int, val seconds: Int) {
    fun until(now: Int): Int = if (seconds == Int.MAX_VALUE) Int.MAX_VALUE
    else (now.toLong() + seconds).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

private val CHAT_MUTE_CHOICES = listOf(
    ChatMuteChoice(R.string.settings_notifications_mute_off, 0),
    ChatMuteChoice(R.string.settings_notifications_mute_1h, 3_600),
    ChatMuteChoice(R.string.settings_notifications_mute_8h, 8 * 3_600),
    ChatMuteChoice(R.string.settings_notifications_mute_1d, 24 * 3_600),
    ChatMuteChoice(R.string.settings_notifications_mute_1w, 7 * 24 * 3_600),
    ChatMuteChoice(R.string.settings_notifications_mute_forever, Int.MAX_VALUE),
)

/** Which chip represents the stored deadline, tolerant to the seconds that passed since it was set. */
private fun selectedMuteChoice(muteUntil: Int, now: Int): Int = when {
    muteUntil == Int.MAX_VALUE -> CHAT_MUTE_CHOICES.lastIndex
    muteUntil <= now -> 0
    muteUntil <= now + 2 * 3_600 -> 1
    muteUntil <= now + 16 * 3_600 -> 2
    muteUntil <= now + 3 * 24 * 3_600 -> 3
    else -> 4
}

@Composable
private fun chatModeSummary(mode: PeerNotificationMode?, serverMuted: Boolean): String {
    val now = (System.currentTimeMillis() / 1000L).toInt()
    val parts = buildList {
        if (serverMuted || mode?.isMuted(now) == true) add(stringResource(R.string.settings_notifications_chat_muted))
        if (mode != null && !mode.isDefault) {
            if (!mode.preview) add(stringResource(R.string.settings_notifications_chat_no_preview))
            if (!mode.sound) add(stringResource(R.string.settings_notifications_chat_no_sound))
            if (!mode.popup) add(stringResource(R.string.settings_notifications_chat_no_popup))
        }
    }
    return parts.ifEmpty { listOf(stringResource(R.string.settings_notifications_chat_default)) }.joinToString(" · ")
}

/**
 * Per-chat notification mode: previews, sound, popups and mute. Saved locally per peer, so it
 * applies on top of the server exception that put the chat on this screen. Reset clears both
 * the local mode and the server exception.
 */
@Composable
internal fun NotificationChatModeDialog(
    component: SettingsComponent,
    state: NotificationsStore.State,
    chatId: Long,
    onDismiss: () -> Unit,
) {
    val title = state.chatsById[chatId] ?: chatId.toString()
    val mode = state.peerModes[chatId] ?: PeerNotificationMode.Default
    val now = (System.currentTimeMillis() / 1000L).toInt()
    val selectedMute = selectedMuteChoice(mode.muteUntil, now)
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(modifier = Modifier.verticalScrollWithFadingEdges()) {
                modeSwitch(R.string.settings_notifications_preview, mode.preview) { value ->
                    component.onNotification(NotificationsStore.Intent.SetPeerMode(chatId, mode.copy(preview = value)))
                }
                modeSwitch(R.string.settings_notifications_sound, mode.sound) { value ->
                    component.onNotification(NotificationsStore.Intent.SetPeerMode(chatId, mode.copy(sound = value)))
                }
                modeSwitch(R.string.settings_notifications_popup, mode.popup) { value ->
                    component.onNotification(NotificationsStore.Intent.SetPeerMode(chatId, mode.copy(popup = value)))
                }
                modeSwitch(R.string.settings_notifications_chat_mentions, mode.mentions) { value ->
                    component.onNotification(
                        NotificationsStore.Intent.SetPeerMode(
                            chatId,
                            mode.copy(mentions = value)
                        )
                    )
                }
                modeSwitch(R.string.settings_notifications_pinned, mode.pinned) { value ->
                    component.onNotification(
                        NotificationsStore.Intent.SetPeerMode(
                            chatId,
                            mode.copy(pinned = value)
                        )
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                SettingsDropdownPlainRow(
                    title = stringResource(R.string.settings_notifications_chat_mute),
                    options = CHAT_MUTE_CHOICES.map { stringResource(it.labelRes) },
                    selectedIndex = selectedMute,
                    onSelect = { index ->
                        component.onNotification(
                            NotificationsStore.Intent.SetPeerMode(
                                chatId,
                                mode.copy(
                                    muteUntil = CHAT_MUTE_CHOICES[index].until(now),
                                ),
                            ),
                        )
                    },
                )
            }
        },
        confirmButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_notifications_chat_done))
            }
        },
        dismissButton = {
            SettingsSecondaryButton(
                onClick = {
                    component.onNotification(NotificationsStore.Intent.ClearPeerMode(chatId))
                    component.onNotification(NotificationsStore.Intent.ResetException(chatId))
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.settings_notifications_exceptions_reset))
            }
        },
    )
}

@Composable
private fun modeSwitch(labelRes: Int, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(labelRes), modifier = Modifier
            .weight(1f)
            .padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = settingsSwitchColors())
    }
}



@Composable
private fun NotificationSoundRow(
    component: SettingsComponent,
    kind: String,
    sound: String,
    soundUri: String?,
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.getParcelableExtra<Uri>(
                RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
            )
            component.onNotification(
                NotificationsStore.Intent.SetSoundUri(
                    kind,
                    uri?.toString()
                        ?: "none".takeIf { kind.startsWith("folder_") },
                ),
            )
            if (uri == null) {
                component.onNotification(NotificationsStore.Intent.SetSound(kind, "none"))
            }
        }
    }
    val customTitle = remember(soundUri) {
        soundUri?.let {
            runCatching {
                RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context)
            }.getOrNull()
        }
    }
    val soundOptions = listOf(
        stringResource(R.string.settings_notifications_sound_default),
        stringResource(R.string.settings_notifications_sound_none),
        customTitle ?: stringResource(R.string.settings_notifications_sound_custom),
    )
    SettingsDropdownTile(
        icon = Icons.AutoMirrored.Outlined.VolumeUp,
        iconColor = MaterialTheme.colorScheme.primary,
        title = stringResource(R.string.settings_notifications_sound),
        options = soundOptions,
        selectedIndex = when {
            sound == "none" -> 1
            customTitle != null -> 2
            else -> 0
        },
        onSelect = { index ->
            when (index) {
                0 -> {
                    component.onNotification(
                        NotificationsStore.Intent.SetSoundUri(kind, null),
                    )
                    component.onNotification(
                        NotificationsStore.Intent.SetSound(kind, "default"),
                    )
                }
                1 -> {
                    component.onNotification(
                        NotificationsStore.Intent.SetSoundUri(
                            kind,
                            "none".takeIf { kind.startsWith("folder_") },
                        ),
                    )
                    component.onNotification(
                        NotificationsStore.Intent.SetSound(kind, "none"),
                    )
                }
                else -> picker.launch(
                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(
                            RingtoneManager.EXTRA_RINGTONE_TYPE,
                            RingtoneManager.TYPE_NOTIFICATION,
                        )
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                        soundUri?.let {
                            putExtra(
                                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                Uri.parse(it),
                            )
                        }
                    },
                )
            }
        },
        position = ItemPosition.MIDDLE,
    )
}
