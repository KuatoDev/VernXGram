package id.vern.xgram.feature.profile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import id.vern.xgram.core.ui.components.AppScaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.vern.xgram.core.models.Profile
import id.vern.xgram.core.models.UploadItem
import id.vern.xgram.core.ui.components.PeerAvatar
import id.vern.xgram.core.ui.components.SectionHeader
import id.vern.xgram.core.ui.components.SettingsCard
import id.vern.xgram.core.ui.components.SettingsStaggerScope
import id.vern.xgram.core.ui.components.verticalFadingEdges
import id.vern.xgram.feature.profile.ProfileExtrasStore
import id.vern.xgram.feature.profile.R
import id.vern.xgram.network.http.MediaRepository
import java.io.File
import id.vern.xgram.core.ui.components.AppTopBar

/**
 * Full-screen Edit profile, the way Telegram presents it: one card per
 * category on a scrolling page with its own top bar and save bar, instead
 * of every editor stacked inside a single alert dialog. Saving is exactly
 * the old flow: the main fields go through [onSave] once, and each extras
 * editor keeps applying its own intent the moment it is picked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileEditScreen(
    profile: Profile,
    avatarFile: File?,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, UploadItem?) -> Unit,
    extrasState: ProfileExtrasStore.State = ProfileExtrasStore.State(),
    mediaRepository: MediaRepository? = null,
    onExtrasIntent: (ProfileExtrasStore.Intent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // A lone "-" is how an unset name arrives; it is not a name the user
    // typed, so the field starts empty. Saving an untouched empty field
    // sends the original value back, so the save flow sees no change.
    var firstName by remember(profile.id) {
        mutableStateOf(profile.firstName.displayNamePart())
    }
    var lastName by remember(profile.id) {
        mutableStateOf(profile.lastName.displayNamePart())
    }
    var bio by remember(profile.id) { mutableStateOf(profile.about.orEmpty()) }
    var username by remember(profile.id) { mutableStateOf(profile.username.orEmpty()) }
    var photo by remember(profile.id) { mutableStateOf<UploadItem?>(null) }
    var copying by remember { mutableStateOf(false) }
    var copyError by remember { mutableStateOf<String?>(null) }

    AppScaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppTopBar(
                windowInsets = WindowInsets.statusBars,
                title = {
                    Text(
                        text = stringResource(R.string.profile_edit),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss, enabled = !saving) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.profile_back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !saving,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.profile_edit_cancel))
                    }
                    Button(
                        onClick = {
                            onSave(
                                firstName.restoreNamePart(profile.firstName),
                                lastName.restoreNamePart(profile.lastName),
                                bio,
                                username,
                                photo,
                            )
                        },
                        enabled = !saving && !copying,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (saving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.size(8.dp))
                        }
                        Text(stringResource(R.string.profile_edit_save))
                    }
                }
            }
        },
    ) { inner ->
        SettingsStaggerScope {
            val listState = rememberLazyListState()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding().verticalFadingEdges(listState),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = inner.calculateTopPadding() + 8.dp,
                    bottom = inner.calculateBottomPadding() + 24.dp,
                ),
            ) {
                item(key = "identity") {
                    Column {
                        SettingsCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                PeerAvatar(
                                    title = profile.title,
                                    size = 96.dp,
                                    imageFile = photo?.path?.let(::File) ?: avatarFile,
                                )
                                Spacer(Modifier.height(16.dp))
                                PhotoPickerButton(
                                    photo = photo,
                                    enabled = !saving,
                                    onPhoto = {
                                        photo = it
                                        copyError = null
                                    },
                                    onError = { copyError = it },
                                    onCopyingChange = { copying = it },
                                )
                                Spacer(Modifier.height(16.dp))
                                EditField(
                                    label = stringResource(
                                        R.string.profile_edit_first_name,
                                    ),
                                    value = firstName,
                                    onValueChange = { firstName = it },
                                    enabled = !saving,
                                    imeAction = ImeAction.Next,
                                )
                                Spacer(Modifier.height(12.dp))
                                EditField(
                                    label = stringResource(
                                        R.string.profile_edit_last_name,
                                    ),
                                    value = lastName,
                                    onValueChange = { lastName = it },
                                    enabled = !saving,
                                    imeAction = ImeAction.Next,
                                )
                                Spacer(Modifier.height(12.dp))
                                EditField(
                                    label = stringResource(R.string.profile_about_label),
                                    value = bio,
                                    onValueChange = { bio = it },
                                    enabled = !saving,
                                    singleLine = false,
                                    minLines = 3,
                                    maxLines = 5,
                                    imeAction = ImeAction.Default,
                                )
                                Spacer(Modifier.height(12.dp))
                                EditField(
                                    label = stringResource(
                                        R.string.profile_username_label,
                                    ),
                                    value = username,
                                    onValueChange = { username = it },
                                    enabled = !saving,
                                    capitalization = KeyboardCapitalization.None,
                                    keyboardType = KeyboardType.Ascii,
                                    imeAction = ImeAction.Done,
                                )
                            }
                        }
                        val shownError = copyError ?: error
                        shownError?.let { message ->
                            Spacer(Modifier.height(12.dp))
                            EditErrorCard(
                                title = stringResource(
                                    if (copyError != null) {
                                        R.string.profile_edit_error_photo_title
                                    } else {
                                        R.string.profile_edit_error_save_title
                                    },
                                ),
                                message = message,
                            )
                        }
                    }
                }
                item(key = "extras") {
                    ProfileExtrasSection(
                        state = extrasState,
                        mediaRepository = mediaRepository,
                        onIntent = onExtrasIntent,
                    )
                }
            }
        }
    }
}

private fun String?.displayNamePart(): String =
    orEmpty().takeUnless { it.trim() == "-" }.orEmpty()

private fun String.restoreNamePart(original: String?): String =
    if (isEmpty() && original?.trim() == "-") original else this

@Composable
private fun EditField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Words,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            keyboardType = keyboardType,
            imeAction = imeAction,
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * True when a server message only says the action needs Premium, in raw
 * code form or as the catalog sentence. Flood-wait messages that merely
 * mention Premium as a way out are not matched, so their wait time stays.
 */
internal fun isPremiumRequiredMessage(message: String): Boolean {
    val text = message.lowercase()
    return "premium_required" in text || "premium_account_required" in text ||
        "premium account is required" in text ||
        "you need a [telegram premium subscription]" in text ||
        "you need a telegram premium" in text
}

/**
 * A failure shown as a person reads it: a headed error card titled for
 * what actually failed (saving, an editor action, copying media, loading),
 * holding the server's own message word for word, never a bare red line.
 * The one exception is a Premium-required message, which reads as the
 * plain fact that the action needs Telegram Premium instead of the raw
 * server wording; [premiumAction] names that action when it is known.
 */
@Composable
internal fun EditErrorCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    premiumAction: String? = null,
    action: @Composable (() -> Unit)? = null,
) {
    val premiumText = if (premiumAction != null) {
        stringResource(R.string.profile_extras_error_premium_required, premiumAction)
    } else {
        stringResource(R.string.profile_error_premium_required)
    }
    val body = message.lines().joinToString("\n") { line ->
        if (isPremiumRequiredMessage(line)) premiumText else line
    }
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
            )
            action?.let {
                Spacer(Modifier.height(12.dp))
                it()
            }
        }
    }
}

/** One Edit profile category: its header label over a single card. */
@Composable
internal fun EditProfileCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column {
        SectionHeader(text = title)
        SettingsCard {
            Box(modifier = Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}
