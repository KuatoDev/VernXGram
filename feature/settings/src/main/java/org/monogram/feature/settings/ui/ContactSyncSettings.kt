package org.monogram.feature.settings.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.monogram.core.common.CountryManager
import org.monogram.core.ui.components.AppAlertDialog
import org.monogram.core.ui.components.AppStatusBanner
import org.monogram.core.ui.components.AppSyncStatus
import org.monogram.core.ui.components.ItemPosition
import org.monogram.core.ui.components.SettingsTile
import org.monogram.core.ui.components.appearanceGroupBorder
import org.monogram.core.ui.components.appearanceSwitchColors
import org.monogram.core.ui.components.AppearanceSecondaryButton
import org.monogram.core.ui.components.SettingsCircularLoading
import org.monogram.core.ui.theme.LocalAppearanceTokens
import org.monogram.core.ui.theme.appearanceElevation
import org.monogram.core.ui.theme.appearanceOutline
import org.monogram.feature.settings.ContactSyncPreferences
import org.monogram.feature.settings.ContactSyncStore
import org.monogram.feature.settings.DeviceContact
import org.monogram.feature.settings.R
import org.monogram.feature.settings.SettingsComponent
import org.monogram.feature.settings.contactImportSpecs
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private fun hasContactsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED

private suspend fun readDeviceContacts(context: Context): List<DeviceContact> =
    withContext(Dispatchers.IO) {
        val contacts = mutableListOf<DeviceContact>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            )
            val numberIndex = cursor.getColumnIndexOrThrow(
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
            val normalizedIndex = cursor.getColumnIndexOrThrow(
                ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
            )
            while (cursor.moveToNext()) {
                val number = cursor.getString(normalizedIndex)?.takeIf { it.isNotBlank() }
                    ?: cursor.getString(numberIndex)?.takeIf { it.isNotBlank() }
                    ?: continue
                contacts += DeviceContact(
                    displayName = cursor.getString(nameIndex).orEmpty(),
                    phone = number,
                )
            }
        }
        contacts
    }

