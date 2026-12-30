package id.vern.zetagram.feature.profile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.components.verticalScrollWithFadingEdges
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import id.vern.zetagram.core.models.ChatInviteImporter
import id.vern.zetagram.core.models.ChatInviteLink
import id.vern.zetagram.core.ui.R as CoreR
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.PeerPickerSheet
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.feature.profile.ProfileComponent
import id.vern.zetagram.feature.profile.ProfileStore
import id.vern.zetagram.feature.profile.R

internal data class InviteFormValues(
    val title: String?,
    val expireDate: Int?,
    val usageLimit: Int?,
    val requestNeeded: Boolean?,
)

/**
 * Blank expiry/limit mean "no limit" on create and "remove the limit" (0) on
 * edit; the edit dialog passes `null` instead for fields left untouched.
 * Returns null for non-numeric or non-positive input.
 */
internal fun parseInviteForm(
    title: String,
    expireDays: String,
    usageLimit: String,
    requestNeeded: Boolean,
    nowSeconds: Long,
    editing: Boolean,
): InviteFormValues? {
    val days = expireDays.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
    if (expireDays.isNotBlank() && (days == null || days <= 0)) return null
    val limit = usageLimit.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
    if (usageLimit.isNotBlank() && (limit == null || limit <= 0)) return null
    val expireDate = when {
        days != null -> {
            val value = nowSeconds + days.toLong() * 86_400L
            if (value > Int.MAX_VALUE) return null
            value.toInt()
        }

        editing -> 0
        else -> null
    }
    return InviteFormValues(
        title = title.trim().takeIf { it.isNotEmpty() },
        expireDate = expireDate,
        usageLimit = limit ?: if (editing) 0 else null,
        requestNeeded = requestNeeded,
    )
}

internal fun LazyListScope.invitesPanel(
    state: ProfileStore.State,
    component: ProfileComponent,
) {
    item(key = "invites-header") {
        Box(listItemMotion(index = 0)) { InvitesHeader(state, component) }
    }
    if (state.invites.isEmpty() && state.invitesLoading) {
        item(key = "invites-loading") {
            Box(listItemMotion(index = 0)) { PanelLoading() }
        }
    } else if (state.invites.isEmpty()) {
        item(key = "invites-empty") {
            Box(listItemMotion(index = 0)) {
                PanelEmpty(stringResource(R.string.profile_invites_empty))
            }
        }
    } else {
        itemsIndexed(
            items = state.invites,
            key = { _, invite -> "invite:${invite.publicJoinRequests}:${invite.link}" },
            contentType = { _, _ -> "invite" },
        ) { index, invite ->
            InviteRow(invite, state, component, modifier = listItemMotion(index = index))
        }
        item(key = "invites-more") {
            Box(listItemMotion(index = 0)) {
                PanelLoadMore(
                    loading = state.invitesLoading,
                    end = state.invites.size >= state.invitesCount,
                    onLoadMore = component::onLoadMoreInvites,
                )
            }
        }
    }
    item(key = "join-requests-header") {
        Box(listItemMotion(index = 0)) { JoinRequestsHeader(state, component) }
    }
    if (state.joinRequests.isEmpty() && state.joinRequestsLoading) {
        item(key = "join-requests-loading") {
            Box(listItemMotion(index = 0)) { PanelLoading() }
        }
    } else if (state.joinRequests.isEmpty()) {
        item(key = "join-requests-empty") {
            Box(listItemMotion(index = 0)) {
                PanelEmpty(stringResource(R.string.profile_join_requests_empty))
            }
        }
    } else {
        itemsIndexed(
            items = state.joinRequests,
            key = { _, request -> "join-request:${request.userId.value}" },
            contentType = { _, _ -> "join-request" },
        ) { index, request ->
            JoinRequestRow(
                request,
                state,
                component,
                modifier = listItemMotion(index = index),
            )
        }
        item(key = "join-requests-more") {
            Box(listItemMotion(index = 0)) {
                PanelLoadMore(
                    loading = state.joinRequestsLoading,
                    end = state.joinRequests.size >= state.joinRequestsCount,
                    onLoadMore = component::onLoadMoreJoinRequests,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InvitesHeader(state: ProfileStore.State, component: ProfileComponent) {
    var showCreate by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Button(
            onClick = { showCreate = true },
            enabled = !state.inviteBusy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.profile_invites_create))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !state.invitesRevokedShown,
                onClick = { component.onSetInvitesRevoked(false) },
                label = { Text(stringResource(R.string.profile_invites_active)) },
            )
            FilterChip(
                selected = state.invitesRevokedShown,
                onClick = { component.onSetInvitesRevoked(true) },
                label = { Text(stringResource(R.string.profile_invites_revoked)) },
            )
        }
        state.inviteError?.let { error ->
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = component::onClearInviteError) {
                    Text(stringResource(R.string.profile_edit_cancel))
                }
            }
        }
    }
    if (showCreate) {
        InviteFormDialog(
            invite = null,
            busy = state.inviteBusy,
            error = state.inviteError,
            mutationCount = state.inviteMutationCount,
            onDismiss = { showCreate = false },
            onSubmit = { values ->
                component.onCreateInvite(
                    values.title,
                    values.expireDate,
                    values.usageLimit,
                    values.requestNeeded ?: false,
                )
            },
        )
    }
    if (state.importersOpen) {
        ImportersDialog(state, component)
    }
}

