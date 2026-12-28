package org.monogram.feature.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MarkChatRead
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.SwipeLeft
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.monogram.core.ui.AppearanceSettings
import org.monogram.core.ui.ChatSwipeAction
import org.monogram.core.ui.components.ItemPosition
import org.monogram.core.ui.components.SectionHeader
import org.monogram.core.ui.components.SettingsTile
import org.monogram.feature.settings.ArchiveSettingsStore
import org.monogram.feature.settings.R
import org.monogram.feature.settings.SettingsComponent

internal fun LazyListScope.archiveSettingsItems(
    component: SettingsComponent,
    isPremium: Boolean,
) {
    item(key = "archive-settings-body") {
        ArchiveSettingsBody(component, isPremium)
    }
}

@Composable
private fun ArchiveSettingsBody(
    component: SettingsComponent,
    isPremium: Boolean,
) {
    val state by component.archiveSettings.collectAsStateWithLifecycle()
    val appearance by AppearanceSettings.state.collectAsStateWithLifecycle()
    LaunchedEffect(component) {
        component.onArchiveSettings(ArchiveSettingsStore.Intent.Refresh)
    }
    val settings = state.settings
    val serverEnabled = settings != null && !state.saving

    Column {
    SectionHeader(stringResource(R.string.settings_archive_section_unmuted))
    ArchiveToggle(
        icon = Icons.Outlined.NotificationsOff,
        title = stringResource(R.string.settings_archive_keep_unmuted),
        subtitle = stringResource(R.string.settings_archive_keep_unmuted_sub),
        checked = settings?.keepArchivedUnmuted == true,
        enabled = serverEnabled,
        position = ItemPosition.STANDALONE,
        onCheckedChange = {
            component.onArchiveSettings(ArchiveSettingsStore.Intent.SetKeepArchivedUnmuted(it))
        },
    )
    if (state.hasFolders) {
        SectionHeader(stringResource(R.string.settings_archive_section_folders))
        ArchiveToggle(
            icon = Icons.Outlined.Folder,
            title = stringResource(R.string.settings_archive_keep_folders),
            subtitle = stringResource(R.string.settings_archive_keep_folders_sub),
            checked = settings?.keepArchivedFolders == true,
            enabled = serverEnabled,
            position = ItemPosition.STANDALONE,
            onCheckedChange = {
                component.onArchiveSettings(ArchiveSettingsStore.Intent.SetKeepArchivedFolders(it))
            },
        )
    }
    SectionHeader(stringResource(R.string.settings_archive_section_noncontacts))
    // Telegram also unlocks this through the app config flag
    // `autoarchive_available`, which this client does not fetch, so the gate
    // here is Premium only. An already-enabled value can still be turned off.
    val autoArchive = settings?.archiveAndMuteNewNoncontactPeers == true
    ArchiveToggle(
        icon = Icons.Outlined.PersonOff,
        title = stringResource(R.string.settings_archive_autoarchive),
        subtitle = stringResource(
            if (isPremium || autoArchive) {
                R.string.settings_archive_autoarchive_sub
            } else {
                R.string.settings_archive_autoarchive_premium_sub
            },
        ),
        checked = autoArchive,
        enabled = serverEnabled && (isPremium || autoArchive),
        position = ItemPosition.STANDALONE,
        onCheckedChange = {
            component.onArchiveSettings(
                ArchiveSettingsStore.Intent.SetArchiveAndMuteNewNoncontactPeers(it),
            )
        },
    )
    SectionHeader(stringResource(R.string.settings_archive_section_local))
    ArchiveToggle(
        icon = Icons.Outlined.VisibilityOff,
        title = stringResource(R.string.settings_archive_hide),
        subtitle = stringResource(R.string.settings_archive_hide_sub),
        checked = appearance.hideArchive,
        enabled = true,
        position = ItemPosition.TOP,
        onCheckedChange = AppearanceSettings::setHideArchive,
    )
    ArchiveToggle(
        icon = Icons.Outlined.SwipeLeft,
        title = stringResource(R.string.settings_archive_no_unarchive_swipe),
        subtitle = stringResource(R.string.settings_archive_no_unarchive_swipe_sub),
        checked = appearance.doNotUnarchiveBySwipe,
        enabled = true,
        position = ItemPosition.BOTTOM,
        onCheckedChange = AppearanceSettings::setDoNotUnarchiveBySwipe,
    )
    SectionHeader(stringResource(R.string.settings_swipe_section))
    listOf(
        Triple(
            ChatSwipeAction.Archive,
            Icons.Outlined.Inventory2,
            R.string.settings_swipe_archive,
        ),
        Triple(
            ChatSwipeAction.Read,
            Icons.Outlined.MarkChatRead,
            R.string.settings_swipe_read,
        ),
        Triple(
            ChatSwipeAction.Pin,
            Icons.Outlined.PushPin,
            R.string.settings_swipe_pin,
        ),
        Triple(
            ChatSwipeAction.Reply,
            Icons.AutoMirrored.Outlined.Reply,
            R.string.settings_swipe_reply,
        ),
    ).forEachIndexed { index, (action, icon, labelRes) ->
        SettingsTile(
            icon = icon,
            title = stringResource(labelRes),
            subtitle = stringResource(R.string.settings_swipe_action_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = when (index) {
                0 -> ItemPosition.TOP
                3 -> ItemPosition.BOTTOM
                else -> ItemPosition.MIDDLE
            },
            onClick = { AppearanceSettings.setChatSwipeAction(action) },
            selected = appearance.chatSwipeAction == action,
        )
    }
    state.error?.let { error ->
        Text(
            text = stringResource(R.string.settings_archive_failed, error.message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
    state.loadError?.let { error ->
        Text(
            text = stringResource(R.string.settings_archive_load_failed, error.message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
    if ((state.loadError != null || state.foldersLoadFailed) && !state.loading) {
        SettingsSecondaryButton(
            onClick = {
                component.onArchiveSettings(ArchiveSettingsStore.Intent.Refresh)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            Text(stringResource(R.string.settings_archive_retry))
        }
    }
    if (settings == null && state.loadError == null) {
        Text(
            text = stringResource(R.string.settings_archive_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
    }
}

@Composable
private fun ArchiveToggle(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    position: ItemPosition,
    onCheckedChange: (Boolean) -> Unit,
) {
    SettingsTile(
        icon = icon,
        title = title,
        subtitle = subtitle,
        iconColor = MaterialTheme.colorScheme.primary,
        position = position,
        onClick = if (enabled) ({ onCheckedChange(!checked) }) else null,
        enabled = enabled,
        trailingContent = {
            Switch(
                colors = settingsSwitchColors(),
                checked = checked,
                onCheckedChange = if (enabled) onCheckedChange else null,
                enabled = enabled,
            )
        },
    )
}