@Composable
internal fun ContactSyncSettings(component: SettingsComponent, modifier: Modifier) {
    val state by component.contactSync.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Opt-in and history belong to the active account only. An account that
    // never opted in starts off and gets the explanation dialog again.
    val accountId = component.activeAccountUserId?.takeIf { it > 0L }
    var enabled by remember(accountId) {
        mutableStateOf(accountId != null && ContactSyncPreferences.isEnabled(context, accountId))
    }
    var granted by remember { mutableStateOf(hasContactsPermission(context)) }
    var showExplanation by rememberSaveable(accountId) { mutableStateOf(false) }
    var permissionDenied by rememberSaveable(accountId) { mutableStateOf(false) }
    var reading by remember(accountId) { mutableStateOf(false) }
    var readFailed by rememberSaveable(accountId) { mutableStateOf(false) }
    var lastSync by remember(accountId) {
        mutableStateOf(accountId?.let { ContactSyncPreferences.lastSync(context, it) })
    }
    var readJob by remember(accountId) { mutableStateOf<Job?>(null) }
    var readGeneration by remember(accountId) { mutableStateOf(0) }
    var showDeleteConfirm by rememberSaveable(accountId) { mutableStateOf(false) }
    // A deletion that finished before this screen was opened is history,
    // not a fresh result to announce again.
    val deleteBaseline = remember(accountId) { state.deletedAtMillis }

    fun runSync() {
        val syncAccountId = accountId ?: return
        if (!enabled || reading || state.syncing || !hasContactsPermission(context)) return
        reading = true
        readFailed = false
        val generation = ++readGeneration
        readJob = scope.launch {
            try {
                val iso = CountryManager.resolveIso(
                    CountryManager.simIso(context),
                    Locale.getDefault().country,
                )
                val specs = contactImportSpecs(readDeviceContacts(context)) { number ->
                    CountryManager.normalizeToE164(number, iso)
                }
                // The switch may have been turned off, or the account
                // changed, while the address book was being read.
                if (generation == readGeneration &&
                    component.activeAccountUserId == syncAccountId &&
                    ContactSyncPreferences.isEnabled(context, syncAccountId)
                ) {
                    component.onContactSync(
                        ContactSyncStore.Intent.Sync(specs, syncAccountId),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (generation == readGeneration) readFailed = true
            } finally {
                if (generation == readGeneration) reading = false
            }
        }
    }

    fun enableAndSync() {
        val syncAccountId = accountId ?: return
        ContactSyncPreferences.setEnabled(context, syncAccountId, true)
        enabled = true
        permissionDenied = false
        runSync()
    }

    fun disable() {
        accountId?.let { ContactSyncPreferences.setEnabled(context, it, false) }
        enabled = false
        permissionDenied = false
        readFailed = false
        readGeneration++
        readJob?.cancel()
        readJob = null
        reading = false
        component.onContactSync(ContactSyncStore.Intent.Stop)
    }

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { result ->
        granted = result
        if (result) enableAndSync() else permissionDenied = true
    }

    LaunchedEffect(accountId) {
        if (enabled && granted) runSync()
    }
    LaunchedEffect(state.completedAtMillis, state.accountId, accountId) {
        // Only the account that ran the sync records it; a completion left
        // in state by another account is never written into this one.
        if (state.completedAtMillis > 0L && accountId != null &&
            state.accountId == accountId
        ) {
            val completed = ContactSyncPreferences.LastSync(
                atMillis = state.completedAtMillis,
                sent = state.sent,
                matched = state.matched,
                retry = state.retry,
            )
            ContactSyncPreferences.saveLastSync(context, accountId, completed)
            lastSync = completed
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val nowGranted = hasContactsPermission(context)
        if (enabled && nowGranted && !granted) runSync()
        granted = nowGranted
    }

    if (showExplanation) {
        AppAlertDialog(
            onDismissRequest = { showExplanation = false },
            title = { Text(stringResource(R.string.settings_contacts_sync)) },
            text = { Text(stringResource(R.string.settings_contacts_explanation)) },
            confirmButton = {
                AppearanceSecondaryButton(
                    onClick = {
                        showExplanation = false
                        if (granted) {
                            enableAndSync()
                        } else {
                            permission.launch(Manifest.permission.READ_CONTACTS)
                        }
                    },
                ) { Text(stringResource(R.string.settings_contacts_continue)) }
            },
            dismissButton = {
                AppearanceSecondaryButton(onClick = { showExplanation = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showDeleteConfirm) {
        AppAlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.settings_contacts_delete_synced)) },
            text = { Text(stringResource(R.string.settings_contacts_delete_confirm)) },
            confirmButton = {
                AppearanceSecondaryButton(
                    onClick = {
                        showDeleteConfirm = false
                        accountId?.let {
                            component.onContactSync(
                                ContactSyncStore.Intent.DeleteSynced(it),
                            )
                        }
                    },
                    contentColor = MaterialTheme.colorScheme.error,
                ) { Text(stringResource(R.string.settings_contacts_delete_action)) }
            },
            dismissButton = {
                AppearanceSecondaryButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "introduction") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(80.dp).appearanceOutline(
                        LocalAppearanceTokens.current.borderWidth,
                        LocalAppearanceTokens.current.borderColor,
                        999.dp,
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.Contacts,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                Text(
                    stringResource(R.string.settings_contacts_explanation),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        item(key = "switch") {
            SettingsTile(
                icon = Icons.Outlined.Sync,
                title = stringResource(R.string.settings_contacts_sync),
                subtitle = stringResource(R.string.settings_contacts_sync_sub),
                iconColor = MaterialTheme.colorScheme.primary,
                position = ItemPosition.STANDALONE,
                onClick = {
                    if (enabled) {
                        disable()
                    } else if (accountId != null) {
                        showExplanation = true
                    }
                },
                trailingContent = {
                    Switch(
                        checked = enabled,
                        onCheckedChange = null,
                        colors = appearanceSwitchColors(),
                    )
                },
            )
        }
        if (enabled && (reading || (state.syncing && state.accountId == accountId))) {
            item(key = "progress") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsCircularLoading(centered = true)
                    Text(
                        stringResource(R.string.settings_contacts_syncing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // No error banner, and no Retry, while sync is off or the error
        // belongs to another account.
        state.error?.takeIf { enabled && state.accountId == accountId }?.let { error ->
            item(key = "error") {
                Box(Modifier.clip(MaterialTheme.shapes.large)) {
                    AppStatusBanner(
                        sync = AppSyncStatus.Hidden,
                        error = error,
                        onRetry = { runSync() },
                    )
                }
            }
        }
        if (permissionDenied || (enabled && !granted)) item(key = "permission") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .appearanceGroupBorder(
                        LocalAppearanceTokens.current,
                        ItemPosition.STANDALONE,
                        cornerRadius = LocalAppearanceTokens.current.largeCornerRadius,
                    )
                    .appearanceElevation(LocalAppearanceTokens.current, MaterialTheme.shapes.large),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.settings_contacts_permission_denied),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AppearanceSecondaryButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        },
                    ) { Text(stringResource(R.string.settings_devices_open_settings)) }
                }
            }
        }
        if (enabled && readFailed) item(key = "read-failed") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .appearanceGroupBorder(
                        LocalAppearanceTokens.current,
                        ItemPosition.STANDALONE,
                        cornerRadius = LocalAppearanceTokens.current.largeCornerRadius,
                    )
                    .appearanceElevation(LocalAppearanceTokens.current, MaterialTheme.shapes.large),
            ) {
                Text(
                    stringResource(R.string.settings_contacts_read_failed),
                    modifier = Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "last-sync") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .appearanceGroupBorder(
                        LocalAppearanceTokens.current,
                        ItemPosition.STANDALONE,
                        cornerRadius = LocalAppearanceTokens.current.largeCornerRadius,
                    )
                    .appearanceElevation(LocalAppearanceTokens.current, MaterialTheme.shapes.large),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val last = lastSync
                    if (last == null) {
                        Text(
                            stringResource(R.string.settings_contacts_never),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            stringResource(
                                R.string.settings_contacts_last_sync,
                                DateFormat.getDateTimeInstance(
                                    DateFormat.MEDIUM,
                                    DateFormat.SHORT,
                                ).format(Date(last.atMillis)),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (last.sent == 0) {
                            Text(
                                stringResource(R.string.settings_contacts_none),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                stringResource(R.string.settings_contacts_sent, last.sent),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                stringResource(R.string.settings_contacts_matched, last.matched),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (last.retry > 0) {
                                Text(
                                    stringResource(R.string.settings_contacts_retry, last.retry),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (enabled) item(key = "sync-now") {
            Button(
                onClick = { if (granted) runSync() else showExplanation = true },
                enabled = !reading && !state.syncing && !state.deleting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Icon(Icons.Outlined.Sync, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_contacts_sync_now))
            }
        }
        // Available with sync on or off: turning sync off stops future
        // imports, this removes what was already imported.
        item(key = "delete-synced") {
            SettingsTile(
                icon = Icons.Outlined.DeleteSweep,
                title = stringResource(R.string.settings_contacts_delete_synced),
                subtitle = stringResource(R.string.settings_contacts_delete_synced_sub),
                iconColor = MaterialTheme.colorScheme.error,
                titleColor = MaterialTheme.colorScheme.error,
                position = ItemPosition.STANDALONE,
                enabled = accountId != null && !reading && !state.syncing && !state.deleting,
                onClick = { showDeleteConfirm = true },
            )
        }
        if (state.deleting && state.deleteAccountId == accountId) {
            item(key = "delete-progress") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsCircularLoading(centered = true)
                    Text(
                        stringResource(R.string.settings_contacts_deleting),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        state.deleteError?.takeIf { state.deleteAccountId == accountId }?.let { error ->
            item(key = "delete-error") {
                Box(Modifier.clip(MaterialTheme.shapes.large)) {
                    AppStatusBanner(
                        sync = AppSyncStatus.Hidden,
                        error = error,
                        onRetry = {
                            accountId?.let {
                                component.onContactSync(
                                    ContactSyncStore.Intent.DeleteSynced(it),
                                )
                            }
                        },
                    )
                }
            }
        }
        if (!state.deleting && state.deleteError == null &&
            state.deleteAccountId == accountId &&
            state.deletedAtMillis > deleteBaseline
        ) {
            item(key = "delete-done") {
                Box(Modifier.clip(MaterialTheme.shapes.large)) {
                    AppStatusBanner(
                        text = stringResource(R.string.settings_contacts_deleted),
                        failed = false,
                        progress = false,
                    )
                }
            }
        }
    }
}