@Composable
private fun InviteRow(
    invite: ChatInviteLink,
    state: ProfileStore.State,
    component: ProfileComponent,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var showEdit by remember(invite.link) { mutableStateOf(false) }
    var showDelete by remember(invite.link) { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            text = when {
                invite.publicJoinRequests ->
                    stringResource(R.string.profile_invites_public_requests)

                !invite.title.isNullOrBlank() -> invite.title.orEmpty()
                else -> invite.link
            },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!invite.publicJoinRequests && !invite.title.isNullOrBlank()) {
            Text(
                text = invite.link,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        inviteMeta(invite)?.let { meta ->
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!invite.publicJoinRequests) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        scope.launch {
                            clipboard.setClipEntry(
                                ClipEntry(
                                    android.content.ClipData.newPlainText("text", invite.link),
                                ),
                            )
                        }
                    },
                ) {
                    Text(stringResource(R.string.profile_copy))
                }
                if (!invite.revoked) {
                    TextButton(
                        onClick = { showEdit = true },
                        enabled = !state.inviteBusy,
                    ) {
                        Text(stringResource(R.string.profile_invite_edit))
                    }
                    TextButton(
                        onClick = {
                            component.onEditInvite(invite.link, null, null, null, null, true)
                        },
                        enabled = !state.inviteBusy,
                    ) {
                        Text(stringResource(R.string.profile_invite_revoke))
                    }
                }
                TextButton(
                    onClick = { component.onOpenImporters(invite.link) },
                ) {
                    Text(stringResource(R.string.profile_invite_joined))
                }
                if (invite.revoked) {
                    TextButton(
                        onClick = { showDelete = true },
                        enabled = !state.inviteBusy,
                    ) {
                        Text(stringResource(R.string.profile_invite_delete))
                    }
                }
            }
        }
    }
    if (showEdit) {
        InviteFormDialog(
            invite = invite,
            busy = state.inviteBusy,
            error = state.inviteError,
            mutationCount = state.inviteMutationCount,
            onDismiss = { showEdit = false },
            onSubmit = { values ->
                component.onEditInvite(
                    invite.link,
                    values.title,
                    values.expireDate,
                    values.usageLimit,
                    values.requestNeeded,
                    false,
                )
            },
        )
    }
    if (showDelete) {
        var submitted by remember { mutableStateOf(false) }
        val initialMutationCount = remember { state.inviteMutationCount }
        LaunchedEffect(state.inviteMutationCount) {
            if (submitted && state.inviteMutationCount != initialMutationCount) {
                showDelete = false
            }
        }
        AppAlertDialog(
            onDismissRequest = { if (!state.inviteBusy) showDelete = false },
            title = { Text(stringResource(R.string.profile_invite_delete_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.profile_invite_delete_text))
                    state.inviteError?.takeIf { submitted }?.let { error ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        submitted = true
                        component.onDeleteInvite(invite.link)
                    },
                    enabled = !state.inviteBusy,
                ) {
                    if (state.inviteBusy && submitted) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(stringResource(R.string.profile_invite_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDelete = false },
                    enabled = !state.inviteBusy,
                ) {
                    Text(stringResource(R.string.profile_edit_cancel))
                }
            },
        )
    }
}

