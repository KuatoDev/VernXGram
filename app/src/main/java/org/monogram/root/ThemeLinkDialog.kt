package org.monogram.root

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.monogram.R
import org.monogram.core.ui.AppearanceSettings
import org.monogram.core.ui.theme.importTelegramTheme

@Composable
internal fun ThemeLinkDialog(component: RootComponent) {
    val slug by component.themeLinkSlug.collectAsState()
    val currentSlug = slug ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember(currentSlug) { mutableStateOf(false) }
    var busy by remember(currentSlug) { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            failed = false
            val theme = importTelegramTheme(context, uri)
            busy = false
            if (theme == null) {
                failed = true
            } else {
                AppearanceSettings.setImportedTheme(theme)
                component.dismissThemeLink()
            }
        }
    }
    AlertDialog(
        onDismissRequest = component::dismissThemeLink,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.theme_link_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.theme_link_body, currentSlug),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (failed) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.theme_link_import_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { picker.launch(arrayOf("*/*")) },
                enabled = !busy,
            ) {
                Text(stringResource(R.string.theme_link_import_file))
            }
        },
        dismissButton = {
            TextButton(onClick = component::dismissThemeLink) {
                Text(stringResource(R.string.theme_link_close))
            }
        },
    )
}
