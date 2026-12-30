package id.vern.zetagram.feature.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.models.PrivacyAudience
import id.vern.zetagram.core.models.PrivacyKey
import id.vern.zetagram.core.models.PrivacySettingsValue
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.SearchField
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsCard
import id.vern.zetagram.core.ui.components.horizontalFadingEdges
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.feature.settings.PrivacySettingsStore
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.feature.settings.SettingsComponent

internal fun LazyListScope.privacySettingsItems(
    component: SettingsComponent,
    isPremium: Boolean? = null,
) {
    item(key = "privacy-settings-body") {
        PrivacySettingsBody(component, isPremium)
    }
}

@Composable
private fun PrivacySettingsBody(component: SettingsComponent, isPremium: Boolean? = null) {
    val state by component.privacySettings.collectAsStateWithLifecycle()
    LaunchedEffect(component) {
        component.onPrivacySettings(PrivacySettingsStore.Intent.Refresh)
    }
    Column {
        PrivacyOptionsSection(component, state, isPremium)
        SectionHeader(stringResource(R.string.settings_privacy_default_reaction))
        SettingsCard(position = ItemPosition.STANDALONE) {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                Text(
                    text = stringResource(R.string.settings_privacy_default_reaction_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (state.standardReactions.isEmpty() && (state.defaultReaction?.documentId ?: 0L) == 0L) {
                    if (state.loading) {
                        CircularProgressIndicator(modifier = Modifier.padding(16.dp))
                    }
                } else {
                    val listState = rememberLazyListState()
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().horizontalFadingEdges(listState),
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.defaultReaction?.takeIf { it.documentId != 0L }?.let { custom ->
                            item(key = "custom-default-reaction") {
                                Box(
                                    modifier = Modifier
                                        .height(32.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(
                                            MaterialTheme.colorScheme.secondaryContainer,
                                        )
                                        .semantics { selected = true }
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = custom.emoticon.ifBlank {
                                            stringResource(
                                                R.string.settings_privacy_default_reaction_custom,
                                            )
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                        items(state.standardReactions, key = { it }) { emoticon ->
                            FilterChip(
                                selected = state.defaultReaction?.documentId == 0L &&
                                    state.defaultReaction?.emoticon == emoticon,
                                onClick = {
                                    component.onPrivacySettings(
                                        PrivacySettingsStore.Intent.SetDefaultReaction(emoticon),
                                    )
                                },
                                enabled = !state.savingReaction,
                                label = { Text(emoticon) },
                            )
                        }
                    }
                }
                if (state.savingReaction) {
                    CircularProgressIndicator(modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }

        SectionHeader(stringResource(R.string.settings_privacy_blocked_users))
        SettingsCard(position = ItemPosition.STANDALONE) {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                when {
                    state.loading && !state.blockedLoaded -> {
                        CircularProgressIndicator(modifier = Modifier.padding(16.dp))
                    }

                    state.blockedLoaded && state.blocked.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.settings_privacy_blocked_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    else -> {
                        var blockedQuery by remember { mutableStateOf("") }
                        SearchField(
                            query = blockedQuery,
                            onQueryChanged = { blockedQuery = it },
                            placeholder = stringResource(R.string.settings_privacy_picker_search),
                            closeLabel = stringResource(R.string.settings_privacy_picker_search_clear),
                        )
                        val listState2 = rememberLazyListState()
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 384.dp).verticalFadingEdges(listState2),
                            state = listState2,
                        ) {
                        items(
                            state.blocked.filter { peer ->
                                blockedQuery.isBlank() ||
                                    peer.title.contains(blockedQuery, ignoreCase = true) ||
                                    peer.username?.contains(blockedQuery, ignoreCase = true) == true
                            },
                            key = { it.id.value },
                            contentType = { "blocked-peer" },
                        ) { peer ->
                            PeerPickerRow(
                                title = peer.title,
                                subtitle = peer.username?.takeIf { it.isNotBlank() }
                                    ?.let { "@$it" },
                                trailing = if (peer.canUnblock) {
                                    {
                                        OutlinedButton(
                                            onClick = {
                                                component.onPrivacySettings(
                                                    PrivacySettingsStore.Intent.Unblock(peer.id),
                                                )
                                            },
                                            enabled = state.unblockingId == null,
                                        ) {
                                            Text(stringResource(R.string.settings_privacy_unblock))
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                        }
                        if (state.blockedNextOffset != null) {
                            Button(
                                onClick = {
                                    component.onPrivacySettings(
                                        PrivacySettingsStore.Intent.LoadMoreBlocked,
                                    )
                                },
                                enabled = !state.loadingMore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Text(stringResource(R.string.settings_privacy_blocked_load_more))
                            }
                        }
                        if (state.loadingMore || state.unblockingId != null) {
                            CircularProgressIndicator(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
                state.error?.let {
                    Text(
                        text = stringResource(R.string.settings_privacy_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    OutlinedButton(
                        onClick = {
                            component.onPrivacySettings(PrivacySettingsStore.Intent.Refresh)
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Text(stringResource(R.string.settings_privacy_retry))
                    }
                }
            }
        }
    }
}

private val privacyKeyOrder = listOf(
    PrivacyKey.PhoneNumber,
    PrivacyKey.AddedByPhone,
    PrivacyKey.StatusTimestamp,
    PrivacyKey.ProfilePhoto,
    PrivacyKey.About,
    PrivacyKey.Birthday,
    PrivacyKey.Forwards,
    PrivacyKey.PhoneCall,
    PrivacyKey.PhoneP2P,
    PrivacyKey.ChatInvite,
    PrivacyKey.VoiceMessages,
    PrivacyKey.StarGiftsAutoSave,
    PrivacyKey.NoPaidMessages,
    PrivacyKey.SavedMusic,
)

private fun privacyKeyLabel(key: PrivacyKey): Int = when (key) {
    PrivacyKey.PhoneNumber -> R.string.settings_privacy_key_phone_number
    PrivacyKey.AddedByPhone -> R.string.settings_privacy_key_added_by_phone
    PrivacyKey.StatusTimestamp -> R.string.settings_privacy_key_status_timestamp
    PrivacyKey.ProfilePhoto -> R.string.settings_privacy_key_profile_photo
    PrivacyKey.About -> R.string.settings_privacy_key_about
    PrivacyKey.Birthday -> R.string.settings_privacy_key_birthday
    PrivacyKey.Forwards -> R.string.settings_privacy_key_forwards
    PrivacyKey.PhoneCall -> R.string.settings_privacy_key_phone_call
    PrivacyKey.PhoneP2P -> R.string.settings_privacy_key_phone_p2p
    PrivacyKey.ChatInvite -> R.string.settings_privacy_key_chat_invite
    PrivacyKey.VoiceMessages -> R.string.settings_privacy_key_voice_messages
    PrivacyKey.StarGiftsAutoSave -> R.string.settings_privacy_key_star_gifts_auto_save
    PrivacyKey.NoPaidMessages -> R.string.settings_privacy_key_no_paid_messages
    PrivacyKey.SavedMusic -> R.string.settings_privacy_key_saved_music
}

private fun privacyAudienceLabel(audience: PrivacyAudience): Int = when (audience) {
    PrivacyAudience.Everybody -> R.string.settings_privacy_audience_everybody
    PrivacyAudience.MyContacts -> R.string.settings_privacy_audience_my_contacts
    PrivacyAudience.Nobody -> R.string.settings_privacy_audience_nobody
}

private data class EditingExceptions(val key: PrivacyKey, val always: Boolean)

@Composable
private fun PrivacyOptionsSection(
    component: SettingsComponent,
    state: PrivacySettingsStore.State,
    isPremium: Boolean? = null,
) {
    var editing by remember { mutableStateOf<EditingExceptions?>(null) }
    privacyKeyOrder.forEach { key ->
        // Restricting voice messages and requiring paid messages are
        // Premium; a restrictive value already set stays visible to undo.
        val premiumKey = key == PrivacyKey.VoiceMessages || key == PrivacyKey.NoPaidMessages
        val restrictive = state.privacy[key]?.let {
            it.audience != PrivacyAudience.Everybody ||
                it.neverAllowUserIds.isNotEmpty() || it.neverAllowChatIds.isNotEmpty()
        } == true
        if (premiumKey && isPremium == false && !restrictive) return@forEach
        SectionHeader(stringResource(privacyKeyLabel(key)))
        SettingsCard(position = ItemPosition.STANDALONE) {
            PrivacyOptionRow(
                value = state.privacy[key],
                loading = key in state.privacyLoading,
                saving = key in state.privacySaving,
                error = state.privacyErrors[key],
                onAudience = { audience ->
                    state.privacy[key]?.let { current ->
                        if (current.audience != audience) {
                            component.onPrivacySettings(
                                PrivacySettingsStore.Intent.UpdatePrivacy(
                                    current.copy(
                                        audience = audience,
                                        disallowContacts = current.disallowContacts &&
                                            audience != PrivacyAudience.MyContacts,
                                    ),
                                ),
                            )
                        }
                    }
                },
                onToggleCloseFriends = { allowed ->
                    state.privacy[key]?.let { current ->
                        component.onPrivacySettings(
                            PrivacySettingsStore.Intent.UpdatePrivacy(
                                current.copy(allowCloseFriends = allowed),
                            ),
                        )
                    }
                },
                onTogglePremium = { allowed ->
                    state.privacy[key]?.let { current ->
                        component.onPrivacySettings(
                            PrivacySettingsStore.Intent.UpdatePrivacy(
                                current.copy(allowPremium = allowed),
                            ),
                        )
                    }
                },
                onToggleBots = { allowed ->
                    state.privacy[key]?.let { current ->
                        component.onPrivacySettings(
                            PrivacySettingsStore.Intent.UpdatePrivacy(
                                current.copy(bots = allowed),
                            ),
                        )
                    }
                },
                onToggleDisallowContacts = { disallowed ->
                    state.privacy[key]?.let { current ->
                        component.onPrivacySettings(
                            PrivacySettingsStore.Intent.UpdatePrivacy(
                                current.copy(disallowContacts = disallowed),
                            ),
                        )
                    }
                },
                onEditExceptions = { always -> editing = EditingExceptions(key, always) },
                onRetry = {
                    component.onPrivacySettings(PrivacySettingsStore.Intent.RetryPrivacy(key))
                },
            )
        }
    }
    editing?.let { target ->
        val value = state.privacy[target.key]
        if (value != null) {
            PrivacyExceptionsSheet(
                value = value,
                always = target.always,
                state = state,
                saving = target.key in state.privacySaving,
                error = state.privacyErrors[target.key],
                onDismiss = { editing = null },
                onSave = { userIds, chatIds ->
                    val updated = if (target.always) {
                        value.copy(
                            alwaysAllowUserIds = userIds,
                            alwaysAllowChatIds = chatIds,
                        )
                    } else {
                        value.copy(
                            neverAllowUserIds = userIds,
                            neverAllowChatIds = chatIds,
                        )
                    }
                    component.onPrivacySettings(
                        PrivacySettingsStore.Intent.UpdatePrivacy(updated),
                    )
                },
            )
        }
    }
}

@Composable
private fun PrivacyOptionRow(
    value: PrivacySettingsValue?,
    loading: Boolean,
    saving: Boolean,
    error: String?,
    onAudience: (PrivacyAudience) -> Unit,
    onToggleCloseFriends: (Boolean) -> Unit,
    onTogglePremium: (Boolean) -> Unit,
    onToggleBots: (Boolean) -> Unit,
    onToggleDisallowContacts: (Boolean) -> Unit,
    onEditExceptions: (Boolean) -> Unit,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = 12.dp)) {
        if (value == null) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp))
            }
            error?.let {
                PrivacyErrorText()
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Text(stringResource(R.string.settings_privacy_retry))
                }
            }
            return@Column
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PrivacyAudience.entries.forEach { audience ->
                FilterChip(
                    selected = value.audience == audience,
                    onClick = { onAudience(audience) },
                    enabled = !saving && !loading,
                    label = { Text(stringResource(privacyAudienceLabel(audience))) },
                )
            }
            if (saving) {
                CircularProgressIndicator()
            }
        }
        error?.let {
            PrivacyErrorText()
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(stringResource(R.string.settings_privacy_retry))
            }
        }
        PrivacyExceptionsRow(
            label = stringResource(R.string.settings_privacy_always_allow),
            userIds = value.alwaysAllowUserIds,
            chatIds = value.alwaysAllowChatIds,
            enabled = !saving && !loading,
            onEdit = { onEditExceptions(true) },
        )
        PrivacyExceptionsRow(
            label = stringResource(R.string.settings_privacy_never_allow),
            userIds = value.neverAllowUserIds,
            chatIds = value.neverAllowChatIds,
            enabled = !saving && !loading,
            onEdit = { onEditExceptions(false) },
        )
        PrivacySwitchRow(
            label = stringResource(R.string.settings_privacy_close_friends),
            checked = value.allowCloseFriends,
            enabled = !saving && !loading,
            onCheckedChange = onToggleCloseFriends,
        )
        PrivacySwitchRow(
            label = stringResource(R.string.settings_privacy_premium),
            checked = value.allowPremium,
            enabled = !saving && !loading,
            onCheckedChange = onTogglePremium,
        )
        value.bots?.let { bots ->
            PrivacySwitchRow(
                label = stringResource(R.string.settings_privacy_bots),
                checked = bots,
                enabled = !saving && !loading,
                onCheckedChange = onToggleBots,
            )
        }
        if (value.disallowContacts) {
            PrivacySwitchRow(
                label = stringResource(R.string.settings_privacy_disallow_contacts),
                checked = true,
                enabled = !saving && !loading,
                onCheckedChange = onToggleDisallowContacts,
            )
        }
    }
}

@Composable
private fun PrivacyErrorText() {
    Text(
        text = stringResource(R.string.settings_privacy_error),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun PrivacyExceptionsRow(
    label: String,
    userIds: List<Long>,
    chatIds: List<Long>,
    enabled: Boolean,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(
                    R.string.settings_privacy_exceptions_summary,
                    userIds.size,
                    chatIds.size,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onEdit, enabled = enabled) {
            Text(stringResource(R.string.settings_privacy_edit))
        }
    }
}

@Composable
private fun PrivacySwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = settingsSwitchColors(),
        )
    }
}

private data class ExceptionPeer(
    val id: Long,
    val title: String,
    val username: String?,
)

@Composable
private fun PrivacyExceptionsSheet(
    value: PrivacySettingsValue,
    always: Boolean,
    state: PrivacySettingsStore.State,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (List<Long>, List<Long>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var saveRequested by remember(value.key, always) { mutableStateOf(false) }
    var sawSaving by remember(value.key, always) { mutableStateOf(false) }
    LaunchedEffect(saving, error, saveRequested) {
        when {
            saveRequested && saving -> sawSaving = true
            saveRequested && sawSaving && !saving -> {
                saveRequested = false
                sawSaving = false
                if (error == null) onDismiss()
            }
        }
    }
    var selectedUsers by remember(value.key, always) {
        mutableStateOf(
            (if (always) value.alwaysAllowUserIds else value.neverAllowUserIds).toSet(),
        )
    }
    var selectedChats by remember(value.key, always) {
        mutableStateOf(
            (if (always) value.alwaysAllowChatIds else value.neverAllowChatIds).toSet(),
        )
    }
    val initialUsers = remember(value.key, always) {
        (if (always) value.alwaysAllowUserIds else value.neverAllowUserIds).toSet()
    }
    val initialChats = remember(value.key, always) {
        (if (always) value.alwaysAllowChatIds else value.neverAllowChatIds).toSet()
    }
    val usersById = linkedMapOf<Long, ExceptionPeer>()
    state.exceptionContacts
        .filter { !it.isGroup && !it.isChannel }
        .forEach { usersById[it.id.value] = ExceptionPeer(it.id.value, it.title, it.username) }
    state.exceptionChats
        .filter { !it.isGroup && !it.isChannel }
        .forEach { chat ->
            usersById.putIfAbsent(
                chat.id.value,
                ExceptionPeer(chat.id.value, chat.title, null),
            )
        }
    initialUsers.forEach { id ->
        if (id !in usersById) {
            usersById[id] = ExceptionPeer(
                id,
                stringResource(R.string.settings_privacy_user_id, id),
                null,
            )
        }
    }
    val users = usersById.values.sortedBy { it.title.lowercase() }
    val chatsById = linkedMapOf<Long, ExceptionPeer>()
    state.exceptionChats
        .filter { it.isGroup || it.isChannel }
        .forEach { chat ->
            chatsById[chat.id.value] = ExceptionPeer(chat.id.value, chat.title, null)
        }
    initialChats.forEach { id ->
        if (id !in chatsById) {
            chatsById[id] = ExceptionPeer(
                id,
                stringResource(R.string.settings_privacy_chat_id, id),
                null,
            )
        }
    }
    val chats = chatsById.values.sortedBy { it.title.lowercase() }
    val needle = query.trim().removePrefix("@")
    fun matches(peer: ExceptionPeer): Boolean =
        needle.isEmpty() || peer.title.contains(needle, ignoreCase = true) ||
            peer.username?.contains(needle, ignoreCase = true) == true
    val shownUsers = users.filter(::matches)
    val shownChats = chats.filter(::matches)
    AppModalSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        modifier = Modifier.fillMaxHeight(0.92f),
    ) {
        Text(
            text = stringResource(
                if (always) {
                    R.string.settings_privacy_always_allow
                } else {
                    R.string.settings_privacy_never_allow
                },
            ) + " · " + stringResource(privacyKeyLabel(value.key)),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        SearchField(
            query = query,
            onQueryChanged = { query = it },
            placeholder = stringResource(R.string.settings_privacy_picker_search),
            closeLabel = stringResource(R.string.settings_privacy_picker_search_clear),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (state.exceptionPeersLoading) {
            CircularProgressIndicator(modifier = Modifier.padding(16.dp))
        }
        state.exceptionPeersError?.let { PrivacyErrorText() }
        if (!state.exceptionPeersLoading && shownUsers.isEmpty() && shownChats.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_privacy_picker_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        val listState3 = rememberLazyListState()
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f).verticalFadingEdges(listState3),
            state = listState3,
        ) {
            if (shownUsers.isNotEmpty()) {
                item(key = "exception-users-header") {
                    SectionHeader(stringResource(R.string.settings_privacy_picker_users))
                }
                items(shownUsers, key = { "user-${it.id}" }) { peer ->
                    ExceptionPeerRow(
                        peer = peer,
                        checked = peer.id in selectedUsers,
                        onToggle = { checked ->
                            selectedUsers =
                                if (checked) selectedUsers + peer.id else selectedUsers - peer.id
                        },
                    )
                }
            }
            if (shownChats.isNotEmpty()) {
                item(key = "exception-chats-header") {
                    SectionHeader(stringResource(R.string.settings_privacy_picker_chats))
                }
                items(shownChats, key = { "chat-${it.id}" }) { peer ->
                    ExceptionPeerRow(
                        peer = peer,
                        checked = peer.id in selectedChats,
                        onToggle = { checked ->
                            selectedChats =
                                if (checked) selectedChats + peer.id else selectedChats - peer.id
                        },
                    )
                }
            }
        }
        error?.let { PrivacyErrorText() }
        if (saving) {
            CircularProgressIndicator(modifier = Modifier.padding(horizontal = 16.dp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                onClick = onDismiss,
                enabled = !saving,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.settings_cancel))
            }
            Button(
                onClick = {
                    saveRequested = true
                    onSave(selectedUsers.toList(), selectedChats.toList())
                },
                enabled = !saving && !saveRequested,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.settings_save))
            }
        }
    }
}

@Composable
private fun ExceptionPeerRow(
    peer: ExceptionPeer,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    PeerPickerRow(
        title = peer.title,
        subtitle = peer.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
        selected = checked,
        onClick = { onToggle(!checked) },
    )
}