@Composable
private fun inviteMeta(invite: ChatInviteLink): String? {
    val parts = mutableListOf<String>()
    if (invite.revoked) parts += stringResource(R.string.profile_invites_revoked)
    if (invite.permanent) parts += stringResource(R.string.profile_invite_permanent)
    if (invite.requestNeeded) parts += stringResource(R.string.profile_invite_request_needed)
    val usage = invite.usage
    val limit = invite.usageLimit
    when {
        usage != null && limit != null ->
            parts += stringResource(R.string.profile_invite_usage_limited, usage, limit)

        usage != null -> parts += stringResource(R.string.profile_invite_usage, usage)
        limit != null -> parts += stringResource(R.string.profile_invite_usage_limited, 0, limit)
    }
    invite.requested?.takeIf { it > 0 }?.let { requested ->
        parts += stringResource(R.string.profile_invite_requested_count, requested)
    }
    invite.expireDate?.let { expire ->
        parts += stringResource(
            R.string.profile_invite_expires,
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(expire.toLong() * 1000L)),
        )
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
private fun JoinRequestsHeader(state: ProfileStore.State, component: ProfileComponent) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
        Text(
            text = if (state.joinRequestsCount > 0) {
                "${stringResource(R.string.profile_join_requests)} ${state.joinRequestsCount}"
            } else {
                stringResource(R.string.profile_join_requests)
            },
            style = MaterialTheme.typography.titleMedium,
        )
        if (state.joinRequests.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { component.onResolveAllJoinRequests(true) },
                    enabled = !state.inviteBusy,
                ) {
                    Text(stringResource(R.string.profile_join_approve_all))
                }
                TextButton(
                    onClick = { component.onResolveAllJoinRequests(false) },
                    enabled = !state.inviteBusy,
                ) {
                    Text(stringResource(R.string.profile_join_reject_all))
                }
            }
        }
    }
}

@Composable
private fun JoinRequestRow(
    request: ChatInviteImporter,
    state: ProfileStore.State,
    component: ProfileComponent,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        ImporterRow(request, component)
        Row(
            modifier = Modifier.padding(start = 76.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = { component.onResolveJoinRequest(request.userId, true) },
                enabled = !state.inviteBusy,
            ) {
                Text(stringResource(R.string.profile_join_approve))
            }
            TextButton(
                onClick = { component.onResolveJoinRequest(request.userId, false) },
                enabled = !state.inviteBusy,
            ) {
                Text(stringResource(R.string.profile_join_reject))
            }
        }
    }
}

@Composable
private fun ImporterRow(
    importer: ChatInviteImporter,
    component: ProfileComponent,
    modifier: Modifier = Modifier,
) {
    PeerPickerRow(
        modifier = modifier,
        title = importer.name.ifBlank {
            importer.username?.let { "@$it" }
                ?: stringResource(R.string.profile_unknown_user)
        },
        subtitle = listOfNotNull(
            importer.username?.takeIf { importer.name.isNotBlank() }?.let { "@$it" },
            importer.about?.takeIf { it.isNotBlank() },
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(importer.date.toLong() * 1000L)),
        ).joinToString(" · "),
    )
}

