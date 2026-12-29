package id.vern.zetagram.core.ui

import android.os.Build
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import id.vern.zetagram.core.common.AccountLocalSettings

/**
 * Incognito keyboard setting: every text input below this point gets
 * [EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING] on its input connection
 * while the setting is on, so the IME must not learn from typed text.
 * The interceptor is a composition local, so dialog and popup windows
 * inherit it from the theme root. The setting is read when a connection
 * is created, so toggling it applies to the next keyboard session.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun IncognitoKeyboard(content: @Composable () -> Unit) {
    InterceptPlatformTextInput(
        interceptor = { request, nextHandler ->
            val modified =
                PlatformTextInputMethodRequest { outAttributes ->
                    request.createInputConnection(outAttributes).also {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                            AccountLocalSettings.state.value.incognitoKeyboard
                        ) {
                            outAttributes.imeOptions =
                                outAttributes.imeOptions or
                                EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                        }
                    }
                }
            nextHandler.startInputMethod(modified)
        },
        content = content,
    )
}
