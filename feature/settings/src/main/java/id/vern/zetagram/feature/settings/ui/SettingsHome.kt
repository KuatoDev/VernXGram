package id.vern.zetagram.feature.settings.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Help
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ColorLens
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.common.CountryManager
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.ui.ImageCache
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.navSettingsTitleKey
import id.vern.zetagram.core.ui.components.settingsStagger
import id.vern.zetagram.core.ui.rememberCacheGeneration
import id.vern.zetagram.core.ui.rememberEnsuredFile
import id.vern.zetagram.core.ui.rememberStrippedPreview
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.feature.settings.SettingsAccountDetails
import id.vern.zetagram.feature.settings.SettingsComponent
import id.vern.zetagram.feature.settings.SettingsPage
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
    // Stagger indices follow the visual order below, headers included;
    // everything after the account tiles shifts by the account count.
    val accountCount = accountUserIds.size
    item(key = "settings-account-header") {
        androidx.compose.foundation.layout.Box(listItemMotion(animateAppearance = false, index = 0)) {
        AccountHeader(
            title = stateTitle,
            subtitle = stateSubtitle,
            avatarFile = avatarFile,
            previewBytes = avatarPreview,
            avatarPoster = avatarPoster,
            onClick = component::onOpenProfile,
        )
        }
    }
    item(key = "settings-section-account") { SectionHeader(stringResource(R.string.settings_section_account), modifier = listItemMotion(animateAppearance = false, index = 1)) }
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
                modifier = listItemMotion(animateAppearance = false, index = 2 + index),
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
            modifier = listItemMotion(animateAppearance = false, index = 2 + accountCount),
            icon = Icons.Outlined.Add,
            title = stringResource(R.string.settings_add_account),
            iconColor = MaterialTheme.colorScheme.primary,
            position = if (accountUserIds.isEmpty()) ItemPosition.STANDALONE else ItemPosition.BOTTOM,
            onClick = onAddAccount,
        )
    }
    // Premium feature doors stay hidden for a known free account; unknown
    // (profile not loaded yet) keeps them so a Premium user never loses them.
    // The Commerce row below is the subscribe path and always stays.
    item(key = "settings-section-premium") { SectionHeader(stringResource(R.string.settings_premium), modifier = listItemMotion(animateAppearance = false, index = 3 + accountCount)) }
    if (isPremium != false) {
    item(key = "settings-premium") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 4 + accountCount),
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
            position = ItemPosition.TOP,
            onClick = { onOpen(SettingsPage.Premium) },
            sharedKey = navSettingsTitleKey("premium"),
            trailingContent = { Chevron() },
        )
    }
    }
    item(key = "settings-commerce") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 5 + accountCount),
            icon = Icons.Outlined.WorkspacePremium,
            title = stringResource(R.string.settings_commerce),
            iconColor = MaterialTheme.colorScheme.primary,
            position = if (isPremium == false) ItemPosition.STANDALONE else ItemPosition.BOTTOM,
            onClick = { onOpen(SettingsPage.Commerce) },
            sharedKey = navSettingsTitleKey("commerce"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-section-settings") { SectionHeader(stringResource(R.string.settings_section_settings), modifier = listItemMotion(animateAppearance = false, index = 6 + accountCount)) }
    item(key = "settings-appearance") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 7 + accountCount),
            icon = Icons.Outlined.Palette,
            title = stringResource(R.string.settings_storage_chats),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.TOP,
            onClick = { onOpen(SettingsPage.Appearance) },
            sharedKey = navSettingsTitleKey("appearance"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-appearance-menu") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 8 + accountCount),
            icon = Icons.Outlined.ColorLens,
            title = stringResource(R.string.settings_appearance),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.AppearanceMenu) },
            sharedKey = navSettingsTitleKey("appearance-menu"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-folders") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 9 + accountCount),
            icon = Icons.Outlined.Folder,
            title = stringResource(R.string.settings_folders),
            iconColor = MaterialTheme.colorScheme.tertiary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Folders) },
            sharedKey = navSettingsTitleKey("folders"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-archive") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 10 + accountCount),
            icon = Icons.Outlined.Inventory2,
            title = stringResource(R.string.settings_archive),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Archive) },
            sharedKey = navSettingsTitleKey("archive"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-stickers-gifs") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 11 + accountCount),
            icon = Icons.Outlined.EmojiEmotions,
            title = stringResource(R.string.settings_stickers_gifs),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.StickersGifs) },
            sharedKey = navSettingsTitleKey("stickers-gifs"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-privacy") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 12 + accountCount),
            icon = Icons.Outlined.Lock,
            title = stringResource(R.string.settings_privacy),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Privacy) },
            sharedKey = navSettingsTitleKey("privacy"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-notifications") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 13 + accountCount),
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.settings_notifications),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Notifications) },
            sharedKey = navSettingsTitleKey("notifications"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-proxy") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 14 + accountCount),
            icon = Icons.Outlined.VpnKey,
            title = stringResource(R.string.settings_proxy),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Proxy) },
            sharedKey = navSettingsTitleKey("proxy"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-devices") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 15 + accountCount),
            icon = Icons.Outlined.Devices,
            title = stringResource(R.string.settings_devices),
            subtitle = devicesSubtitle?.let { count ->
                pluralStringResource(R.plurals.settings_devices_active_count, count, count)
            },
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Devices) },
            sharedKey = navSettingsTitleKey("devices"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-contacts") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 16 + accountCount),
            icon = Icons.Outlined.Contacts,
            title = stringResource(R.string.settings_contacts),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Contacts) },
            sharedKey = navSettingsTitleKey("contacts"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-data") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 17 + accountCount),
            icon = Icons.Outlined.Storage,
            title = stringResource(R.string.settings_data),
            iconColor = MaterialTheme.colorScheme.tertiary,
            position = ItemPosition.MIDDLE,
            onClick = { onOpen(SettingsPage.Data) },
            sharedKey = navSettingsTitleKey("data"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-account") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 18 + accountCount),
            icon = Icons.Outlined.ManageAccounts,
            title = stringResource(R.string.settings_account),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.BOTTOM,
            onClick = { onOpen(SettingsPage.Account) },
            sharedKey = navSettingsTitleKey("account"),
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-section-help") { SectionHeader(stringResource(R.string.settings_section_help), modifier = listItemMotion(animateAppearance = false, index = 19 + accountCount)) }
    item(key = "settings-faq") {
        val uri = LocalUriHandler.current
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 20 + accountCount),
            icon = Icons.AutoMirrored.Outlined.Help,
            title = stringResource(R.string.settings_faq),
            iconColor = MaterialTheme.colorScheme.secondary,
            position = ItemPosition.TOP,
            onClick = { uri.openUri("https://telegram.org/faq") },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-ask") {
        val uri = LocalUriHandler.current
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 21 + accountCount),
            icon = Icons.AutoMirrored.Outlined.Chat,
            title = stringResource(R.string.settings_ask),
            iconColor = MaterialTheme.colorScheme.primary,
            position = ItemPosition.BOTTOM,
            onClick = { uri.openUri("https://telegram.org/support") },
            trailingContent = { Chevron() },
        )
    }
    item(key = "settings-section-session") { SectionHeader(stringResource(R.string.settings_section_session), modifier = listItemMotion(animateAppearance = false, index = 22 + accountCount)) }
    item(key = "settings-logout") {
        SettingsTile(
            modifier = listItemMotion(animateAppearance = false, index = 23 + accountCount),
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
        modifier = Modifier.fillMaxWidth().settingsStagger(),
    ) {
        // Row spans the full card height with symmetric vertical padding, so
        // CenterVertically puts the chevron at the exact card center. The M3
        // ListItem used before top-aligns trailing content on multi-line rows.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PeerAvatar(
                title = title,
                size = 64.dp,
                imageFile = avatarFile,
                previewBytes = previewBytes,
                placeholder = avatarPoster,
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Chevron()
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
