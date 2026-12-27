package org.monogram.feature.dialog.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.monogram.core.common.telegram.TelegramError
import org.monogram.core.models.ContactSendSpec
import org.monogram.core.models.MessageSendOptions
import org.monogram.core.models.contactSendSpec
import org.monogram.core.ui.components.AppModalSheet
import org.monogram.feature.dialog.R

private val ContactSpecsSaver = listSaver<List<ContactSendSpec>, String>(
    save = { specs -> specs.map { listOf(it.phone, it.firstName, it.lastName).joinToString("\t") } },
    restore = { rows ->
        rows.mapNotNull { row ->
            val parts = row.split("\t")
            if (parts.size == 3) ContactSendSpec(parts[0], parts[1], parts[2]) else null
        }
    },
)

/** Reads one picked device phone row; the system picker grants access to the returned URI. */
private fun readDeviceContact(context: android.content.Context, uri: Uri): ContactSendSpec? =
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val name = cursor.getString(0).orEmpty()
            val number = cursor.getString(1).orEmpty()
            contactSendSpec(name, number)
        }
    }.getOrNull()

@Composable
internal fun ContactSendSheet(
    admissionId: Long?,
    busy: Boolean,
    error: TelegramError?,
    onSend: (List<ContactSendSpec>, MessageSendOptions) -> Unit,
    onDismiss: () -> Unit,
    allowed: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable(stateSaver = ContactSpecsSaver) {
        mutableStateOf<List<ContactSendSpec>>(emptyList())
    }
    var firstName by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val sendState = rememberSaveable(saver = CreationSendState.Saver) { CreationSendState() }
    val interactive = allowed && !busy
    val previousAdmission = remember { admissionId }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(admissionId) { if (admissionId != previousAdmission) closing = true }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val data = result.data ?: return@rememberLauncherForActivityResult
        val uris = buildList {
            data.clipData?.let { clip ->
                for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(::add)
            }
            if (isEmpty()) data.data?.let(::add)
        }
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                uris.map { readDeviceContact(context, it) }
            }
            val valid = picked.filterNotNull()
            invalid = valid.size != picked.size
            selected = (selected + valid).distinctBy { it.phone to it.displayName }
        }
    }

    val fieldColors = TextFieldDefaults.colors(
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    )
    AppModalSheet(
        modifier = Modifier.fillMaxHeight(0.95f),
        onDismissRequest = { if (!busy) closing = true },
        visible = !closing,
        onExited = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            CreationSheetHeader(
                title = stringResource(R.string.dialog_contact_send),
                enabled = !busy,
                onDismiss = { closing = true },
            )
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        picker.launch(
                            Intent(
                                Intent.ACTION_PICK,
                                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                            ).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        )
                    },
                    enabled = interactive,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null)
                    Text(
                        stringResource(R.string.dialog_contact_pick_device),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                selected.forEach { spec ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(spec.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                spec.phone,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { selected = selected - spec },
                            enabled = interactive,
                        ) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.dialog_contact_remove),
                            )
                        }
                    }
                }
                TextField(
                    firstName,
                    { firstName = it },
                    shape = MaterialTheme.shapes.large,
                    label = { Text(stringResource(R.string.dialog_contact_first_name)) },
                    enabled = interactive,
                    colors = fieldColors,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    lastName,
                    { lastName = it },
                    shape = MaterialTheme.shapes.large,
                    label = { Text(stringResource(R.string.dialog_contact_last_name)) },
                    enabled = interactive,
                    colors = fieldColors,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    phone,
                    { phone = it },
                    shape = MaterialTheme.shapes.large,
                    label = { Text(stringResource(R.string.dialog_contact_phone)) },
                    enabled = interactive,
                    colors = fieldColors,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                FilledTonalButton(
                    onClick = {
                        val spec = contactSendSpec(
                            listOf(firstName, lastName).filter { it.isNotBlank() }
                                .joinToString(" "),
                            phone,
                        )
                        if (spec == null) {
                            invalid = true
                        } else {
                            invalid = false
                            selected = (selected + spec)
                                .distinctBy { it.phone to it.displayName }
                            firstName = ""
                            lastName = ""
                            phone = ""
                        }
                    },
                    enabled = interactive && firstName.isNotBlank() && phone.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.dialog_contact_add))
                }
                if (invalid) Text(
                    stringResource(R.string.dialog_contact_invalid),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CreationSendControls(
                    sendState,
                    valid = selected.isNotEmpty(),
                    busy = busy,
                    allowed = allowed,
                    error = error,
                    onSend = { options -> onSend(selected, options) },
                )
            }
        }
    }
}
