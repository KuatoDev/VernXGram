package id.vern.xgram.feature.profile.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.xgram.core.ui.components.verticalFadingEdges
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.xgram.core.common.Outcome
import id.vern.xgram.core.models.GroupAdminRights
import id.vern.xgram.core.models.GroupBannedRights
import id.vern.xgram.core.models.GroupManagementState
import id.vern.xgram.core.models.PeerId
import id.vern.xgram.core.models.ProfileMember
import id.vern.xgram.core.models.SearchPeer
import id.vern.xgram.core.models.UploadItem
import id.vern.xgram.core.ui.R as CoreR
import id.vern.xgram.core.ui.components.AppAlertDialog
import id.vern.xgram.core.ui.components.PeerPickerRow
import id.vern.xgram.core.ui.components.PeerPickerSheet
import id.vern.xgram.core.ui.components.peerStatusLabel
import id.vern.xgram.core.ui.components.rememberPeerStatusNow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Button
import id.vern.xgram.feature.profile.ProfileComponent
import id.vern.xgram.feature.profile.ProfileStore
import id.vern.xgram.feature.profile.R

internal sealed interface ManagementDialog {
    data object Edit : ManagementDialog
    data object AddMembers : ManagementDialog
    data object Administrators : ManagementDialog
    data object AddAdministrator : ManagementDialog
    data object Permissions : ManagementDialog
    data object TransferPick : ManagementDialog
    data class MemberMenu(val member: ProfileMember) : ManagementDialog
    data class Remove(val member: ProfileMember) : ManagementDialog
    data class Restrict(val member: ProfileMember) : ManagementDialog
    data class Admin(val member: ProfileMember) : ManagementDialog
    data class Transfer(val member: ProfileMember) : ManagementDialog
}

/** Whether any management action exists for this member row. */
internal fun memberActionsAvailable(
    management: GroupManagementState?,
    member: ProfileMember,
): Boolean {
    if (management == null || member.isOwner) return false
    if (member.id == management.selfId) return false
    val adminTarget = member.isAdmin && !management.creator
    return (management.canAddAdmins && !adminTarget) ||
        (management.canRestrictMembers && !adminTarget) ||
        (management.canRemoveMembers && !adminTarget) ||
        management.canTransferOwnership
}

