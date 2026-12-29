package id.vern.zetagram.core.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp

@Composable
fun SearchField(
    query: String,
    onQueryChanged: (String) -> Unit,
    placeholder: String,
    closeLabel: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    // True while this field was opened to type into (search icon tap, dedicated
    // search screen): focus it once placed and show the keyboard, so one tap is
    // enough. Turning it back off hides the keyboard and releases focus.
    autoFocus: Boolean = false,
    busy: Boolean = false,
    busyLabel: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val internalFocusRequester = remember { FocusRequester() }
    val effectiveFocusRequester = focusRequester ?: internalFocusRequester
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var placed by remember { mutableStateOf(false) }
    var autoFocused by remember { mutableStateOf(false) }
    LaunchedEffect(autoFocus, placed) {
        if (autoFocus && placed) {
            // The node is attached and laid out here, so the focus request
            // cannot be dropped for arriving before composition finished.
            if (runCatching { effectiveFocusRequester.requestFocus() }.getOrDefault(false)) {
                autoFocused = true
                keyboard?.show()
            }
        } else if (!autoFocus && autoFocused) {
            autoFocused = false
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    TextField(
        value = query,
        onValueChange = onQueryChanged,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .focusRequester(effectiveFocusRequester)
            .onGloballyPositioned { if (!placed) placed = true },
        singleLine = true,
        placeholder = { Text(placeholder) },
        interactionSource = remember { MutableInteractionSource() },
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        trailingIcon = {
            when {
                busy -> SettingsCircularLoading(
                    size = 20.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    status = busyLabel,
                )

                query.isNotEmpty() -> IconButton(onClick = { onQueryChanged("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = closeLabel)
                }
            }
        },
        shape = MaterialTheme.shapes.extraLarge,
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    )
}
