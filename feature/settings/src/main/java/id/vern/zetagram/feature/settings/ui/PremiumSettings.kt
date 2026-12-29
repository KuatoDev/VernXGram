package id.vern.zetagram.feature.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.models.PremiumLimit
import id.vern.zetagram.core.models.PremiumLimits
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.feature.settings.R

private const val LIMITS_URL = "https://limits.tginfo.me"

/**
 * Account tier as reported by the server (`Profile.isPremium`) next to the published
 * free/Premium limits. Display only: the server enforces every limit, so this page
 * cannot raise one.
 */
@Composable
internal fun PremiumSettings(
    isPremium: Boolean?,
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    SettingsPageList(innerPadding, modifier) {
        item(key = "premium-status") {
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
                onClick = null,
            )
        }
        item(key = "premium-limits-header") {
            SectionHeader(stringResource(R.string.settings_premium_limits))
        }
        val rows = listOf(
            R.string.settings_premium_limit_file to PremiumLimits.uploadFileBytes,
            R.string.settings_premium_limit_message to PremiumLimits.messageLength,
            R.string.settings_premium_limit_caption to PremiumLimits.captionLength,
            R.string.settings_premium_limit_bio to PremiumLimits.bioLength,
            R.string.settings_premium_limit_pinned to PremiumLimits.pinnedChats,
            R.string.settings_premium_limit_folders to PremiumLimits.folders,
            R.string.settings_premium_limit_folder_chats to PremiumLimits.chatsPerFolder,
            R.string.settings_premium_limit_joined to PremiumLimits.joinedChannelsAndGroups,
            R.string.settings_premium_limit_gifs to PremiumLimits.savedGifs,
            R.string.settings_premium_limit_usernames to PremiumLimits.publicUsernames,
        )
        rows.forEachIndexed { index, (titleRes, limit) ->
            item(key = "premium-limit-$titleRes") {
                LimitRow(
                    title = stringResource(titleRes),
                    limit = limit,
                    isPremium = isPremium,
                    position = when {
                        rows.size == 1 -> ItemPosition.STANDALONE
                        index == 0 -> ItemPosition.TOP
                        index == rows.lastIndex -> ItemPosition.BOTTOM
                        else -> ItemPosition.MIDDLE
                    },
                )
            }
        }
        item(key = "premium-note") {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_premium_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                SettingsTile(
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    title = stringResource(R.string.settings_premium_all_limits),
                    subtitle = LIMITS_URL,
                    iconColor = MaterialTheme.colorScheme.secondary,
                    position = ItemPosition.STANDALONE,
                    onClick = { uriHandler.openUri(LIMITS_URL) },
                )
            }
        }
    }
}

@Composable
private fun LimitRow(
    title: String,
    limit: PremiumLimit,
    isPremium: Boolean?,
    position: ItemPosition,
) {
    val free = formatLimit(limit.free)
    val premium = formatLimit(limit.premium)
    val subtitle = when (isPremium) {
        true -> stringResource(R.string.settings_premium_limit_premium_current, free, premium)
        false -> stringResource(R.string.settings_premium_limit_free_current, free, premium)
        null -> stringResource(R.string.settings_premium_limit_values, free, premium)
    }
    SettingsTile(
        icon = Icons.Outlined.WorkspacePremium,
        title = title,
        subtitle = subtitle,
        iconColor = MaterialTheme.colorScheme.tertiary,
        position = position,
        onClick = null,
    )
}

private fun formatLimit(value: Long): String {
    val gib = 1024L * 1024 * 1024
    return if (value >= gib && value % gib == 0L) "${value / gib} GB" else value.toString()
}