@Composable
internal fun ProfileManagementSection(
    state: ProfileStore.State,
    component: ProfileComponent,
    onOpenDialog: (ManagementDialog) -> Unit,
) {
    val management = state.management ?: return
    if (!management.hasAnyManagement) return
    Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(
            text = stringResource(R.string.profile_manage),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        if (management.canChangeInfo || management.canChangeAbout ||
            management.canSetPublicUsername
        ) {
            ManagementRow(
                stringResource(R.string.profile_manage_edit),
                Icons.Outlined.Edit,
            ) {
                component.onClearManagementError()
                onOpenDialog(ManagementDialog.Edit)
            }
        }
        if (management.canAddMembers) {
            ManagementRow(
                stringResource(R.string.profile_manage_add_members),
                Icons.Outlined.PersonAdd,
            ) {
                component.onClearManagementError()
                onOpenDialog(ManagementDialog.AddMembers)
            }
        }
        if (management.canAddAdmins) {
            ManagementRow(
                stringResource(R.string.profile_manage_administrators),
                Icons.Outlined.AdminPanelSettings,
            ) {
                component.onClearManagementError()
                onOpenDialog(ManagementDialog.Administrators)
            }
        }
        if (management.canEditDefaultRestrictions) {
            ManagementRow(
                stringResource(R.string.profile_manage_permissions),
                Icons.Outlined.Lock,
            ) {
                component.onClearManagementError()
                onOpenDialog(ManagementDialog.Permissions)
            }
        }
        if (management.canToggleForum) {
            ManagementSwitchRow(
                label = stringResource(R.string.profile_manage_topics),
                checked = management.forum,
                enabled = !state.managementSaving,
                icon = Icons.Outlined.Forum,
                onCheckedChange = { enabled ->
                    component.onSetForum(enabled, management.forumTabs)
                },
            )
            if (management.forum) {
                ManagementSwitchRow(
                    label = stringResource(R.string.profile_manage_topics_tabs),
                    checked = management.forumTabs,
                    enabled = !state.managementSaving,
                    icon = Icons.Outlined.Tab,
                    onCheckedChange = { tabs -> component.onSetForum(true, tabs) },
                )
            }
        }
        if (management.canTransferOwnership) {
            ManagementRow(
                stringResource(R.string.profile_manage_transfer),
                Icons.Outlined.SwapHoriz,
            ) {
                component.onClearManagementError()
                onOpenDialog(ManagementDialog.TransferPick)
            }
        }
        state.managementError?.let { message ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (state.missingInviteeIds.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.profile_manage_missing_invitees,
                    state.missingInviteeIds.size,
                ),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ManagementRow(
    label: String,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (destructive) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ManagementSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    icon: ImageVector? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
internal fun ProfileManagementDialogs(
    state: ProfileStore.State,
    component: ProfileComponent,
    dialog: ManagementDialog?,
    onDialogChange: (ManagementDialog?) -> Unit,
) {
    val management = state.management ?: return
    val profile = state.profile ?: return
    var seenSavedCount by remember { mutableStateOf(state.managementSavedCount) }
    LaunchedEffect(state.managementSavedCount) {
        if (state.managementSavedCount != seenSavedCount) {
            seenSavedCount = state.managementSavedCount
            onDialogChange(null)
        }
    }
    when (dialog) {
        null -> Unit
        ManagementDialog.Edit -> GroupEditDialog(
            title = profile.title,
            about = profile.about.orEmpty(),
            username = profile.username.orEmpty(),
            management = management,
            saving = state.managementSaving,
            error = state.managementError,
            onDismiss = { onDialogChange(null) },
            onSave = component::onSaveGroupEdit,
        )

        ManagementDialog.AddMembers -> AddMembersDialog(
            state = state,
            component = component,
            onDismiss = { onDialogChange(null) },
        )

        ManagementDialog.Administrators -> AdministratorsDialog(
            state = state,
            onDismiss = { onDialogChange(null) },
            onAdd = { onDialogChange(ManagementDialog.AddAdministrator) },
            onEdit = { onDialogChange(ManagementDialog.Admin(it)) },
        )

        ManagementDialog.AddAdministrator -> MemberPickDialog(
            title = stringResource(R.string.profile_manage_add_administrator),
            members = state.members.filter { !it.isAdmin && !it.isOwner },
            onDismiss = { onDialogChange(null) },
            onPick = { onDialogChange(ManagementDialog.Admin(it)) },
        )

        ManagementDialog.Permissions -> PermissionsDialog(
            management = management,
            saving = state.managementSaving,
            error = state.managementError,
            onDismiss = { onDialogChange(null) },
            onSave = component::onSetDefaultRestrictions,
        )

        ManagementDialog.TransferPick -> MemberPickDialog(
            title = stringResource(R.string.profile_manage_transfer),
            members = state.members.filter { it.id != management.selfId },
            onDismiss = { onDialogChange(null) },
            onPick = { onDialogChange(ManagementDialog.Transfer(it)) },
        )

        is ManagementDialog.MemberMenu -> MemberMenuDialog(
            member = dialog.member,
            management = management,
            onDismiss = { onDialogChange(null) },
            onOpen = onDialogChange,
        )

        is ManagementDialog.Remove -> RemoveMemberDialog(
            member = dialog.member,
            management = management,
            saving = state.managementSaving,
            error = state.managementError,
            onDismiss = { onDialogChange(null) },
            onRemoveBasic = { revoke ->
                component.onRemoveMember(dialog.member.id, revoke)
            },
            onBanChannel = {
                component.onSetRestrictions(
                    dialog.member.id,
                    GroupBannedRights(viewMessages = true),
                )
            },
        )

        is ManagementDialog.Restrict -> RestrictMemberDialog(
            member = dialog.member,
            component = component,
            saving = state.managementSaving,
            error = state.managementError,
            onDismiss = { onDialogChange(null) },
            onSave = { rights -> component.onSetRestrictions(dialog.member.id, rights) },
        )

        is ManagementDialog.Admin -> AdminRightsDialog(
            member = dialog.member,
            component = component,
            management = management,
            saving = state.managementSaving,
            error = state.managementError,
            onDismiss = { onDialogChange(null) },
            onSaveChannel = { rights, rank ->
                component.onSetChannelAdmin(dialog.member.id, rights, rank)
            },
            onSaveBasic = { isAdmin -> component.onSetGroupAdmin(dialog.member.id, isAdmin) },
        )

        is ManagementDialog.Transfer -> TransferDialog(
            member = dialog.member,
            saving = state.managementSaving,
            error = state.managementError,
            onDismiss = { onDialogChange(null) },
            onTransfer = { password ->
                component.onTransferOwnership(dialog.member.id, password)
            },
        )
    }
}

@Composable
private fun ManagementDialogShell(
    title: String,
    saving: Boolean,
    error: String?,
    confirmLabel: String,
    confirmEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalFadingEdges().verticalScroll(rememberScrollState())) {
                content()
                error?.let { message ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !saving && confirmEnabled) {
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.profile_edit_cancel))
            }
        },
    )
}

