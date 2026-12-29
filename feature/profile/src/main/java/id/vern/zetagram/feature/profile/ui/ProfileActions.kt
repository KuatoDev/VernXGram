package id.vern.zetagram.feature.profile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.feature.profile.ProfileStore
import id.vern.zetagram.feature.profile.R

@Composable
internal fun ProfileUserActions(
    profile: Profile,
    state: ProfileStore.State,
    onBlock: () -> Unit,
    onUnblock: () -> Unit,
    onAddContact: (String, String) -> Unit,
    onStartSecretChat: () -> Unit = {},
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (profile.isSelf || profile.id.value <= 0 ||
        profile.kind in setOf("chat", "group", "channel")
    ) {
        return
    }
    var confirmBlock by rememberSaveable { mutableStateOf(false) }
    var showAddContact by rememberSaveable { mutableStateOf(false) }
    var firstName by rememberSaveable(profile.id.value) {
        mutableStateOf(profile.firstName.orEmpty())
    }
    var lastName by rememberSaveable(profile.id.value) {
        mutableStateOf(profile.lastName.orEmpty())
    }
    LaunchedEffect(state.contactSavedCount) {
        if (state.contactSavedCount > 0) showAddContact = false
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = { showAddContact = true },
                enabled = !state.actionSaving,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = null)
                Text(
                    text = stringResource(R.string.profile_add_contact),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            if (profile.blockedByMe) {
                Button(
                    onClick = onUnblock,
                    enabled = !state.actionSaving,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Block, contentDescription = null)
                    Text(
                        text = stringResource(
                            if (profile.isBot) {
                                R.string.profile_restart_bot
                            } else {
                                R.string.profile_unblock_user
                            },
                        ),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            } else {
                OutlinedButton(
                    onClick = { confirmBlock = true },
                    enabled = !state.actionSaving,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Outlined.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = stringResource(
                            if (profile.isBot) {
                                R.string.profile_stop_bot
                            } else {
                                R.string.profile_block_user
                            },
                        ),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
        if (!profile.isBot) {
            OutlinedButton(
                onClick = onStartSecretChat,
                enabled = !state.actionSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null)
                Text(
                    text = stringResource(R.string.profile_start_secret_chat),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (state.actionSaving) {
            CircularProgressIndicator(modifier = Modifier.padding(top = 12.dp))
        }
        state.actionError?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    if (confirmBlock) {
        AppAlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = {
                Text(
                    stringResource(
                        if (profile.isBot) {
                            R.string.profile_stop_bot_confirm_title
                        } else {
                            R.string.profile_block_confirm_title
                        },
                    ),
                )
            },
            text = {
                Text(stringResource(R.string.profile_block_confirm_text, profile.title))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmBlock = false
                        onBlock()
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (profile.isBot) {
                                R.string.profile_stop_bot
                            } else {
                                R.string.profile_block_user
                            },
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmBlock = false }) {
                    Text(stringResource(R.string.profile_action_cancel))
                }
            },
        )
    }
    if (showAddContact) {
        AppAlertDialog(
            onDismissRequest = { showAddContact = false },
            title = { Text(stringResource(R.string.profile_add_contact)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = firstName,
                        onValueChange = { firstName = it },
                        label = { Text(stringResource(R.string.profile_contact_first_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = lastName,
                        onValueChange = { lastName = it },
                        label = { Text(stringResource(R.string.profile_contact_last_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    state.actionError?.let { error ->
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
                    onClick = { onAddContact(firstName, lastName) },
                    enabled = firstName.isNotBlank() && !state.actionSaving,
                ) {
                    Text(stringResource(R.string.profile_add_contact_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddContact = false
                        onClearError()
                    },
                ) {
                    Text(stringResource(R.string.profile_action_cancel))
                }
            },
        )
    }
}