@Composable
private fun ImportersDialog(state: ProfileStore.State, component: ProfileComponent) {
    var query by remember { mutableStateOf("") }
    val visible = state.importers.filter { importer ->
        query.isBlank() || importer.name.contains(query, ignoreCase = true) ||
            importer.username?.contains(query, ignoreCase = true) == true
    }
    PeerPickerSheet(
        title = stringResource(R.string.profile_invite_joined),
        onDismiss = component::onCloseImporters,
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.profile_manage_search),
        searchCloseLabel = stringResource(CoreR.string.search_close),
        header = {
            state.importersError?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        },
        footer = {
            TextButton(
                onClick = component::onCloseImporters,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(stringResource(R.string.profile_edit_cancel))
            }
        },
    ) {
        when {
            state.importers.isEmpty() && state.importersLoading -> item(key = "importers-loading") {
                Box(listItemMotion(index = 0)) { PanelLoading() }
            }
            visible.isEmpty() -> item(key = "importers-empty") {
                Text(
                    text = stringResource(R.string.profile_invite_importers_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = listItemMotion(index = 0)
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
            else -> itemsIndexed(
                items = visible,
                key = { _, importer -> importer.userId.value },
                contentType = { _, _ -> "importer" },
            ) { index, importer ->
                ImporterRow(
                    importer,
                    component,
                    modifier = listItemMotion(index = index),
                )
            }
        }
        if (state.importers.size < state.importersCount) {
            item(key = "importers-more") {
                TextButton(
                    onClick = component::onLoadMoreImporters,
                    enabled = !state.importersLoading,
                    modifier = listItemMotion(index = 0).fillMaxWidth(),
                ) {
                    if (state.importersLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(stringResource(R.string.profile_show_more))
                }
            }
        }
    }
}

@Composable
private fun InviteFormDialog(
    invite: ChatInviteLink?,
    busy: Boolean,
    error: String?,
    mutationCount: Int,
    onDismiss: () -> Unit,
    onSubmit: (InviteFormValues) -> Unit,
) {
    var submitted by remember { mutableStateOf(false) }
    val initialMutationCount = remember { mutationCount }
    LaunchedEffect(mutationCount) {
        if (submitted && mutationCount != initialMutationCount) onDismiss()
    }
    val nowSeconds = remember { System.currentTimeMillis() / 1000L }
    val initialExpireDays = remember(invite) {
        invite?.expireDate?.let { expire ->
            val remaining = expire.toLong() - nowSeconds
            if (remaining <= 0) "" else ((remaining + 86_399L) / 86_400L).toString()
        }.orEmpty()
    }
    var title by remember(invite) { mutableStateOf(invite?.title.orEmpty()) }
    var expireDays by remember(invite) { mutableStateOf(initialExpireDays) }
    var usageLimit by remember(invite) {
        mutableStateOf(invite?.usageLimit?.toString().orEmpty())
    }
    var requestNeeded by remember(invite) { mutableStateOf(invite?.requestNeeded ?: false) }
    var invalid by remember { mutableStateOf(false) }

    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                stringResource(
                    if (invite == null) {
                        R.string.profile_invites_create
                    } else {
                        R.string.profile_invite_edit
                    },
                ),
            )
        },
        text = {
            Column(modifier = Modifier.verticalScrollWithFadingEdges()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.profile_invite_title_label)) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = expireDays,
                    onValueChange = { expireDays = it },
                    label = { Text(stringResource(R.string.profile_invite_expire_days)) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = usageLimit,
                    onValueChange = { usageLimit = it },
                    label = { Text(stringResource(R.string.profile_invite_usage_limit)) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.profile_invite_request_needed),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = requestNeeded,
                        onCheckedChange = { requestNeeded = it },
                        enabled = !busy,
                    )
                }
                if (invalid) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.profile_invite_form_invalid),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                error?.takeIf { submitted && !busy }?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val values = parseInviteForm(
                        title = title,
                        expireDays = expireDays,
                        usageLimit = usageLimit,
                        requestNeeded = requestNeeded,
                        nowSeconds = System.currentTimeMillis() / 1000L,
                        editing = invite != null,
                    )
                    if (values == null) {
                        invalid = true
                    } else if (invite == null) {
                        submitted = true
                        onSubmit(values)
                    } else {
                        submitted = true
                        // Untouched fields stay unchanged on the server.
                        onSubmit(
                            InviteFormValues(
                                // A cleared title is sent as "" so the server
                                // removes it; untouched stays null.
                                title = title.trim().takeIf { title != invite.title.orEmpty() },
                                expireDate = values.expireDate
                                    .takeIf { expireDays != initialExpireDays },
                                usageLimit = values.usageLimit.takeIf {
                                    usageLimit != invite.usageLimit?.toString().orEmpty()
                                },
                                requestNeeded = requestNeeded
                                    .takeIf { it != invite.requestNeeded },
                            ),
                        )
                    }
                },
                enabled = !busy,
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(stringResource(R.string.profile_edit_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.profile_edit_cancel))
            }
        },
    )
}