@Composable
internal fun PhotoPickerButton(
    photo: UploadItem?,
    enabled: Boolean,
    onPhoto: (UploadItem) -> Unit,
    onError: (String) -> Unit,
    onCopyingChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var copying by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        copying = true
        onCopyingChange(true)
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                runCatching {
                    val mime = context.contentResolver.getType(uri).orEmpty()
                        .ifBlank { "image/jpeg" }
                    val displayName = context.contentResolver
                        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (index >= 0 && cursor.moveToFirst()) {
                                cursor.getString(index)
                            } else {
                                null
                            }
                        }?.substringAfterLast('/')?.ifBlank { null } ?: "profile.jpg"
                    val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val dest = File(context.cacheDir, "profile-${System.nanoTime()}-$safeName")
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: error("Could not open the selected photo")
                    stream.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (!dest.exists() || dest.length() <= 0L) {
                        dest.delete()
                        error("Could not open the selected photo")
                    }
                    val bounds = android.graphics.BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }
                    android.graphics.BitmapFactory.decodeFile(dest.absolutePath, bounds)
                    UploadItem(
                        path = dest.absolutePath,
                        kind = "photo",
                        mimeType = mime,
                        fileName = displayName,
                        width = bounds.outWidth.coerceAtLeast(0),
                        height = bounds.outHeight.coerceAtLeast(0),
                    )
                }
            }
            copying = false
            onCopyingChange(false)
            picked.onSuccess(onPhoto)
                .onFailure { onError(it.message ?: it.toString()) }
        }
    }
    OutlinedButton(
        onClick = {
            photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        enabled = enabled && !copying,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (copying) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
        }
        Text(photo?.fileName ?: stringResource(R.string.profile_edit_photo))
    }
}

