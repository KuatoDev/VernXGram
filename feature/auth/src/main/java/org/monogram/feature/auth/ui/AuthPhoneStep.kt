package org.monogram.feature.auth.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.monogram.core.ui.auth.PasskeyCredentials
import org.monogram.core.ui.components.appearanceSwitchColors
import org.monogram.core.ui.theme.LocalAppearanceTokens
import org.monogram.core.ui.theme.appearanceElevation
import org.monogram.core.ui.theme.appearanceOutline
import org.monogram.core.ui.theme.MonogramTheme
import org.monogram.feature.auth.AuthStore
import org.monogram.feature.auth.R

@Composable
internal fun AuthPhoneStep(
    state: AuthStore.State,
    focus: FocusRequester,
    enabled: Boolean,
    isError: Boolean,
    primaryEnabled: Boolean,
    onIntent: (AuthStore.Intent) -> Unit,
    primaryAction: @Composable () -> Unit = {},
) {
    val tokens = LocalAppearanceTokens.current
    val buttonBorder = if (tokens.borderWidth > 0.dp) {
        BorderStroke(tokens.borderWidth, tokens.borderColor)
    } else {
        null
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PhoneInput(
            value = state.phone,
            onValueChange = { onIntent(AuthStore.Intent.PhoneChanged(it)) },
            label = stringResource(R.string.auth_phone_label),
            placeholder = stringResource(R.string.auth_phone_hint),
            focusRequester = focus,
            isError = isError,
            enabled = enabled,
            imeAction = ImeAction.Done,
            onImeAction = {
                if (primaryEnabled) {
                    onIntent(AuthStore.Intent.SendCode)
                }
            },
        )
        primaryAction()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = state.useTestDc,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = { onIntent(AuthStore.Intent.SetTestDc(it)) },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.auth_test_server),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.auth_test_server_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.useTestDc,
                onCheckedChange = null,
                enabled = enabled,
                colors = appearanceSwitchColors(),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            FilledTonalButton(
                onClick = { onIntent(AuthStore.Intent.StartQrLogin) },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .appearanceOutline(
                        tokens.borderWidth,
                        tokens.borderColor,
                        tokens.pillCornerRadius,
                    )
                    .appearanceElevation(tokens, tokens.pillShape),
                border = buttonBorder,
            ) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.auth_qr_login))
            }
            if (PasskeyCredentials.supported) {
                FilledTonalButton(
                    onClick = { onIntent(AuthStore.Intent.StartPasskeyLogin) },
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .appearanceOutline(
                            tokens.borderWidth,
                            tokens.borderColor,
                            tokens.pillCornerRadius,
                        )
                        .appearanceElevation(tokens, tokens.pillShape),
                    border = buttonBorder,
                ) {
                    Icon(Icons.Outlined.VpnKey, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.auth_passkey_login))
                }
            }
        }
    }
}

@Preview(showBackground = true, name = "Phone light")
@Preview(
    showBackground = true,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES,
    name = "Phone dark",
)
@Composable
private fun AuthPhonePreview() {
    MonogramTheme(dynamicColor = false) {
        AuthScreen(
            state = AuthStore.State(phone = "+49"),
            onIntent = {},
        )
    }
}
