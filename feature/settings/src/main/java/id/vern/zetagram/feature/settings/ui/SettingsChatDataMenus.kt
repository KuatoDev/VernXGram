package id.vern.zetagram.feature.settings.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Stream
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.common.AccountLocalSettings
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SettingsCard
import id.vern.zetagram.feature.settings.AccountStore
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.feature.settings.SettingsComponent
import id.vern.zetagram.feature.settings.SettingsPage

/**
 * Rows that belong to Chats / Data and Storage, not Account. They keep the
 * exact dialogs, launchers, and [AccountLocalSettings] writes they had on
 * the Account page; only the hosting page changed.
 */

private enum class ChatMenuDialog { ChatTheme, Night }

private enum class DataMenuDialog { KeepMedia, CallData }

/** Theme catalog, chat theme, and auto night rows inside the Color theme card. */
@Composable
internal fun ColorThemeMenuRows(component: SettingsComponent) {
    val state by component.account.collectAsStateWithLifecycle()
    val local by AccountLocalSettings.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<ChatMenuDialog?>(null) }
    val context = LocalContext.current

    LaunchedEffect(component) {
        AccountLocalSettings.install(context)
        component.onAccount(AccountStore.Intent.Refresh)
        component.onAccount(AccountStore.Intent.RefreshThemes)
    }

    SettingsCardDivider()
    AccountRow(
        icon = Icons.Outlined.Palette,
        title = stringResource(R.string.settings_theme_catalog),
        subtitle = stringResource(R.string.settings_theme_catalog_sub),
        onClick = { component.openPage(SettingsPage.Themes) },
    )
    SettingsCardDivider()
    AccountRow(
        icon = Icons.Outlined.Palette,
        title = stringResource(R.string.settings_chat_theme),
        subtitle = stringResource(R.string.settings_chat_theme_sub),
        onClick = { dialog = ChatMenuDialog.ChatTheme },
    )
    SettingsCardDivider()
    AccountRow(
        icon = Icons.Outlined.Bedtime,
        title = stringResource(R.string.settings_night_schedule),
        subtitle = if (local.nightSchedule) {
            "${formatMinutes(local.nightStartMinutes)}–" +
                formatMinutes(local.nightEndMinutes)
        } else {
            stringResource(R.string.settings_two_step_off)
        },
        onClick = { dialog = ChatMenuDialog.Night },
    )

    when (dialog) {
        null -> Unit
        ChatMenuDialog.ChatTheme -> ChatThemeDialog(
            component = component,
            state = state,
            onDismiss = { dialog = null },
        )
        ChatMenuDialog.Night -> NightDialog(
            local = local,
            onDismiss = { dialog = null },
        )
    }
}

/** Outcome of the chat theme flow, shown on Chats like it was on Account. */
@Composable
internal fun ChatMenuMessage(component: SettingsComponent) {
    val state by component.account.collectAsStateWithLifecycle()
    state.error?.let { error ->
        Text(
            text = error,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
    state.message?.let { message ->
        Text(
            text = accountMessageText(message),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clickable {
                    component.onAccount(AccountStore.Intent.DismissMessage)
                },
        )
    }
}

/** Language, in-app browser, animations, and large emoji card on Chats. */
@Composable
internal fun AppearanceMenuCard() {
    val local by AccountLocalSettings.state.collectAsStateWithLifecycle()
    var showLanguage by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(context) {
        AccountLocalSettings.install(context)
    }

    SettingsCard(position = ItemPosition.STANDALONE) {
        AccountRow(
            icon = Icons.Outlined.Language,
            title = stringResource(R.string.settings_language),
            subtitle = languageLabel(local.languageTag),
            onClick = { showLanguage = true },
        )
        AccountDivider()
        AccountSwitchRow(
            icon = Icons.Outlined.Web,
            title = stringResource(R.string.settings_in_app_browser),
            checked = local.inAppBrowser,
            onCheckedChange = AccountLocalSettings::setInAppBrowser,
        )
        AccountDivider()
        AccountSwitchRow(
            icon = Icons.Outlined.Animation,
            title = stringResource(R.string.settings_animations),
            checked = local.animations,
            onCheckedChange = AccountLocalSettings::setAnimations,
        )
        AccountDivider()
        AccountSwitchRow(
            icon = Icons.Outlined.EmojiEmotions,
            title = stringResource(R.string.settings_large_emoji),
            checked = local.largeEmoji,
            onCheckedChange = AccountLocalSettings::setLargeEmoji,
        )
    }

    if (showLanguage) {
        LanguageDialog(onDismiss = { showLanguage = false })
    }
}

/** Save to gallery, download folder, keep media, call data, streaming card. */
@Composable
internal fun DataStorageMenuCard() {
    val local by AccountLocalSettings.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<DataMenuDialog?>(null) }
    val context = LocalContext.current

    LaunchedEffect(context) {
        AccountLocalSettings.install(context)
    }

    // API 24-28 has no scoped-storage gallery insert: Save to gallery
    // needs WRITE_EXTERNAL_STORAGE, requested when the toggle turns on.
    // Denied leaves the toggle off instead of saved-but-not-applied.
    val galleryPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) AccountLocalSettings.setSaveToGallery(true)
    }
    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            AccountLocalSettings.setDownloadFolder(uri.toString())
        }
    }

    SettingsCard(position = ItemPosition.STANDALONE) {
        AccountSwitchRow(
            icon = Icons.Outlined.PhotoLibrary,
            title = stringResource(R.string.settings_save_to_gallery),
            checked = local.saveToGallery,
            onCheckedChange = { enabled ->
                val needsLegacyPermission = enabled &&
                    android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q &&
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                if (needsLegacyPermission) {
                    galleryPermissionLauncher.launch(
                        android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    )
                } else {
                    AccountLocalSettings.setSaveToGallery(enabled)
                }
            },
        )
        AccountDivider()
        AccountRow(
            icon = Icons.Outlined.Folder,
            title = stringResource(R.string.settings_download_folder),
            subtitle = downloadFolderLabel(local.downloadFolder)
                ?: stringResource(R.string.settings_download_folder_default),
            onClick = { folderLauncher.launch(null) },
        )
        AccountDivider()
        AccountRow(
            icon = Icons.Outlined.Storage,
            title = stringResource(R.string.settings_keep_media),
            subtitle = keepMediaLabel(local.keepMediaDays),
            onClick = { dialog = DataMenuDialog.KeepMedia },
        )
        AccountDivider()
        AccountRow(
            icon = Icons.Outlined.Call,
            title = stringResource(R.string.settings_call_data_usage),
            subtitle = callDataLabel(local.callDataUsage),
            onClick = { dialog = DataMenuDialog.CallData },
        )
        AccountDivider()
        AccountSwitchRow(
            icon = Icons.Outlined.Stream,
            title = stringResource(R.string.settings_streaming),
            checked = local.streaming,
            onCheckedChange = AccountLocalSettings::setStreaming,
        )
    }

    when (dialog) {
        null -> Unit
        DataMenuDialog.KeepMedia -> KeepMediaDialog(
            local = local,
            onDismiss = { dialog = null },
        )
        DataMenuDialog.CallData -> ChoiceDialog(
            title = stringResource(R.string.settings_call_data_usage),
            options = listOf("never", "wifi", "mobile", "always").map {
                it to callDataLabel(it)
            },
            selected = local.callDataUsage,
            onPick = {
                AccountLocalSettings.setCallDataUsage(it)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
    }
}