@Composable
private fun GroupEditDialog(
    title: String,
    about: String,
    username: String,
    management: GroupManagementState,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String?, String?, String?, UploadItem?) -> Unit,
) {
    var titleValue by remember(title) { mutableStateOf(title) }
    var aboutValue by remember(about) { mutableStateOf(about) }
    var usernameValue by remember(username) { mutableStateOf(username) }
    var photo by remember { mutableStateOf<UploadItem?>(null) }
    var photoError by remember { mutableStateOf<String?>(null) }
    ManagementDialogShell(
        title = stringResource(R.string.profile_manage_edit),
        saving = saving,
        error = photoError ?: error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        confirmEnabled = !management.canChangeInfo || titleValue.isNotBlank(),
        onDismiss = onDismiss,
        onConfirm = {
            onSave(
                titleValue.trim().takeIf { management.canChangeInfo && it != title },
                aboutValue.takeIf { management.canChangeAbout && it != about },
                usernameValue.trim().removePrefix("@").trim()
                    .takeIf { management.canSetPublicUsername && it != username },
                photo,
            )
        },
    ) {
        if (management.canChangeInfo) {
            OutlinedTextField(
                value = titleValue,
                onValueChange = { titleValue = it },
                label = { Text(stringResource(R.string.profile_manage_title)) },
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            PhotoPickerButton(
                photo = photo,
                enabled = !saving,
                onPhoto = {
                    photo = it
                    photoError = null
                },
                onError = { photoError = it },
            )
        }
        if (management.canChangeAbout) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = aboutValue,
                onValueChange = { aboutValue = it },
                label = { Text(stringResource(R.string.profile_manage_description)) },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (management.canSetPublicUsername) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = usernameValue,
                onValueChange = { usernameValue = it },
                label = { Text(stringResource(R.string.profile_manage_username)) },
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AddMembersDialog(
    state: ProfileStore.State,
    component: ProfileComponent,
    onDismiss: () -> Unit,
) {
    var contacts by remember { mutableStateOf<List<SearchPeer>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<PeerId>>(emptySet()) }
    LaunchedEffect(Unit) {
        when (val result = component.loadContacts()) {
            is Outcome.Ok -> contacts = result.value.filter {
                !it.isBot && !it.isGroup && !it.isChannel &&
                    it.id != state.management?.selfId &&
                    state.members.none { member -> member.id == it.id }
            }
            is Outcome.Err -> loadError = result.message
        }
    }
    val visible = contacts.orEmpty().filter {
        query.isBlank() || it.title.contains(query, ignoreCase = true) ||
            it.username?.contains(query, ignoreCase = true) == true
    }
    PeerPickerSheet(
        title = stringResource(R.string.profile_manage_add_members),
        onDismiss = { if (!state.managementSaving) onDismiss() },
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.profile_manage_search),
        searchCloseLabel = stringResource(CoreR.string.search_close),
        header = {
            (loadError ?: state.managementError)?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !state.managementSaving,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.profile_edit_cancel))
                }
                Button(
                    onClick = { component.onAddMembers(selected.toList()) },
                    enabled = !state.managementSaving && selected.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    if (state.managementSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(stringResource(R.string.profile_manage_add))
                }
            }
        },
    ) {
        when {
            contacts == null && loadError == null -> item(key = "add-members-loading") {
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(R.string.profile_manage_loading_contacts))
                }
            }
            visible.isEmpty() -> item(key = "add-members-empty") {
                Text(
                    text = stringResource(R.string.profile_panel_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
            else -> items(visible, key = { it.id.value }, contentType = { "contact" }) { contact ->
                PeerPickerRow(
                    title = contact.title,
                    subtitle = contact.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
                    selected = contact.id in selected,
                    onClick = {
                        selected = if (contact.id in selected) {
                            selected - contact.id
                        } else {
                            selected + contact.id
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AdministratorsDialog(
    state: ProfileStore.State,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (ProfileMember) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val admins = state.members.filter { it.isOwner || it.isAdmin }.filter {
        query.isBlank() || it.title.contains(query, ignoreCase = true) ||
            it.username?.contains(query, ignoreCase = true) == true
    }
    PeerPickerSheet(
        title = stringResource(R.string.profile_manage_administrators),
        onDismiss = onDismiss,
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.profile_manage_search),
        searchCloseLabel = stringResource(CoreR.string.search_close),
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.profile_edit_cancel))
                }
                Button(onClick = onAdd, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.profile_manage_add_administrator))
                }
            }
        },
    ) {
        if (admins.isEmpty()) {
            item(key = "admins-empty") {
                Text(
                    text = stringResource(R.string.profile_panel_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
        } else {
            items(admins, key = { it.id.value }, contentType = { "admin" }) { member ->
                // Same admin-target gate as the member menu: a non-creator cannot
                // edit or demote the owner or an administrator promoted by others.
                val editable = !member.isOwner &&
                    !(member.isAdmin && state.management?.creator != true)
                MemberPickerRow(
                    member = member,
                    enabled = editable,
                    onClick = { onEdit(member) },
                )
            }
        }
    }
}

@Composable
private fun MemberPickDialog(
    title: String,
    members: List<ProfileMember>,
    onDismiss: () -> Unit,
    onPick: (ProfileMember) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val visible = members.filter {
        query.isBlank() || it.title.contains(query, ignoreCase = true) ||
            it.username?.contains(query, ignoreCase = true) == true
    }
    PeerPickerSheet(
        title = title,
        onDismiss = onDismiss,
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.profile_manage_search),
        searchCloseLabel = stringResource(CoreR.string.search_close),
        footer = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(stringResource(R.string.profile_edit_cancel))
            }
        },
    ) {
        if (visible.isEmpty()) {
            item(key = "member-pick-empty") {
                Text(
                    text = stringResource(R.string.profile_panel_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
        } else {
            items(visible, key = { it.id.value }, contentType = { "member" }) { member ->
                MemberPickerRow(member = member, onClick = { onPick(member) })
            }
        }
    }
}

@Composable
private fun MemberPickerRow(
    member: ProfileMember,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val presenceNow = rememberPeerStatusNow(member.status, member.statusAt)
    val role = member.rank?.takeIf { it.isNotBlank() } ?: when {
        member.isOwner -> stringResource(R.string.profile_role_owner)
        member.isAdmin -> stringResource(R.string.profile_role_admin)
        else -> null
    }
    PeerPickerRow(
        title = member.title,
        subtitle = listOfNotNull(
            member.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
            peerStatusLabel(member.status, member.statusAt, presenceNow),
            role,
        ).joinToString(" · "),
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
private fun MemberMenuDialog(
    member: ProfileMember,
    management: GroupManagementState,
    onDismiss: () -> Unit,
    onOpen: (ManagementDialog) -> Unit,
) {
    val adminTarget = member.isAdmin && !management.creator
    ManagementDialogShell(
        title = member.title,
        saving = false,
        error = null,
        confirmLabel = stringResource(R.string.profile_edit_cancel),
        onDismiss = onDismiss,
        onConfirm = onDismiss,
    ) {
        if (management.canAddAdmins && !adminTarget) {
            ManagementRow(
                stringResource(
                    if (member.isAdmin) {
                        R.string.profile_manage_edit_admin
                    } else {
                        R.string.profile_manage_make_admin
                    },
                ),
                Icons.Outlined.AdminPanelSettings,
            ) { onOpen(ManagementDialog.Admin(member)) }
        }
        if (management.canRestrictMembers && !adminTarget) {
            ManagementRow(
                stringResource(R.string.profile_manage_restrict),
                Icons.Outlined.Block,
            ) {
                onOpen(ManagementDialog.Restrict(member))
            }
        }
        if ((management.canRemoveMembers || management.canRestrictMembers) && !adminTarget) {
            ManagementRow(
                stringResource(R.string.profile_manage_remove_member),
                Icons.Outlined.PersonRemove,
                destructive = true,
            ) {
                onOpen(ManagementDialog.Remove(member))
            }
        }
        if (management.canTransferOwnership) {
            ManagementRow(
                stringResource(R.string.profile_manage_transfer),
                Icons.Outlined.SwapHoriz,
            ) {
                onOpen(ManagementDialog.Transfer(member))
            }
        }
    }
}

@Composable
private fun RemoveMemberDialog(
    member: ProfileMember,
    management: GroupManagementState,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onRemoveBasic: (Boolean) -> Unit,
    onBanChannel: () -> Unit,
) {
    var revoke by remember { mutableStateOf(false) }
    ManagementDialogShell(
        title = stringResource(R.string.profile_manage_remove_member),
        saving = saving,
        error = error,
        confirmLabel = stringResource(R.string.profile_manage_remove_member),
        onDismiss = onDismiss,
        onConfirm = {
            if (management.isBasicGroup) onRemoveBasic(revoke) else onBanChannel()
        },
    ) {
        Text(
            stringResource(R.string.profile_manage_remove_confirm, member.title),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (management.isBasicGroup) {
            Spacer(Modifier.height(8.dp))
            ManagementSwitchRow(
                label = stringResource(R.string.profile_manage_revoke_history),
                checked = revoke,
                enabled = !saving,
                onCheckedChange = { revoke = it },
            )
        }
    }
}

@Composable
private fun TransferDialog(
    member: ProfileMember,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onTransfer: (String) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    ManagementDialogShell(
        title = stringResource(R.string.profile_manage_transfer),
        saving = saving,
        error = error,
        confirmLabel = stringResource(R.string.profile_manage_transfer),
        onDismiss = onDismiss,
        onConfirm = { onTransfer(password) },
    ) {
        Text(
            stringResource(R.string.profile_manage_transfer_confirm, member.title),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(R.string.profile_manage_password)) },
            singleLine = true,
            enabled = !saving,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.profile_manage_password_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private data class AdminRightToggle(
    val labelRes: Int,
    val get: (GroupAdminRights) -> Boolean,
    val set: (GroupAdminRights, Boolean) -> GroupAdminRights,
    val broadcast: Boolean,
    val megagroup: Boolean,
)

private val adminRightToggles = listOf(
    AdminRightToggle(R.string.profile_manage_right_change_info, { it.changeInfo }, { r, v -> r.copy(changeInfo = v) }, true, true),
    AdminRightToggle(R.string.profile_manage_right_post_messages, { it.postMessages }, { r, v -> r.copy(postMessages = v) }, true, false),
    AdminRightToggle(R.string.profile_manage_right_edit_messages, { it.editMessages }, { r, v -> r.copy(editMessages = v) }, true, false),
    AdminRightToggle(R.string.profile_manage_right_delete_messages, { it.deleteMessages }, { r, v -> r.copy(deleteMessages = v) }, true, true),
    AdminRightToggle(R.string.profile_manage_right_ban_users, { it.banUsers }, { r, v -> r.copy(banUsers = v) }, true, true),
    AdminRightToggle(R.string.profile_manage_right_invite_users, { it.inviteUsers }, { r, v -> r.copy(inviteUsers = v) }, true, true),
    AdminRightToggle(R.string.profile_manage_right_pin_messages, { it.pinMessages }, { r, v -> r.copy(pinMessages = v) }, true, true),
    AdminRightToggle(R.string.profile_manage_right_add_admins, { it.addAdmins }, { r, v -> r.copy(addAdmins = v) }, true, true),
    AdminRightToggle(R.string.profile_manage_right_anonymous, { it.anonymous }, { r, v -> r.copy(anonymous = v) }, false, true),
    AdminRightToggle(R.string.profile_manage_right_manage_call, { it.manageCall }, { r, v -> r.copy(manageCall = v) }, true, true),
    AdminRightToggle(R.string.profile_manage_right_manage_topics, { it.manageTopics }, { r, v -> r.copy(manageTopics = v) }, false, true),
    AdminRightToggle(R.string.profile_manage_right_post_stories, { it.postStories }, { r, v -> r.copy(postStories = v) }, true, false),
    AdminRightToggle(R.string.profile_manage_right_edit_stories, { it.editStories }, { r, v -> r.copy(editStories = v) }, true, false),
    AdminRightToggle(R.string.profile_manage_right_delete_stories, { it.deleteStories }, { r, v -> r.copy(deleteStories = v) }, true, false),
    AdminRightToggle(R.string.profile_manage_right_manage_direct, { it.manageDirectMessages }, { r, v -> r.copy(manageDirectMessages = v) }, true, false),
    AdminRightToggle(R.string.profile_manage_right_manage_ranks, { it.manageRanks }, { r, v -> r.copy(manageRanks = v) }, false, true),
    AdminRightToggle(R.string.profile_manage_right_other, { it.other }, { r, v -> r.copy(other = v) }, true, true),
    AdminRightToggle(R.string.profile_manage_right_manage_linked, { it.manageLinkedPeers }, { r, v -> r.copy(manageLinkedPeers = v) }, true, true),
    AdminRightToggle(R.string.profile_manage_right_manage_welcome, { it.manageWelcomeMessages }, { r, v -> r.copy(manageWelcomeMessages = v) }, true, true),
)

@Composable
private fun AdminRightsDialog(
    member: ProfileMember,
    component: ProfileComponent,
    management: GroupManagementState,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSaveChannel: (GroupAdminRights, String?) -> Unit,
    onSaveBasic: (Boolean) -> Unit,
) {
    if (management.isBasicGroup) {
        ManagementDialogShell(
            title = member.title,
            saving = saving,
            error = error,
            confirmLabel = stringResource(
                if (member.isAdmin) {
                    R.string.profile_manage_remove_admin
                } else {
                    R.string.profile_manage_make_admin
                },
            ),
            onDismiss = onDismiss,
            onConfirm = { onSaveBasic(!member.isAdmin) },
        ) {
            Text(
                stringResource(
                    if (member.isAdmin) {
                        R.string.profile_manage_remove_admin_confirm
                    } else {
                        R.string.profile_manage_make_admin_confirm
                    },
                    member.title,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }
    var rights by remember(member.id) { mutableStateOf<GroupAdminRights?>(null) }
    var loadedIsAdmin by remember(member.id) { mutableStateOf(false) }
    var loadError by remember(member.id) { mutableStateOf<String?>(null) }
    var rank by remember(member.id) { mutableStateOf(member.rank.orEmpty()) }
    LaunchedEffect(member.id) {
        when (val result = component.loadParticipantRights(member.id)) {
            is Outcome.Ok -> {
                loadedIsAdmin = result.value.isAdmin
                rights = if (result.value.isAdmin) {
                    result.value.adminRights
                } else {
                    GroupAdminRights(
                        changeInfo = true,
                        deleteMessages = true,
                        banUsers = true,
                        inviteUsers = true,
                        pinMessages = true,
                        manageCall = true,
                    )
                }
                rank = result.value.rank.orEmpty()
            }

            is Outcome.Err -> loadError = result.message
        }
    }
    val grantable = adminRightToggles.filter { toggle ->
        (if (management.isBroadcast) toggle.broadcast else toggle.megagroup) &&
            (management.creator || toggle.get(management.adminRights))
    }
    val canSetRank = management.creator || management.adminRights.manageRanks
    ManagementDialogShell(
        title = member.title,
        saving = saving,
        error = loadError ?: error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        confirmEnabled = rights != null,
        onDismiss = onDismiss,
        onConfirm = {
            val current = rights ?: return@ManagementDialogShell
            // Only grantable rights are sent: a new administrator gets false
            // for everything else, while an existing administrator keeps the
            // non-grantable rights they already hold, explicitly.
            val base = if (loadedIsAdmin) current else GroupAdminRights()
            val granted = grantable.fold(base) { acc, toggle ->
                toggle.set(acc, toggle.get(current))
            }
            // Empty rank deletes the custom title; without the rank right the
            // rank is left untouched (null).
            onSaveChannel(granted, if (canSetRank) rank.trim() else null)
        },
    ) {
        val currentRights = rights
        if (currentRights == null && loadError == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.profile_manage_loading))
            }
        }
        grantable.forEach { toggle ->
            ManagementSwitchRow(
                label = stringResource(toggle.labelRes),
                checked = currentRights?.let { toggle.get(it) } ?: false,
                enabled = !saving && currentRights != null,
                onCheckedChange = { value ->
                    rights = currentRights?.let { toggle.set(it, value) }
                },
            )
        }
        if (canSetRank) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = rank,
                onValueChange = { rank = it },
                label = { Text(stringResource(R.string.profile_manage_admin_rank)) },
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (member.isAdmin) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = { onSaveChannel(GroupAdminRights(), null) },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(R.string.profile_manage_remove_admin),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private data class PermissionToggle(
    val labelRes: Int,
    val banned: (GroupBannedRights) -> Boolean,
    val setBanned: (GroupBannedRights, Boolean) -> GroupBannedRights,
)

private val permissionToggles = listOf(
    PermissionToggle(
        R.string.profile_manage_perm_send_messages,
        { it.sendMessages || it.sendPlain },
        { r, v -> r.copy(sendMessages = v, sendPlain = v) },
    ),
    PermissionToggle(
        R.string.profile_manage_perm_send_media,
        {
            it.sendMedia || it.sendPhotos || it.sendVideos || it.sendRoundVideos ||
                it.sendAudios || it.sendVoices || it.sendDocs
        },
        { r, v ->
            r.copy(
                sendMedia = v,
                sendPhotos = v,
                sendVideos = v,
                sendRoundVideos = v,
                sendAudios = v,
                sendVoices = v,
                sendDocs = v,
            )
        },
    ),
    PermissionToggle(R.string.profile_manage_perm_send_stickers, { it.sendStickers }, { r, v -> r.copy(sendStickers = v) }),
    PermissionToggle(R.string.profile_manage_perm_send_gifs, { it.sendGifs }, { r, v -> r.copy(sendGifs = v) }),
    PermissionToggle(R.string.profile_manage_perm_send_games, { it.sendGames }, { r, v -> r.copy(sendGames = v) }),
    PermissionToggle(R.string.profile_manage_perm_send_inline, { it.sendInline }, { r, v -> r.copy(sendInline = v) }),
    PermissionToggle(R.string.profile_manage_perm_send_polls, { it.sendPolls }, { r, v -> r.copy(sendPolls = v) }),
    PermissionToggle(R.string.profile_manage_perm_embed_links, { it.embedLinks }, { r, v -> r.copy(embedLinks = v) }),
    PermissionToggle(R.string.profile_manage_perm_send_reactions, { it.sendReactions }, { r, v -> r.copy(sendReactions = v) }),
    PermissionToggle(R.string.profile_manage_perm_change_info, { it.changeInfo }, { r, v -> r.copy(changeInfo = v) }),
    PermissionToggle(R.string.profile_manage_perm_add_members, { it.inviteUsers }, { r, v -> r.copy(inviteUsers = v) }),
    PermissionToggle(R.string.profile_manage_perm_pin_messages, { it.pinMessages }, { r, v -> r.copy(pinMessages = v) }),
    PermissionToggle(R.string.profile_manage_perm_manage_topics, { it.manageTopics }, { r, v -> r.copy(manageTopics = v) }),
)

@Composable
private fun PermissionsDialog(
    management: GroupManagementState,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (GroupBannedRights) -> Unit,
) {
    var rights by remember(management.defaultBannedRights) {
        mutableStateOf(management.defaultBannedRights.copy(untilDate = 0))
    }
    ManagementDialogShell(
        title = stringResource(R.string.profile_manage_permissions),
        saving = saving,
        error = error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        onDismiss = onDismiss,
        onConfirm = { onSave(rights) },
    ) {
        permissionToggles.forEach { toggle ->
            ManagementSwitchRow(
                label = stringResource(toggle.labelRes),
                checked = !toggle.banned(rights),
                enabled = !saving,
                onCheckedChange = { allowed -> rights = toggle.setBanned(rights, !allowed) },
            )
        }
    }
}

@Composable
private fun RestrictMemberDialog(
    member: ProfileMember,
    component: ProfileComponent,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (GroupBannedRights) -> Unit,
) {
    var rights by remember(member.id) { mutableStateOf<GroupBannedRights?>(null) }
    var loadError by remember(member.id) { mutableStateOf<String?>(null) }
    var untilDays by remember(member.id) { mutableStateOf(0) }
    LaunchedEffect(member.id) {
        when (val result = component.loadParticipantRights(member.id)) {
            is Outcome.Ok -> rights = result.value.bannedRights
            is Outcome.Err -> loadError = result.message
        }
    }
    ManagementDialogShell(
        title = stringResource(R.string.profile_manage_restrict),
        saving = saving,
        error = loadError ?: error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        confirmEnabled = rights != null,
        onDismiss = onDismiss,
        onConfirm = {
            val current = rights ?: return@ManagementDialogShell
            val until = if (untilDays == 0) {
                0
            } else {
                (System.currentTimeMillis() / 1000 + untilDays * 86_400L).toInt()
            }
            onSave(current.copy(untilDate = until))
        },
    ) {
        Text(member.title, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        val currentRights = rights
        if (currentRights == null && loadError == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.profile_manage_loading))
            }
        }
        permissionToggles.forEach { toggle ->
            ManagementSwitchRow(
                label = stringResource(toggle.labelRes),
                checked = currentRights?.let { !toggle.banned(it) } ?: true,
                enabled = !saving && currentRights != null,
                onCheckedChange = { allowed ->
                    rights = currentRights?.let { toggle.setBanned(it, !allowed) }
                },
            )
        }
        val untilLabels = listOf(
            0 to stringResource(R.string.profile_manage_until_forever),
            1 to stringResource(R.string.profile_manage_until_1day),
            7 to stringResource(R.string.profile_manage_until_1week),
            30 to stringResource(R.string.profile_manage_until_1month),
        )
        GmDropdownRow(
            label = stringResource(R.string.profile_manage_until),
            selectedLabel = untilLabels.first { it.first == untilDays }.second,
            options = untilLabels,
            selected = untilDays,
            enabled = !saving,
            onSelect = { untilDays = it },
        )
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = { onSave(GroupBannedRights()) },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.profile_manage_unban))
        }
    }
}
