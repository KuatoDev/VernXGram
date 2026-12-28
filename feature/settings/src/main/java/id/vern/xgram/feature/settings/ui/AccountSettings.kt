package id.vern.xgram.feature.settings.ui

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Stream
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.xgram.core.common.AccountLocalSettings
import id.vern.xgram.core.models.Chat
import id.vern.xgram.core.models.PeerId
import id.vern.xgram.core.ui.components.AppAlertDialog
import id.vern.xgram.core.ui.R as CoreR
import id.vern.xgram.core.ui.components.PeerPickerRow
import id.vern.xgram.core.ui.components.PeerPickerSheet
import id.vern.xgram.core.ui.components.peerStatusLabel
import id.vern.xgram.core.ui.components.rememberPeerStatusNow
import id.vern.xgram.core.ui.components.ItemPosition
import id.vern.xgram.core.ui.components.SectionHeader
import id.vern.xgram.core.ui.components.SettingsCard
import id.vern.xgram.core.ui.components.SettingsCardRow
import id.vern.xgram.core.ui.qr.QrCode
import id.vern.xgram.feature.settings.AccountStore
import id.vern.xgram.feature.settings.R
import id.vern.xgram.feature.settings.SettingsComponent

private enum class AccountDialog {
    Qr, TwoStep, Passcode, Delete, Phone, Language, Night, Ttl, ChatTheme,
    InviteQr, Import, Export, KeepMedia, CallData,
}

