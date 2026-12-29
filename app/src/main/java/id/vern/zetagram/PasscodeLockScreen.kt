package id.vern.zetagram

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.AccountLocalSettings

/** Global passcode lock overlay (A28). */
@Composable
fun PasscodeLockScreen(modifier: Modifier = Modifier) {
    val state by AccountLocalSettings.state.collectAsState()
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var verifying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val wrongText = stringResource(R.string.passcode_wrong)
    val lockedText = stringResource(R.string.passcode_locked_out)

    val credentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            AccountLocalSettings.unlockWithDeviceCredential()
        }
    }
    fun launchCredential() {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val intent = keyguard?.createConfirmDeviceCredentialIntent(
            context.getString(R.string.passcode_title),
            context.getString(R.string.passcode_prompt),
        )
        if (intent != null) credentialLauncher.launch(intent)
    }
    LaunchedEffect(state.fingerprintUnlock) {
        if (state.fingerprintUnlock) launchCredential()
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.passcode_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                stringResource(R.string.passcode_prompt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
            )
            OutlinedTextField(
                value = input,
                onValueChange = { value ->
                    input = value.filter { it.isDigit() }
                    error = null
                },
                label = { Text(stringResource(R.string.passcode_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    // PBKDF2 verify is blocking: never on the main thread.
                    val attempt = input.toCharArray()
                    verifying = true
                    scope.launch {
                        val result = withContext(Dispatchers.Default) {
                            AccountLocalSettings.verifyPasscode(attempt)
                        }
                        verifying = false
                        when (result) {
                            AccountLocalSettings.VerifyResult.Success -> input = ""
                            AccountLocalSettings.VerifyResult.WrongPasscode -> {
                                input = ""
                                error = wrongText
                            }
                            is AccountLocalSettings.VerifyResult.LockedOut -> {
                                input = ""
                                error = lockedText
                            }
                            AccountLocalSettings.VerifyResult.NoPasscode -> input = ""
                        }
                    }
                },
                enabled = input.isNotEmpty() && !verifying,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                Text(stringResource(R.string.passcode_unlock))
            }
            if (state.fingerprintUnlock) {
                TextButton(onClick = { launchCredential() }) {
                    Text(stringResource(R.string.passcode_use_device))
                }
            }
        }
    }
}
