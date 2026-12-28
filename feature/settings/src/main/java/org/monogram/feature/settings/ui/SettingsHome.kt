package org.monogram.feature.settings.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Help
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.monogram.core.common.CountryManager
import org.monogram.core.common.Outcome
import org.monogram.core.models.PeerId
import org.monogram.core.models.peerAvatarCacheKey
import org.monogram.core.ui.ImageCache
import org.monogram.core.ui.components.ItemPosition
import org.monogram.core.ui.components.PeerAvatar
import org.monogram.core.ui.components.SectionHeader
import org.monogram.core.ui.components.SettingsTile
import org.monogram.core.ui.rememberCacheGeneration
import org.monogram.core.ui.rememberEnsuredFile
import org.monogram.core.ui.rememberStrippedPreview
import org.monogram.feature.settings.R
import org.monogram.feature.settings.SettingsAccountDetails
import org.monogram.feature.settings.SettingsComponent
import org.monogram.feature.settings.SettingsPage
import java.io.File

internal fun LazyListScope.homeItems(
    component: SettingsComponent,
    stateTitle: String,
    stateSubtitle: String,
    avatarFile: File?,
    avatarPreview: ByteArray? = null,
    avatarPoster: Painter? = null,
    onOpen: (SettingsPage) -> Unit,
    onLogout: () -> Unit,
    loading: Boolean,
    devicesSubtitle: Int? = null,
    accountUserIds: List<Long> = emptyList(),
    accountDetails: Map<Long, SettingsAccountDetails> = emptyMap(),
    activeAccountUserId: Long? = null,
    accountNeedsSignInIds: Set<Long> = emptySet(),
    onRemoveAccount: (Long) -> Unit = {},
    onAddAccount: () -> Unit = {},
    isPremium: Boolean? = null,
) {
    item(key = "settings-account-header") {
        AccountHeader(
            title = stateTitle,
            subtitle = stateSubtitle,
            avatarFile = avatarFile,
            previewBytes = avatarPreview,
            avatarPoster = avatarPoster,
            onClick = component::onOpenProfile,
        )
    }
    item(key = "settings-section-account") { SectionHeader(stringResource(R.string.settings_section_account)) }
    accountUserIds.forEachIndexed { index, userId ->
        item(key = "settings-account-$userId") {
            val active = userId == activeAccountUserId
            val details = accountDetails[userId]
            val title = if (active) {
                stateTitle
            } else {
                details?.title?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.settings_account)
            }
            val identifier = if (active) {
                stateSubtitle.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }
            } else {
                profileSubtitle(details?.username, details?.phone, loaded = true).lineSequence()
                    .firstOrNull()?.takeIf { it.isNotBlank() }
            }
            SettingsTile(
                icon = Icons.Outlined.AccountCircle,
                title = title,
                leadingContent = {
                    if (active) {
                        PeerAvatar(
                            title = title,
                            size = 40.dp,
                            imageFile = avatarFile,
                            previewBytes = avatarPreview,
                            placeholder = avatarPoster,
                        )
                    } else {
                        SettingsAccountAvatar(
                            userId,
                            title,
                            details,
                            userId !in accountNeedsSignInIds,
                        )
                    }
                },
                subtitle = if (userId in accountNeedsSignInIds) {
                    stringResource(R.string.settings_account_sign_in_required)
                } else {
                    identifier
                },
                iconColor = MaterialTheme.colorScheme.primary,
                position = if (index == 0) ItemPosition.TOP else ItemPosition.MIDDLE,
                selected = active,
                titleColor = if (active) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                onClick = { if (!active) component.switchAccount(userId) },
                onLongClick = if (accountUserIds.size > 1) {
                    { onRemoveAccount(userId) }
                } else {
                    null
                },
                onLongClickLabel = stringResource(R.string.settings_remove_account),
                trailingContent = {},
            )
        }
    }
    item(key = "settings-add-account") {
        SettingsTile(
            icon = Icons.Outlined.Add,
            title = stringResource(R.string.settings_add_account),
            iconColor = MaterialTheme.colorScheme.primary,
            position = if (accountUserIds.isEmpty()) ItemPosition.STANDALONE else ItemPosition.BOTTOM,
            onClick = onAddAccount,
        )
    }
    item(key = "settings-section-premium") { SectionHeader(stringResource(R.string.settings_premium)) }
    item(key = "settings-premium") {
        SettingsTile(
            icon = Icons.Outlined.WorkspacePremium,
            title = stringResource(R.string.settings_premium),
            subtitle = stringResource(
                when (isPremium) {
                    true -> R.string.settings_premium_active
                    false -> R.string.settings_premium_inactive
                    null -> R.string.settings_premium_unknown
                },
            ),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.STANDALONE,
            onClick = { onOpen(SettingsPage.Premium) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-commerce") {
        SettingsTile(
            icon = Icons.Outlined.WorkspacePremium,
            title = stringResource(R.string.settings_commerce),
            subtitle = stringResource(R.string.settings_commerce_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.STANDALONE,
            onClick = { onOpen(SettingsPage.Commerce) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-section-settings") { SectionHeader(stringResource(R.string.settings_section_settings)) }
    item(key = "settings-appearance") {
        SettingsTile(
            icon = Icons.Outlined.Palette,
            title = stringResource(R.string.settings_storage_chats),
            subtitle = stringResource(R.string.settings_chat_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.TOP,
            onClick = { onOpen(SettingsPage.Appearance) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-folders") {
        SettingsTile(
            icon = Icons.Outlined.Folder,
            title = stringResource(R.string.settings_folders),
            subtitle = stringResource(R.string.settings_folders_sub),
            iconColor = MaterialTheme.colorScheme.tertiary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Folders) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-archive") {
        SettingsTile(
            icon = Icons.Outlined.Inventory2,
            title = stringResource(R.string.settings_archive),
            subtitle = stringResource(R.string.settings_archive_sub),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Archive) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-stickers-gifs") {
        SettingsTile(
            icon = Icons.Outlined.EmojiEmotions,
            title = stringResource(R.string.settings_stickers_gifs),
            subtitle = stringResource(R.string.settings_stickers_gifs_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.StickersGifs) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-privacy") {
        SettingsTile(
            icon = Icons.Outlined.Lock,
            title = stringResource(R.string.settings_privacy),
            subtitle = stringResource(R.string.settings_privacy_page_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Privacy) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-notifications") {
        SettingsTile(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.settings_notifications),
            subtitle = stringResource(R.string.settings_notifications_sub),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Notifications) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-proxy") {
        SettingsTile(
            icon = Icons.Outlined.VpnKey,
            title = stringResource(R.string.settings_proxy),
            subtitle = stringResource(R.string.settings_proxy_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Proxy) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-devices") {
        SettingsTile(
            icon = Icons.Outlined.Devices,
            title = stringResource(R.string.settings_devices),
            subtitle = devicesSubtitle?.let { count ->
                pluralStringResource(R.plurals.settings_devices_active_count, count, count)
            } ?: stringResource(R.string.settings_devices_sub),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Devices) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-contacts") {
        SettingsTile(
            icon = Icons.Outlined.Contacts,
            title = stringResource(R.string.settings_contacts),
            subtitle = stringResource(R.string.settings_contacts_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Contacts) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-data") {
        SettingsTile(
            icon = Icons.Outlined.Storage,
            title = stringResource(R.string.settings_data),
            subtitle = stringResource(R.string.settings_data_sub),
            iconColor = MaterialTheme.colorScheme.tertiary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Data) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-account") {
        SettingsTile(
            icon = Icons.Outlined.ManageAccounts,
            title = stringResource(R.string.settings_account),
            subtitle = stringResource(R.string.settings_account_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.BOTTOM,
            onClick = { onOpen(SettingsPage.Account) },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-section-help") { SectionHeader(stringResource(R.string.settings_section_help)) }
    item(key = "settings-faq") {
        val uri = LocalUriHandler.current
        SettingsTile(
            icon = Icons.AutoMirrored.Outlined.Help,
            title = stringResource(R.string.settings_faq),
            subtitle = stringResource(R.string.settings_faq_sub),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.TOP,
            onClick = { uri.openUri("https://telegram.org/faq") },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-ask") {
        val uri = LocalUriHandler.current
        SettingsTile(
            icon = Icons.AutoMirrored.Outlined.Chat,
            title = stringResource(R.string.settings_ask),
            subtitle = stringResource(R.string.settings_ask_sub),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.BOTTOM,
            onClick = { uri.openUri("https://telegram.org/support") },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-section-session") { SectionHeader(stringResource(R.string.settings_section_session)) }
    item(key = "settings-logout") {
        SettingsTile(
            icon = Icons.AutoMirrored.Outlined.Logout,
            title = stringResource(R.string.settings_logout),
            iconColor = MaterialTheme.colorScheme.error,
            titleColor = MaterialTheme.colorScheme.error,
            position = ItemPosition.STANDALONE,
            enabled = !loading,
            onClick = onLogout,
        )
    }
}

@Composable
private fun SettingsAccountAvatar(
    userId: Long,
    title: String,
    details: SettingsAccountDetails?,
    canDownload: Boolean,
) {
    val repo = details?.mediaRepository
    if (repo == null) {
        PeerAvatar(title = title, size = 40.dp)
        return
    }
    val peerId = remember(userId) { PeerId(userId) }
    val avatarCacheKey = peerAvatarCacheKey(peerId, details.avatarCacheKey)
    val generation = rememberCacheGeneration(
        remember(repo, avatarCacheKey) { repo.cacheGeneration(avatarCacheKey) },
    )
    val identity = Triple(repo, userId, avatarCacheKey)
    val file = rememberEnsuredFile(
        generation = generation,
        identity = identity,
        resolve = { repo.cachedFile(avatarCacheKey) },
        ensure = {
            when (val result = repo.ensureLocalAvatar(peerId, avatarCacheKey)) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> null
            }
        },
        demand = canDownload,
    )
    val preview = rememberStrippedPreview(
        identity = identity,
        demand = file == null && details.avatarCacheKey != null,
    ) { repo.peerInlineThumbJpeg(peerId, avatarCacheKey) }
    ImageCache.AccountScope(repo.cacheRoot) {
        PeerAvatar(title = title, size = 40.dp, imageFile = file, previewBytes = preview)
    }
}

@Composable
private fun Chevron() {
    Icon(
        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AccountHeader(
    title: String,
    subtitle: String,
    avatarFile: File?,
    previewBytes: ByteArray?,
    avatarPoster: Painter?,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        ListItem(
            supportingContent = subtitle.takeIf { it.isNotBlank() }?.let {
                {
                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            leadingContent = {
                PeerAvatar(
                    title = title,
                    size = 64.dp,
                    imageFile = avatarFile,
                    previewBytes = previewBytes,
                    placeholder = avatarPoster,
                )
            },
            trailingContent = { Chevron() },
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            colors = ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
        }
    }
}

// The signed-in account has no presence to show: Telegram reports its own status too.
@Composable
internal fun profileSubtitle(
    username: String?,
    phone: String?,
    loaded: Boolean,
): String {
    val handle = username?.takeIf { it.isNotBlank() }?.let { "@$it" }
    val number = remember(phone) { phone?.takeIf { it.isNotBlank() }?.let(::displayPhone) }
    return when {
        handle != null && number != null -> "$handle\n$number"
        handle != null -> handle
        number != null -> number
        loaded -> ""
        else -> stringResource(R.string.settings_account_loading)
    }
}

private fun displayPhone(raw: String): String {
    val trimmed = raw.trim()
    val international = runCatching { CountryManager.formatPhoneNumber(trimmed) }.getOrNull()
        ?.takeIf { it.isNotBlank() && it != trimmed }
    if (international != null) return international
    val withPlus = if (trimmed.startsWith("+")) trimmed else "+${trimmed.filter { it.isDigit() }}"
    return runCatching { CountryManager.formatPhoneNumber(withPlus) }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: withPlus
}