@Composable
internal fun AccountSettings(
    component: SettingsComponent,
    innerPadding: PaddingValues,
    username: String?,
    phone: String?,
) {
    val state by component.account.collectAsStateWithLifecycle()
    val local by AccountLocalSettings.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(component) {
        AccountLocalSettings.install(context)
        component.onAccount(AccountStore.Intent.Refresh)
        component.onAccount(AccountStore.Intent.RefreshThemes)
    }

    val exportFailedText = stringResource(R.string.settings_export_failed)
    val importFailedText = stringResource(R.string.settings_import_file_failed)
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        val json = state.exportJson
        val truncated = state.exportTruncated
        if (uri == null || json == null) {
            component.onAccount(AccountStore.Intent.ClearExport)
        } else {
            scope.launch {
                val written = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: error("no output stream")
                        stream.use { it.write(json.toByteArray()) }
                    }.isSuccess
                }
                component.onAccount(AccountStore.Intent.ClearExport)
                if (written) {
                    component.onAccount(
                        AccountStore.Intent.LocalMessage(
                            if (truncated) "data_exported_truncated" else "data_exported",
                        ),
                    )
                } else {
                    component.onAccount(AccountStore.Intent.LocalError(exportFailedText))
                }
            }
        }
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
    var importChat by remember { mutableStateOf<Chat?>(null) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val chat = importChat
        if (uri != null && chat != null) {
            scope.launch {
                val file = withContext(Dispatchers.IO) {
                    val target = File.createTempFile(
                        "history-import-",
                        ".txt",
                        context.cacheDir,
                    )
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            target.outputStream().use { input.copyTo(it) }
                        } ?: error("unreadable")
                        target
                    }.getOrElse {
                        target.delete()
                        null
                    }
                }
                if (file != null) {
                    component.onAccount(
                        AccountStore.Intent.ImportHistory(chat.id, file.absolutePath),
                    )
                } else {
                    component.onAccount(AccountStore.Intent.LocalError(importFailedText))
                }
            }
        }
        importChat = null
    }

    SettingsPageList(innerPadding) {
        if (state.loading) {
            item(key = "account-loading") {
                Box(
                    Modifier.fillMaxWidth().padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            }
        }
        state.error?.let { error ->
            item(key = "account-error") {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        state.message?.let { message ->
            item(key = "account-message") {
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

        item(key = "account-section-profile") {
            SectionHeader(stringResource(R.string.settings_account_section_profile))
        }
        item(key = "account-qr") {
            SettingsCard(position = ItemPosition.TOP) {
                AccountRow(
                    icon = Icons.Outlined.QrCode2,
                    title = stringResource(R.string.settings_account_qr),
                    subtitle = username?.let { "@$it" }
                        ?: stringResource(R.string.settings_account_qr_no_username),
                    onClick = { dialog = AccountDialog.Qr },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.QrCode2,
                    title = stringResource(R.string.settings_account_invite_qr),
                    subtitle = stringResource(R.string.settings_account_invite_qr_sub),
                    onClick = {
                        component.onAccount(AccountStore.Intent.ClearInvite)
                        dialog = AccountDialog.InviteQr
                    },
                )
            }
        }

        item(key = "account-section-security") {
            SectionHeader(stringResource(R.string.settings_account_section_security))
        }
        item(key = "account-security") {
            SettingsCard(position = ItemPosition.STANDALONE) {
                AccountRow(
                    icon = Icons.Outlined.Security,
                    title = stringResource(R.string.settings_two_step),
                    subtitle = when (state.twoStep?.hasPassword) {
                        true -> stringResource(R.string.settings_two_step_on)
                        false -> stringResource(R.string.settings_two_step_off)
                        null -> stringResource(R.string.settings_account_loading)
                    },
                    onClick = { dialog = AccountDialog.TwoStep },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.Lock,
                    title = stringResource(R.string.settings_passcode),
                    subtitle = stringResource(
                        if (local.hasPasscode) {
                            R.string.settings_two_step_on
                        } else {
                            R.string.settings_two_step_off
                        },
                    ),
                    onClick = { dialog = AccountDialog.Passcode },
                )
                if (local.hasPasscode) {
                    AccountDivider()
                    val autoLockValues = listOf(0, 1, 5, 15, 30, 60)
                    SettingsDropdownCardRow(
                        icon = Icons.Outlined.Timer,
                        iconColor = MaterialTheme.colorScheme.primary,
                        title = stringResource(R.string.settings_passcode_auto_lock),
                        options = autoLockValues.map { autoLockLabel(it) },
                        selectedIndex = autoLockValues
                            .indexOf(local.autoLockMinutes).coerceAtLeast(0),
                        onSelect = { index ->
                            AccountLocalSettings.setAutoLockMinutes(autoLockValues[index])
                        },
                    )
                    AccountDivider()
                    AccountSwitchRow(
                        icon = Icons.Outlined.Fingerprint,
                        title = stringResource(R.string.settings_passcode_fingerprint),
                        checked = local.fingerprintUnlock,
                        onCheckedChange = AccountLocalSettings::setFingerprintUnlock,
                    )
                }
                AccountDivider()
                AccountSwitchRow(
                    icon = Icons.Outlined.Screenshot,
                    title = stringResource(R.string.settings_screenshot_block),
                    checked = local.screenshotBlock,
                    onCheckedChange = AccountLocalSettings::setScreenshotBlock,
                )
                AccountDivider()
                AccountSwitchRow(
                    icon = Icons.Outlined.Keyboard,
                    title = stringResource(R.string.settings_incognito_keyboard),
                    checked = local.incognitoKeyboard,
                    onCheckedChange = AccountLocalSettings::setIncognitoKeyboard,
                )
            }
        }

        item(key = "account-section-account") {
            SectionHeader(stringResource(R.string.settings_account))
        }
        item(key = "account-account") {
            SettingsCard(position = ItemPosition.STANDALONE) {
                AccountRow(
                    icon = Icons.Outlined.Phone,
                    title = stringResource(R.string.settings_change_phone),
                    subtitle = phone ?: "",
                    onClick = { dialog = AccountDialog.Phone },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.Schedule,
                    title = stringResource(R.string.settings_account_ttl),
                    subtitle = state.ttlDays?.let { ttlLabel(it) }
                        ?: stringResource(R.string.settings_account_loading),
                    onClick = { dialog = AccountDialog.Ttl },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.Download,
                    title = stringResource(R.string.settings_export_data),
                    subtitle = stringResource(R.string.settings_export_data_sub),
                    onClick = { dialog = AccountDialog.Export },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.Upload,
                    title = stringResource(R.string.settings_import_history),
                    subtitle = stringResource(R.string.settings_import_history_sub),
                    onClick = { dialog = AccountDialog.Import },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.DeleteForever,
                    title = stringResource(R.string.settings_delete_account),
                    subtitle = stringResource(R.string.settings_delete_account_sub),
                    titleColor = MaterialTheme.colorScheme.error,
                    onClick = { dialog = AccountDialog.Delete },
                )
            }
        }

        item(key = "account-section-appearance") {
            SectionHeader(stringResource(R.string.settings_theme))
        }
        item(key = "account-appearance") {
            SettingsCard(position = ItemPosition.STANDALONE) {
                AccountRow(
                    icon = Icons.Outlined.Palette,
                    title = stringResource(R.string.settings_theme_catalog),
                    subtitle = stringResource(R.string.settings_theme_catalog_sub),
                    onClick = { component.openPage(id.vern.xgram.feature.settings.SettingsPage.Themes) },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.Palette,
                    title = stringResource(R.string.settings_chat_theme),
                    subtitle = stringResource(R.string.settings_chat_theme_sub),
                    onClick = { dialog = AccountDialog.ChatTheme },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.Language,
                    title = stringResource(R.string.settings_language),
                    subtitle = languageLabel(local.languageTag),
                    onClick = { dialog = AccountDialog.Language },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.Bedtime,
                    title = stringResource(R.string.settings_night_schedule),
                    subtitle = if (local.nightSchedule) {
                        "${formatMinutes(local.nightStartMinutes)}–" +
                            formatMinutes(local.nightEndMinutes)
                    } else {
                        stringResource(R.string.settings_two_step_off)
                    },
                    onClick = { dialog = AccountDialog.Night },
                )
                AccountDivider()
                AccountSwitchRow(
                    icon = Icons.Outlined.Web,
                    title = stringResource(R.string.settings_in_app_browser),
                    checked = local.inAppBrowser,
                    onCheckedChange = AccountLocalSettings::setInAppBrowser,
                )
            }
        }

        item(key = "account-section-data") {
            SectionHeader(stringResource(R.string.settings_data))
        }
        item(key = "account-data") {
            SettingsCard(position = ItemPosition.STANDALONE) {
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
                AccountDivider()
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
                    onClick = { dialog = AccountDialog.KeepMedia },
                )
                AccountDivider()
                AccountRow(
                    icon = Icons.Outlined.Call,
                    title = stringResource(R.string.settings_call_data_usage),
                    subtitle = callDataLabel(local.callDataUsage),
                    onClick = { dialog = AccountDialog.CallData },
                )
                AccountDivider()
                AccountSwitchRow(
                    icon = Icons.Outlined.Stream,
                    title = stringResource(R.string.settings_streaming),
                    checked = local.streaming,
                    onCheckedChange = AccountLocalSettings::setStreaming,
                )
            }
        }
    }

    when (dialog) {
        null -> Unit
        AccountDialog.Qr -> QrDialog(
            title = stringResource(R.string.settings_account_qr),
            link = username?.let { "https://t.me/$it" },
            emptyText = stringResource(R.string.settings_account_qr_no_username),
            onDismiss = { dialog = null },
        )
        AccountDialog.InviteQr -> InviteQrDialog(
            chats = state.chats.filter { it.isGroup || it.isChannel },
            incomplete = state.chatsIncomplete,
            inviteLink = state.inviteLink,
            needsCreate = state.inviteNeedsCreate != null,
            onPick = { chat ->
                component.onAccount(AccountStore.Intent.ExportInvite(chat.id))
            },
            onCreateConfirmed = {
                state.inviteNeedsCreate?.let { chatId ->
                    component.onAccount(AccountStore.Intent.CreateInviteConfirmed(chatId))
                }
            },
            onDismiss = {
                component.onAccount(AccountStore.Intent.ClearInvite)
                dialog = null
            },
        )
        AccountDialog.TwoStep -> TwoStepDialog(
            component = component,
            state = state,
            onDismiss = { dialog = null },
        )
        AccountDialog.Passcode -> PasscodeDialog(
            hasPasscode = local.hasPasscode,
            onDismiss = { dialog = null },
        )
        AccountDialog.Delete -> DeleteAccountDialog(
            component = component,
            hasPassword = state.twoStep?.hasPassword == true,
            onDismiss = { dialog = null },
        )
        AccountDialog.Phone -> ChangePhoneDialog(
            component = component,
            codeSent = state.changePhoneHash != null,
            onDismiss = { dialog = null },
        )
        AccountDialog.Language -> LanguageDialog(onDismiss = { dialog = null })
        AccountDialog.Night -> NightDialog(
            local = local,
            onDismiss = { dialog = null },
        )
        AccountDialog.Ttl -> TtlDialog(
            currentDays = state.ttlDays,
            onConfirm = {
                component.onAccount(AccountStore.Intent.SetTtlDays(it))
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        AccountDialog.ChatTheme -> ChatThemeDialog(
            component = component,
            state = state,
            onDismiss = { dialog = null },
        )
        AccountDialog.Import -> ChatPickerDialog(
            title = stringResource(R.string.settings_import_history),
            chats = state.chats,
            incomplete = state.chatsIncomplete,
            onPick = { chat ->
                importChat = chat
                dialog = null
                importLauncher.launch(arrayOf("text/plain", "text/*"))
            },
            onDismiss = { dialog = null },
        )
        AccountDialog.Export -> ChatPickerDialog(
            title = stringResource(R.string.settings_export_data),
            chats = state.chats,
            incomplete = state.chatsIncomplete,
            onPick = { chat ->
                component.onAccount(AccountStore.Intent.ExportData(chat.id))
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        AccountDialog.KeepMedia -> KeepMediaDialog(
            local = local,
            onDismiss = { dialog = null },
        )
        AccountDialog.CallData -> ChoiceDialog(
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

    LaunchedEffect(state.exportJson) {
        if (state.exportJson != null) {
            exportLauncher.launch("vernxgram-export.json")
        }
    }
    if (state.accountDeleted) {
        LaunchedEffect(Unit) { component.onLogout() }
    }
}

@Composable
internal fun accountMessageText(message: String): String = stringResource(
    when (message) {
        "two_step_updated" -> R.string.settings_two_step_updated
        "account_deleted" -> R.string.settings_account_deleted
        "ttl_updated" -> R.string.settings_ttl_updated
        "change_phone_code_sent" -> R.string.settings_change_phone_code_sent
        "phone_changed" -> R.string.settings_phone_changed
        "theme_installed" -> R.string.settings_theme_installed
        "theme_saved" -> R.string.settings_theme_saved
        "theme_unsaved" -> R.string.settings_theme_unsaved
        "theme_created" -> R.string.settings_theme_created
        "chat_theme_set" -> R.string.settings_chat_theme_set
        "chat_wallpaper_set" -> R.string.settings_chat_wallpaper_set
        "history_imported" -> R.string.settings_history_imported
        "data_exported" -> R.string.settings_data_exported
        "data_exported_truncated" -> R.string.settings_data_exported_truncated
        else -> R.string.settings_account_done
    },
)

@Composable
private fun AccountRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    SettingsCardRow(
        icon = icon,
        iconColor = MaterialTheme.colorScheme.primary,
        title = title,
        subtitle = subtitle,
        titleColor = titleColor,
        onClick = onClick,
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

@Composable
private fun AccountSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    SettingsCardRow(
        icon = icon,
        iconColor = MaterialTheme.colorScheme.primary,
        title = title,
        subtitle = subtitle,
        toggle = checked,
        onToggle = onCheckedChange,
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = settingsSwitchColors(),
            )
        },
    )
}

@Composable
private fun AccountDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 68.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    )
}

@Composable
internal fun QrImage(link: String, modifier: Modifier = Modifier) {
    val bitmap by produceState<Bitmap?>(null, link) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                QrCode.render(link, 512, android.graphics.Color.BLACK, android.graphics.Color.WHITE)
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = link,
            modifier = modifier.size(240.dp),
        )
    }
}

@Composable
private fun QrDialog(
    title: String,
    link: String?,
    emptyText: String,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (link == null) {
                    Text(emptyText)
                } else {
                    QrImage(link)
                    Spacer(Modifier.height(12.dp))
                    Text(link, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun InviteQrDialog(
    chats: List<Chat>,
    incomplete: Boolean,
    inviteLink: String?,
    needsCreate: Boolean,
    onPick: (Chat) -> Unit,
    onCreateConfirmed: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!needsCreate && inviteLink == null) {
        ChatPickerSheet(
            title = stringResource(R.string.settings_account_invite_qr),
            chats = chats,
            incomplete = incomplete,
            emptyText = stringResource(R.string.settings_account_invite_qr_empty),
            onPick = onPick,
            onDismiss = onDismiss,
        )
        return
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_account_invite_qr)) },
        text = {
            Column {
                if (needsCreate) {
                    Text(stringResource(R.string.settings_invite_create_confirm))
                    Spacer(Modifier.height(12.dp))
                    SettingsSecondaryButton(onClick = onCreateConfirmed) {
                        Text(stringResource(R.string.settings_invite_create))
                    }
                } else if (inviteLink != null) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        QrImage(inviteLink)
                        Spacer(Modifier.height(12.dp))
                        Text(inviteLink, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

/**
 * Searchable, paged chat picker sheet: search covers every chat, the list
 * shows one page at a time and says how many more remain instead of
 * silently truncating at the first page.
 */
@Composable
internal fun ChatPickerSheet(
    title: String,
    chats: List<Chat>,
    incomplete: Boolean = false,
    emptyText: String,
    onPick: (Chat) -> Unit,
    onDismiss: () -> Unit,
    header: @Composable (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var visible by remember { mutableIntStateOf(50) }
    val filtered = if (query.isBlank()) {
        chats
    } else {
        chats.filter { it.title.contains(query, ignoreCase = true) }
    }
    PeerPickerSheet(
        title = title,
        onDismiss = onDismiss,
        query = query,
        onQueryChange = {
            query = it
            visible = 50
        },
        searchPlaceholder = stringResource(R.string.settings_picker_search),
        searchCloseLabel = stringResource(CoreR.string.search_close),
        header = {
            header?.invoke()
            if (incomplete) {
                Text(
                    stringResource(R.string.settings_picker_incomplete),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        },
        footer = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    ) {
        if (filtered.isEmpty()) {
            item(key = "chat-picker-empty") {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
        } else {
            items(
                filtered.take(visible),
                key = { chat -> chat.id.value },
                contentType = { "chat" },
            ) { chat ->
                val presenceNow = rememberPeerStatusNow(chat.peerStatus, chat.peerStatusAt)
                PeerPickerRow(
                    title = chat.title,
                    subtitle = peerStatusLabel(chat.peerStatus, chat.peerStatusAt, presenceNow)
                        ?: chat.lastMessagePreview?.takeIf { it.isNotBlank() },
                    onClick = { onPick(chat) },
                )
            }
            if (filtered.size > visible) {
                item(key = "picker-more") {
                    TextButton(
                        onClick = { visible += 50 },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(
                                R.string.settings_picker_more,
                                filtered.size - visible,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChatPickerDialog(
    title: String,
    chats: List<Chat>,
    incomplete: Boolean = false,
    onPick: (Chat) -> Unit,
    onDismiss: () -> Unit,
) {
    ChatPickerSheet(
        title = title,
        chats = chats,
        incomplete = incomplete,
        emptyText = stringResource(R.string.settings_account_no_chats),
        onPick = onPick,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(value) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (value == selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (value == selected) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TtlDialog(
    currentDays: Int?,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by remember(currentDays) { mutableStateOf<Int?>(null) }
    val pending = picked
    if (pending != null) {
        AppAlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(stringResource(R.string.settings_account_ttl)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_account_ttl_confirm,
                        ttlLabel(pending),
                    ),
                )
            },
            confirmButton = {
                SettingsSecondaryButton(onClick = { onConfirm(pending) }) {
                    Text(stringResource(R.string.settings_account_save))
                }
            },
            dismissButton = {
                SettingsSecondaryButton(onClick = { picked = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
        return
    }
    ChoiceDialog(
        title = stringResource(R.string.settings_account_ttl),
        options = listOf(30, 90, 180, 365, 548, 730).map { it to ttlLabel(it) },
        selected = currentDays ?: 0,
        onPick = { picked = it },
        onDismiss = onDismiss,
    )
}

@Composable
private fun TwoStepDialog(
    component: SettingsComponent,
    state: AccountStore.State,
    onDismiss: () -> Unit,
) {
    val hasPassword = state.twoStep?.hasPassword == true
    var current by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var hint by remember(state.twoStep?.hint) { mutableStateOf(state.twoStep?.hint.orEmpty()) }
    var email by remember(state.twoStepEmail) { mutableStateOf(state.twoStepEmail.orEmpty()) }
    var remove by remember { mutableStateOf(false) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_two_step)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.twoStep?.emailUnconfirmedPattern?.let {
                    Text(
                        stringResource(R.string.settings_two_step_email_unconfirmed, it),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (hasPassword) {
                    PasswordField(
                        current,
                        { current = it },
                        stringResource(R.string.settings_two_step_current),
                    )
                }
                if (!remove) {
                    PasswordField(
                        newPassword,
                        { newPassword = it },
                        stringResource(
                            if (hasPassword) {
                                R.string.settings_two_step_new
                            } else {
                                R.string.settings_two_step_set
                            },
                        ),
                    )
                    if (newPassword.isNotBlank()) {
                        PasswordField(
                            confirmPassword,
                            { confirmPassword = it },
                            stringResource(R.string.settings_two_step_confirm),
                        )
                        if (confirmPassword.isNotEmpty() &&
                            confirmPassword != newPassword
                        ) {
                            Text(
                                stringResource(R.string.settings_passcode_mismatch),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = hint,
                        onValueChange = { hint = it },
                        label = { Text(stringResource(R.string.settings_two_step_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(stringResource(R.string.settings_two_step_email)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (hasPassword && state.twoStepEmail == null) {
                        SettingsSecondaryButton(
                            onClick = {
                                component.onAccount(
                                    AccountStore.Intent.LoadTwoStepEmail(current),
                                )
                            },
                            enabled = current.isNotEmpty(),
                        ) {
                            Text(stringResource(R.string.settings_two_step_email_load))
                        }
                    }
                }
                if (hasPassword) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.settings_two_step_remove),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.error,
                        )
                        Switch(
                            checked = remove,
                            onCheckedChange = { remove = it },
                            colors = settingsSwitchColors(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(
                onClick = {
                    component.onAccount(
                        AccountStore.Intent.UpdateTwoStep(
                            currentPassword = current.ifBlank { null },
                            newPassword = when {
                                remove -> ""
                                newPassword.isNotBlank() -> newPassword
                                // Hint-only change: the TL flag group ties
                                // hint to a password write, so re-send the
                                // current password with the new hint.
                                hasPassword &&
                                    hint != state.twoStep?.hint.orEmpty() -> current
                                else -> null
                            },
                            hint = hint,
                            email = email.takeIf { it.isNotBlank() && !remove },
                        ),
                    )
                    onDismiss()
                },
                enabled = (!hasPassword || current.isNotEmpty()) &&
                    (newPassword.isBlank() || confirmPassword == newPassword) &&
                    (remove || newPassword.isNotBlank() || email.isNotBlank() ||
                        (hasPassword && hint != state.twoStep?.hint.orEmpty())),
            ) {
                Text(stringResource(R.string.settings_account_save))
            }
        },
        dismissButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun PasscodeDialog(hasPasscode: Boolean, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var passcode by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var remove by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_passcode)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (hasPasscode && !remove) {
                    PasswordField(
                        current,
                        { current = it.filter(Char::isDigit) },
                        stringResource(R.string.settings_passcode_current),
                    )
                }
                if (!remove) {
                    PasswordField(
                        passcode,
                        { passcode = it.filter(Char::isDigit) },
                        stringResource(R.string.settings_passcode_new),
                    )
                    PasswordField(
                        confirm,
                        { confirm = it.filter(Char::isDigit) },
                        stringResource(R.string.settings_passcode_confirm),
                    )
                }
                if (error) {
                    Text(
                        stringResource(R.string.settings_passcode_mismatch),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (hasPasscode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.settings_passcode_remove),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.error,
                        )
                        Switch(
                            checked = remove,
                            onCheckedChange = { remove = it },
                            colors = settingsSwitchColors(),
                        )
                    }
                    if (remove) {
                        PasswordField(
                            passcode,
                            { passcode = it.filter(Char::isDigit) },
                            stringResource(R.string.settings_passcode_current),
                        )
                    }
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(
                onClick = {
                    scope.launch {
                        val ok = withContext(Dispatchers.Default) {
                            when {
                                remove ->
                                    AccountLocalSettings.verifyPasscode(
                                        passcode.toCharArray(),
                                    ) == AccountLocalSettings.VerifyResult.Success &&
                                        run {
                                            AccountLocalSettings.clearPasscode()
                                            true
                                        }
                                passcode.length < AccountLocalSettings.MIN_PASSCODE_LENGTH ||
                                    passcode != confirm -> false
                                hasPasscode &&
                                    AccountLocalSettings.verifyPasscode(
                                        current.toCharArray(),
                                    ) != AccountLocalSettings.VerifyResult.Success -> false
                                else -> AccountLocalSettings.setPasscode(passcode.toCharArray())
                            }
                        }
                        if (ok) onDismiss() else error = true
                    }
                },
            ) {
                Text(stringResource(R.string.settings_account_save))
            }
        },
        dismissButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun DeleteAccountDialog(
    component: SettingsComponent,
    hasPassword: Boolean,
    onDismiss: () -> Unit,
) {
    var reason by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmed by remember { mutableStateOf(false) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_delete_account)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.settings_delete_account_warning))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(stringResource(R.string.settings_delete_account_reason)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasPassword) {
                    PasswordField(
                        password,
                        { password = it },
                        stringResource(R.string.settings_two_step_current),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settings_delete_account_confirm),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = confirmed,
                        onCheckedChange = { confirmed = it },
                        colors = settingsSwitchColors(),
                    )
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(
                onClick = {
                    component.onAccount(
                        AccountStore.Intent.DeleteAccount(
                            reason = reason,
                            password = password.ifBlank { null },
                        ),
                    )
                    onDismiss()
                },
                enabled = confirmed && (!hasPassword || password.isNotEmpty()),
                contentColor = MaterialTheme.colorScheme.error,
            ) {
                Text(stringResource(R.string.settings_delete_account))
            }
        },
        dismissButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun ChangePhoneDialog(
    component: SettingsComponent,
    codeSent: Boolean,
    onDismiss: () -> Unit,
) {
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var confirmed by remember { mutableStateOf(false) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_change_phone)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(stringResource(R.string.settings_change_phone_new)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (codeSent) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.filter(Char::isDigit) },
                        label = { Text(stringResource(R.string.settings_change_phone_code)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.settings_change_phone_confirm),
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = confirmed,
                            onCheckedChange = { confirmed = it },
                            colors = settingsSwitchColors(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(
                onClick = {
                    if (!codeSent) {
                        component.onAccount(AccountStore.Intent.SendChangePhoneCode(phone))
                    } else {
                        component.onAccount(AccountStore.Intent.ChangePhone(phone, code))
                        onDismiss()
                    }
                },
                enabled = phone.isNotBlank() && (!codeSent || (code.isNotBlank() && confirmed)),
            ) {
                Text(
                    stringResource(
                        if (codeSent) {
                            R.string.settings_change_phone
                        } else {
                            R.string.settings_change_phone_send_code
                        },
                    ),
                )
            }
        },
        dismissButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun LanguageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val local by AccountLocalSettings.state.collectAsStateWithLifecycle()
    val languages = listOf(
        "" to stringResource(R.string.settings_language_system),
        "en" to "English",
        "es" to "Español",
        "hy" to "Հայերեն",
        "ja" to "日本語",
        "pt-BR" to "Português (Brasil)",
        "ru" to "Русский",
        "sk" to "Slovenčina",
        "tr" to "Türkçe",
        "uk" to "Українська",
        "zh" to "中文",
    )
    ChoiceDialog(
        title = stringResource(R.string.settings_language),
        options = languages,
        selected = local.languageTag,
        onPick = { tag ->
            AccountLocalSettings.setLanguageTag(tag)
            applyAppLanguage(context, tag)
            (context as? Activity)?.recreate()
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}

internal fun applyAppLanguage(context: android.content.Context, tag: String) {
    if (android.os.Build.VERSION.SDK_INT >= 33) {
        val manager = context.getSystemService(android.app.LocaleManager::class.java)
        manager?.applicationLocales = if (tag.isBlank()) {
            android.os.LocaleList.getEmptyLocaleList()
        } else {
            android.os.LocaleList.forLanguageTags(tag)
        }
    }
}

@Composable
private fun NightDialog(
    local: AccountLocalSettings.State,
    onDismiss: () -> Unit,
) {
    var enabled by remember { mutableStateOf(local.nightSchedule) }
    var start by remember { mutableStateOf(formatMinutes(local.nightStartMinutes)) }
    var end by remember { mutableStateOf(formatMinutes(local.nightEndMinutes)) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_night_schedule)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settings_night_schedule),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = settingsSwitchColors(),
                    )
                }
                OutlinedTextField(
                    value = start,
                    onValueChange = { start = it },
                    label = { Text(stringResource(R.string.settings_night_start)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = { end = it },
                    label = { Text(stringResource(R.string.settings_night_end)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            SettingsSecondaryButton(
                onClick = {
                    AccountLocalSettings.setNightSchedule(
                        enabled,
                        parseMinutes(start) ?: local.nightStartMinutes,
                        parseMinutes(end) ?: local.nightEndMinutes,
                    )
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.settings_account_save))
            }
        },
        dismissButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun KeepMediaDialog(
    local: AccountLocalSettings.State,
    onDismiss: () -> Unit,
) {
    var days by remember { mutableStateOf(local.keepMediaDays) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_keep_media)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(0, 3, 7, 30, 90).forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { days = option }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(keepMediaLabel(option), Modifier.weight(1f))
                        if (days == option) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(
                onClick = {
                    AccountLocalSettings.setKeepMediaDays(days)
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.settings_account_save))
            }
        },
        dismissButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun ChatThemeDialog(
    component: SettingsComponent,
    state: AccountStore.State,
    onDismiss: () -> Unit,
) {
    var chat by remember { mutableStateOf<Chat?>(null) }
    var forBoth by remember { mutableStateOf(false) }
    val wallpapers by component.wallpapers.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(component) {
        component.onOpenWallpapers(context.cacheDir)
    }
    if (chat == null) {
        ChatPickerSheet(
            title = stringResource(R.string.settings_chat_theme),
            chats = state.chats,
            incomplete = state.chatsIncomplete,
            emptyText = stringResource(R.string.settings_account_no_chats),
            onPick = { chat = it },
            onDismiss = onDismiss,
        )
        return
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_chat_theme)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                run {
                    Text(
                        chat!!.title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.settings_chat_wallpaper_for_both),
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = forBoth,
                            onCheckedChange = { forBoth = it },
                            colors = settingsSwitchColors(),
                        )
                    }
                    Text(
                        stringResource(R.string.settings_chat_theme_pick),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Text(
                                stringResource(R.string.settings_chat_theme_default),
                                modifier = Modifier
                                    .clickable {
                                        component.onAccount(
                                            AccountStore.Intent.SetChatTheme(chat!!.id, null),
                                        )
                                        onDismiss()
                                    }
                                    .padding(8.dp),
                            )
                        }
                        items(state.chatThemes) { option ->
                            Text(
                                option.emoticon ?: option.giftTitle ?: option.giftSlug
                                    ?: stringResource(
                                        R.string.settings_chat_theme_unique_gift,
                                    ),
                                style = if (option.emoticon != null) {
                                    MaterialTheme.typography.headlineMedium
                                } else {
                                    MaterialTheme.typography.bodyLarge
                                },
                                modifier = Modifier
                                    .clickable(
                                        // An entry with neither emoticon nor gift
                                        // slug cannot be applied; clicking it
                                        // must never clear the chat theme.
                                        enabled = option.emoticon != null ||
                                            option.giftSlug != null,
                                    ) {
                                        component.onAccount(
                                            AccountStore.Intent.SetChatTheme(
                                                chat!!.id,
                                                option.emoticon,
                                                option.giftSlug,
                                            ),
                                        )
                                        onDismiss()
                                    }
                                    .padding(8.dp),
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.settings_chat_wallpaper_pick),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Text(
                                stringResource(R.string.settings_chat_theme_default),
                                modifier = Modifier
                                    .clickable {
                                        component.onAccount(
                                            AccountStore.Intent.SetChatWallpaper(
                                                chat!!.id,
                                                null,
                                                forBoth,
                                            ),
                                        )
                                        onDismiss()
                                    }
                                    .padding(8.dp),
                            )
                        }
                        items(wallpapers.wallpapers) { wallpaper ->
                            val color = wallpaper.colors.firstOrNull()
                                ?.let { Color(it or (0xFF shl 24)) }
                                ?: MaterialTheme.colorScheme.surfaceVariant
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(color)
                                    .clickable {
                                        component.onAccount(
                                            AccountStore.Intent.SetChatWallpaper(
                                                chat!!.id,
                                                wallpaper,
                                                forBoth,
                                            ),
                                        )
                                        onDismiss()
                                    },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun autoLockLabel(minutes: Int): String = when (minutes) {
    0 -> stringResource(R.string.settings_passcode_auto_lock_immediate)
    60 -> stringResource(R.string.settings_passcode_auto_lock_hour)
    else -> stringResource(R.string.settings_passcode_auto_lock_minutes, minutes)
}

@Composable
private fun ttlLabel(days: Int): String = when {
    days < 365 -> stringResource(R.string.settings_account_ttl_months, days / 30)
    days % 365 == 0 -> stringResource(R.string.settings_account_ttl_years, days / 365)
    else -> stringResource(R.string.settings_account_ttl_months, days / 30)
}

/** Human name of the picked SAF tree, or null when no folder is picked. */
private fun downloadFolderLabel(folder: String): String? {
    if (folder.isBlank()) return null
    val segment = runCatching { Uri.parse(folder).lastPathSegment }.getOrNull()
        ?.substringAfterLast(':')
        ?.substringAfterLast('/')
        ?.trim()
    return segment?.takeIf { it.isNotBlank() } ?: folder
}

@Composable
private fun keepMediaLabel(days: Int): String = if (days == 0) {
    stringResource(R.string.settings_keep_media_forever)
} else {
    stringResource(R.string.settings_keep_media_days, days)
}

@Composable
private fun callDataLabel(value: String): String = stringResource(
    when (value) {
        "never" -> R.string.settings_call_data_never
        "wifi" -> R.string.settings_call_data_wifi
        "mobile" -> R.string.settings_call_data_mobile
        "always" -> R.string.settings_call_data_always
        else -> R.string.settings_call_data_default
    },
)

@Composable
private fun languageLabel(tag: String): String = when (tag) {
    "" -> stringResource(R.string.settings_language_system)
    "en" -> "English"
    "es" -> "Español"
    "hy" -> "Հայերեն"
    "ja" -> "日本語"
    "pt-BR" -> "Português (Brasil)"
    "ru" -> "Русский"
    "sk" -> "Slovenčina"
    "tr" -> "Türkçe"
    "uk" -> "Українська"
    "zh" -> "中文"
    else -> tag
}

internal fun formatMinutes(minutes: Int): String =
    "%02d:%02d".format(minutes / 60, minutes % 60)

internal fun parseMinutes(raw: String): Int? {
    val parts = raw.trim().split(':')
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return hour * 60 + minute
}
