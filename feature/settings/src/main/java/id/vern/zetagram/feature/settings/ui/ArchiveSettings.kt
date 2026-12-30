package id.vern.zetagram.feature.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.SwipeLeft
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.core.ui.ChatSwipeAction
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsDropdownTile
import id.vern.zetagram.core.ui.components.SettingsGroupGap
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.feature.settings.ArchiveSettingsStore
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.feature.settings.SettingsComponent

internal fun LazyListScope.archiveSettingsItems(
    component: SettingsComponent,
    isPremium: Boolean?,
) {
    item(key = "archive-settings-body") {
        ArchiveSettingsBody(component, isPremium)
    }
}

@Composable
private fun ArchiveSettingsBody(
    component: SettingsComponent,
    isPremium: Boolean?,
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
    // Telegram also unlocks this through the app config flag
    // `autoarchive_available`, which this client does not fetch, so the gate
    // here is Premium only. Hidden only for a known free account; unknown
    // status and an already-enabled value stay visible.
    val autoArchive = settings?.archiveAndMuteNewNoncontactPeers == true
    val autoArchiveVisible = showAutoArchive(isPremium, autoArchive)
    if (autoArchiveVisible) {
    SectionHeader(stringResource(R.string.settings_archive_section_noncontacts))
    ArchiveToggle(
        icon = Icons.Outlined.PersonOff,
        title = stringResource(R.string.settings_archive_autoarchive),
        subtitle = stringResource(
            if (autoArchiveVisible) {
                R.string.settings_archive_autoarchive_sub
            } else {
                R.string.settings_archive_autoarchive_premium_sub
            },
        ),
        checked = autoArchive,
        enabled = serverEnabled && autoArchiveVisible,
        position = ItemPosition.STANDALONE,
        onCheckedChange = {
            component.onArchiveSettings(
                ArchiveSettingsStore.Intent.SetArchiveAndMuteNewNoncontactPeers(it),
            )
        },
    )
    }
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
    val swipeActions = listOf(
        ChatSwipeAction.Archive to R.string.settings_swipe_archive,
        ChatSwipeAction.Read to R.string.settings_swipe_read,
        ChatSwipeAction.Pin to R.string.settings_swipe_pin,
        ChatSwipeAction.Reply to R.string.settings_swipe_reply,
    )
    SettingsDropdownTile(
        icon = Icons.Outlined.SwipeLeft,
        iconColor = MaterialTheme.colorScheme.primary,
        title = stringResource(R.string.settings_swipe_section),
        options = swipeActions.map { stringResource(it.second) },
        selectedIndex = swipeActions
            .indexOfFirst { it.first == appearance.chatSwipeAction }
            .coerceAtLeast(0),
        onSelect = { index ->
            AppearanceSettings.setChatSwipeAction(swipeActions[index].first)
        },
        subtitle = stringResource(R.string.settings_swipe_action_sub),
        position = ItemPosition.STANDALONE,
        modifier = Modifier.padding(top = SettingsGroupGap),
    )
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

/** Auto-archive hides only for a known free account; unknown never hides. */
internal fun showAutoArchive(isPremium: Boolean?, autoArchive: Boolean): Boolean =
    isPremium != false || autoArchive
