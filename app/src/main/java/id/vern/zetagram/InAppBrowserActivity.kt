package id.vern.zetagram

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import id.vern.zetagram.core.common.AccountLocalSettings
import id.vern.zetagram.core.ui.theme.MonogramTheme

/** General in-app browser for web links (B19). */
class InAppBrowserActivity : ComponentActivity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AccountLocalSettings.install(this)
        if (AccountLocalSettings.requiresSecureWindow()) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
        val startUrl = intent.getStringExtra(EXTRA_URL) ?: run {
            finish()
            return
        }
        setContent {
            // Reactive: toggling the screenshot block (or locking the
            // passcode) while the browser is open applies immediately.
            val accountLocal by AccountLocalSettings.state.collectAsState()
            val secureWindow = accountLocal.screenshotBlock ||
                (accountLocal.hasPasscode && !accountLocal.unlocked)
            DisposableEffect(secureWindow) {
                if (secureWindow) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    setRecentsScreenshotEnabled(!secureWindow)
                }
                onDispose { }
            }
            MonogramTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    var webView by remember { mutableStateOf<WebView?>(null) }
                    var title by remember { mutableStateOf(startUrl) }
                    var canGoBack by remember { mutableStateOf(false) }
                    var canGoForward by remember { mutableStateOf(false) }
                    androidx.activity.compose.BackHandler(enabled = canGoBack) {
                        webView?.goBack()
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { finish() }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.browser_close),
                                )
                            }
                            IconButton(
                                onClick = { webView?.goBack() },
                                enabled = canGoBack,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(R.string.browser_back),
                                )
                            }
                            IconButton(
                                onClick = { webView?.goForward() },
                                enabled = canGoForward,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowForward,
                                    contentDescription = stringResource(R.string.browser_forward),
                                )
                            }
                            Text(
                                title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { webView?.reload() }) {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.browser_reload),
                                )
                            }
                            IconButton(onClick = {
                                val url = webView?.url ?: startUrl
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (_: ActivityNotFoundException) {
                                }
                            }) {
                                Icon(
                                    Icons.Outlined.OpenInBrowser,
                                    contentDescription = stringResource(R.string.browser_open_external),
                                )
                            }
                        }
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    @Suppress("DEPRECATION")
                                    settings.allowFileAccessFromFileURLs = false
                                    @Suppress("DEPRECATION")
                                    settings.allowUniversalAccessFromFileURLs = false
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView,
                                            request: WebResourceRequest,
                                        ): Boolean {
                                            val scheme = request.url.scheme
                                            if (scheme == "http" || scheme == "https") return false
                                            return try {
                                                startActivity(
                                                    Intent(Intent.ACTION_VIEW, request.url),
                                                )
                                                true
                                            } catch (_: ActivityNotFoundException) {
                                                true
                                            }
                                        }

                                        override fun onPageFinished(view: WebView, url: String?) {
                                            title = view.title ?: url ?: startUrl
                                            canGoBack = view.canGoBack()
                                            canGoForward = view.canGoForward()
                                        }
                                    }
                                    webChromeClient = WebChromeClient()
                                    loadUrl(startUrl)
                                    webView = this
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_URL = "url"

        fun intent(context: Context, url: String): Intent =
            Intent(context, InAppBrowserActivity::class.java).putExtra(EXTRA_URL, url)
    }
}
