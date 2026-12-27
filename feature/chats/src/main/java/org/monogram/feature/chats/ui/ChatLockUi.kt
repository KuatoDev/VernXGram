package org.monogram.feature.chats.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.monogram.core.common.ChatLock
import org.monogram.core.ui.AppearanceMode
import org.monogram.core.ui.components.ChatRowMetrics
import org.monogram.core.ui.theme.LocalAppearanceTokens
import org.monogram.core.ui.theme.appearanceSurface
import org.monogram.feature.chats.R

/** Entry row for the locked-chats vault. Shows no count, names or previews. */
@Composable
internal fun LockedChatsRow(
    sessionUnlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppearanceTokens.current
    val material = tokens.mode == AppearanceMode.MaterialDesign3
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ChatRowHeight)
                .padding(
                    horizontal = ChatRowMetrics.SideInset,
                    vertical = ChatRowMetrics.ContainerPaddingV,
                ).then(
                    if (material) {
                        Modifier
                            .clip(RoundedCornerShape(ChatRowMetrics.Corner))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(tokens.cornerRadius))
                            .appearanceSurface(
                                tokens = tokens,
                                shape = RoundedCornerShape(tokens.cornerRadius),
                                containerColor = tokens.surfaceContainerWithAlpha,
                                elevated = tokens.mode == AppearanceMode.Neumorphism,
                            )
                    },
                )
                .clickable(onClick = onClick)
                .padding(
                    horizontal = ChatRowMetrics.ContentPaddingH,
                    vertical = ChatRowMetrics.ContentPaddingV,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(ChatRowAvatarSize)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (material) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            tokens.surfaceContainerHigh.copy(alpha = tokens.surfaceAlpha)
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (sessionUnlocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.chats_locked_chats),
                style = MaterialTheme.typography.titleSmallEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    stringResource(
                        if (sessionUnlocked) {
                            R.string.chats_locked_chats_shown
                        } else {
                            R.string.chats_locked_chats_hidden
                        },
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Asks for the vault password, or the device credential (fingerprint, face,
 * PIN, pattern) through the system keyguard when the device has one set.
 * Calls [onUnlocked] only after a real check passed.
 */
@Composable
fun ChatLockAuthDialog(
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val wrongPassword = stringResource(R.string.chats_lock_wrong_password)
    val keyguard = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val credentialLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            ChatLock.endCredentialPrompt()
            if (result.resultCode == Activity.RESULT_OK) {
                ChatLock.unlockSession()
                onUnlocked()
            }
        }
    val deviceCredentialAvailable = keyguard?.isDeviceSecure == true
    fun submit() {
        if (busy || password.isEmpty()) return
        busy = true
        val attempt = password.toCharArray()
        scope.launch {
            val result = withContext(Dispatchers.Default) { ChatLock.verify(attempt) }
            attempt.fill('\u0000')
            busy = false
            when (result) {
                ChatLock.VerifyResult.Success -> onUnlocked()
                ChatLock.VerifyResult.WrongPassword -> {
                    error = wrongPassword
                    password = ""
                }
                is ChatLock.VerifyResult.LockedOut -> {
                    error =
                        context.getString(
                            R.string.chats_lock_try_again_seconds,
                            (result.remainingMs / 1000).coerceAtLeast(1),
                        )
                    password = ""
                }
                ChatLock.VerifyResult.NoPassword -> onDismiss()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
        title = { Text(stringResource(R.string.chats_locked_chats)) },
        text = {
            Column {
                Text(stringResource(R.string.chats_lock_enter_password))
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.chats_lock_password)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(message) } },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (deviceCredentialAvailable) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            val title = context.getString(R.string.chats_locked_chats)
                            val intent = keyguard?.createConfirmDeviceCredentialIntent(title, null)
                            if (intent != null) {
                                // The prompt stops the activity; mark it first so
                                // that stop does not cancel the pending unlock.
                                ChatLock.beginCredentialPrompt()
                                try {
                                    credentialLauncher.launch(intent)
                                } catch (_: Exception) {
                                    ChatLock.endCredentialPrompt()
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Outlined.Fingerprint, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.chats_lock_use_fingerprint))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = !busy && password.isNotEmpty()) {
                Text(stringResource(R.string.chats_lock_unlock))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.chats_share_cancel))
            }
        },
    )
}

/** First lock: create the vault password. The session starts unlocked. */
@Composable
internal fun ChatLockSetupDialog(
    onCreated: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val tooShort =
        stringResource(R.string.chats_lock_password_too_short, ChatLock.MIN_PASSWORD_LENGTH)
    val differ = stringResource(R.string.chats_lock_passwords_differ)
    fun submit() {
        if (busy) return
        when {
            password.length < ChatLock.MIN_PASSWORD_LENGTH -> error = tooShort
            password != confirmation -> error = differ
            else -> {
                busy = true
                val attempt = password.toCharArray()
                scope.launch {
                    val created =
                        withContext(Dispatchers.Default) { ChatLock.setPassword(attempt) }
                    attempt.fill('\u0000')
                    busy = false
                    if (created) onCreated() else onDismiss()
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
        title = { Text(stringResource(R.string.chats_lock_create_title)) },
        text = {
            Column {
                Text(stringResource(R.string.chats_lock_create_body))
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.chats_lock_password)) },
                    singleLine = true,
                    isError = error != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next,
                        ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirmation,
                    onValueChange = {
                        confirmation = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.chats_lock_confirm_password)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(message) } },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = !busy) {
                Text(stringResource(R.string.chats_lock_set_password))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.chats_share_cancel))
            }
        },
    )
}
