package id.vern.xgram.feature.profile.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.vern.xgram.core.models.Profile
import id.vern.xgram.core.models.UploadItem
import id.vern.xgram.core.ui.components.AppAlertDialog
import id.vern.xgram.feature.profile.ProfileExtrasStore
import id.vern.xgram.feature.profile.R
import id.vern.xgram.network.http.MediaRepository

@Composable
internal fun ProfileEditDialog(
    profile: Profile,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, UploadItem?) -> Unit,
    extrasState: ProfileExtrasStore.State = ProfileExtrasStore.State(),
    mediaRepository: MediaRepository? = null,
    onExtrasIntent: (ProfileExtrasStore.Intent) -> Unit = {},
) {
    var firstName by remember(profile.id) { mutableStateOf(profile.firstName.orEmpty()) }
    var lastName by remember(profile.id) { mutableStateOf(profile.lastName.orEmpty()) }
    var bio by remember(profile.id) { mutableStateOf(profile.about.orEmpty()) }
    var username by remember(profile.id) { mutableStateOf(profile.username.orEmpty()) }
    var photo by remember(profile.id) { mutableStateOf<UploadItem?>(null) }
    var copying by remember { mutableStateOf(false) }
    var copyError by remember { mutableStateOf<String?>(null) }

    AppAlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.profile_edit)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = firstName,
                    onValueChange = { firstName = it },
                    label = { Text(stringResource(R.string.profile_edit_first_name)) },
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = lastName,
                    onValueChange = { lastName = it },
                    label = { Text(stringResource(R.string.profile_edit_last_name)) },
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text(stringResource(R.string.profile_about_label)) },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.profile_username_label)) },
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
                        copyError = null
                    },
                    onError = { copyError = it },
                    onCopyingChange = { copying = it },
                )
                ProfileExtrasSection(
                    state = extrasState,
                    mediaRepository = mediaRepository,
                    onIntent = onExtrasIntent,
                )
                (copyError ?: error)?.let { message ->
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
            TextButton(
                onClick = { onSave(firstName, lastName, bio, username, photo) },
                enabled = !saving && !copying,
            ) {
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(stringResource(R.string.profile_edit_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.profile_edit_cancel))
            }
        },
    )
}
