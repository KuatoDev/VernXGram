package id.vern.zetagram.feature.dialog.ui

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.net.URLEncoder
import java.util.concurrent.Executors
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import id.vern.zetagram.core.ui.qr.QrCode
import id.vern.zetagram.feature.dialog.BotWebAppEvent
import id.vern.zetagram.feature.dialog.BotWebAppSession
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.AppDialog

private data class WebAppButton(
    val visible: Boolean = false,
    val active: Boolean = true,
    val text: String = "",
    val color: Color? = null,
    val textColor: Color? = null,
    val progress: Boolean = false,
    val position: String = "bottom",
)

private data class WebAppPopupButton(val id: String, val type: String, val text: String)

private data class WebAppPopup(
    val title: String,
    val message: String,
    val buttons: List<WebAppPopupButton>,
)

/**
 * Bot WebApp/mini app host: a WebView with the official
 * `TelegramWebviewProxy.postEvent` bridge that `telegram-web-app.js`
 * implements `Telegram.WebApp` on top of. Native-to-JS events go through
 * `window.Telegram.WebView.receiveEvent`, exactly like official clients.
 */
@Composable
internal fun BotWebAppDialog(
    session: BotWebAppSession,
    events: List<BotWebAppEvent>,
    onClose: () -> Unit,
    onClearEvent: (Long) -> Unit,
    onSendData: (String) -> Unit,
    onInvoice: (String) -> Unit,
    onWriteAccess: () -> Unit,
    onRequestContact: () -> Unit,
    onCustomMethod: (String, String, String) -> Unit,
    onEmojiStatus: (Long, Int) -> Unit,
    onShareMessage: (String) -> Unit,
    onSwitchInline: (String, List<String>) -> Unit,
    onProlong: () -> Unit,
    onNotice: (String) -> Unit,
    premium: Boolean? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scheme = MaterialTheme.colorScheme
    var webView by remember(session.url) { mutableStateOf<WebView?>(null) }
    var expanded by remember(session.url) { mutableStateOf(session.fullsize) }
    var fullscreen by remember(session.url) { mutableStateOf(false) }
    var mainButton by remember(session.url) { mutableStateOf(WebAppButton()) }
    var secondaryButton by remember(session.url) { mutableStateOf(WebAppButton()) }
    var backVisible by remember(session.url) { mutableStateOf(false) }
    var settingsVisible by remember(session.url) { mutableStateOf(false) }
    var headerColor by remember(session.url) { mutableStateOf<Color?>(null) }
    var backgroundColor by remember(session.url) { mutableStateOf<Color?>(null) }
    var bottomBarColor by remember(session.url) { mutableStateOf<Color?>(null) }
    var closingConfirmation by remember(session.url) { mutableStateOf(false) }
    var confirmClose by remember(session.url) { mutableStateOf(false) }
    var popup by remember(session.url) { mutableStateOf<WebAppPopup?>(null) }
    var qrScanText by remember(session.url) { mutableStateOf<String?>(null) }
    var writeAccessConfirm by remember(session.url) { mutableStateOf(false) }
    var emojiAccessConfirm by remember(session.url) { mutableStateOf(false) }
    var pendingEmojiStatus by remember(session.url) { mutableStateOf<Pair<Long, Int>?>(null) }
    var pageHeightPx by remember(session.url) { mutableStateOf(0) }
    var pageReady by remember(session.url) { mutableStateOf(false) }
    var deliveredEventSeq by remember(session.url) { mutableStateOf(0L) }

    fun sendEvent(type: String, dataJson: String): Boolean {
        val view = webView ?: return false
        if (!sameWebOrigin(view.url, session.url)) return false
        view.evaluateJavascript(
            "window.Telegram && window.Telegram.WebView && " +
                "window.Telegram.WebView.receiveEvent('$type', $dataJson);",
            null,
        )
        return true
    }

    fun themeParamsJson(): String {
        fun hex(color: Color) = "#%06x".format(color.toArgb() and 0xffffff)
        return JSONObject()
            .put("bg_color", hex(scheme.background))
            .put("text_color", hex(scheme.onBackground))
            .put("hint_color", hex(scheme.onSurfaceVariant))
            .put("link_color", hex(scheme.primary))
            .put("button_color", hex(scheme.primary))
            .put("button_text_color", hex(scheme.onPrimary))
            .put("secondary_bg_color", hex(scheme.surfaceVariant))
            .put("header_bg_color", hex(scheme.surface))
            .put("accent_text_color", hex(scheme.primary))
            .put("section_bg_color", hex(scheme.surface))
            .put("section_header_text_color", hex(scheme.primary))
            .put("subtitle_text_color", hex(scheme.onSurfaceVariant))
            .put("destructive_text_color", hex(scheme.error))
            .put("section_separator_color", hex(scheme.outlineVariant))
            .put("bottom_bar_bg_color", hex(scheme.surface))
            .toString()
    }

    fun viewportJson(): String {
        val density = context.resources.displayMetrics.density
        val height = if (pageHeightPx > 0) (pageHeightPx / density).toInt() else 0
        return JSONObject()
            .put("height", height)
            .put("is_expanded", expanded || fullscreen)
            .put("is_state_stable", true)
            .toString()
    }

    fun requestClose() {
        if (closingConfirmation) confirmClose = true else onClose()
    }

    fun safeAreaJson(): String {
        val density = context.resources.displayMetrics.density
        val insets = (context as? Activity)?.window?.decorView?.rootWindowInsets
            ?.getInsets(android.view.WindowInsets.Type.systemBars())
        fun dp(value: Int?) = ((value ?: 0) / density).toInt()
        return JSONObject()
            .put("top", dp(insets?.top))
            .put("bottom", dp(insets?.bottom))
            .put("left", dp(insets?.left))
            .put("right", dp(insets?.right))
            .toString()
    }

    val handleEvent = rememberUpdatedState<(String, String) -> Unit> { type, data ->
        val json = runCatching { JSONObject(data.ifBlank { "{}" }) }.getOrNull() ?: JSONObject()
        fun colorOf(key: String): Color? = json.optString(key).takeIf { it.isNotBlank() }
            ?.let { parseWebColor(it) }
        when (type) {
            "web_app_ready" -> {
                pageReady = true
                sendEvent("theme_changed", """{"theme_params":${themeParamsJson()}}""")
                sendEvent("viewport_changed", viewportJson())
            }

            "web_app_expand" -> expanded = true
            "web_app_close" -> requestClose()
            "web_app_data_send" -> onSendData(json.optString("data"))
            "web_app_open_link" -> json.optString("url").takeIf { it.isNotBlank() }
                ?.let { runCatching { uriHandler.openUri(it) } }

            "web_app_open_tg_link" -> json.optString("path_full").takeIf { it.isNotBlank() }
                ?.let { runCatching { uriHandler.openUri("https://t.me/$it") } }

            "web_app_open_invoice" -> onInvoice(json.optString("slug"))
            "web_app_open_popup" -> {
                val buttons = json.optJSONArray("buttons") ?: JSONArray()
                popup = WebAppPopup(
                    title = json.optString("title"),
                    message = json.optString("message"),
                    buttons = (0 until buttons.length()).mapNotNull { index ->
                        val button = buttons.optJSONObject(index) ?: return@mapNotNull null
                        WebAppPopupButton(
                            id = button.optString("id"),
                            type = button.optString("type", "default"),
                            text = button.optString("text"),
                        )
                    },
                )
            }

            "web_app_trigger_haptic_feedback" -> {
                val view = webView ?: return@rememberUpdatedState
                val constant = when (json.optString("type")) {
                    "impact" -> when (json.optString("impact_style")) {
                        "light" -> HapticFeedbackConstants.KEYBOARD_TAP
                        "heavy", "rigid" -> HapticFeedbackConstants.LONG_PRESS
                        else -> HapticFeedbackConstants.CONTEXT_CLICK
                    }

                    "notification" -> when (json.optString("notification_type")) {
                        "error" -> HapticFeedbackConstants.REJECT
                        "success" -> HapticFeedbackConstants.CONFIRM
                        else -> HapticFeedbackConstants.CONTEXT_CLICK
                    }

                    else -> HapticFeedbackConstants.CLOCK_TICK
                }
                view.performHapticFeedback(constant)
            }

            "web_app_setup_main_button" -> mainButton = WebAppButton(
                visible = json.optBoolean("is_visible"),
                active = json.optBoolean("is_active", true),
                text = json.optString("text"),
                color = colorOf("color"),
                textColor = colorOf("text_color"),
                progress = json.optBoolean("is_progress_visible"),
            )

            "web_app_setup_secondary_button" -> secondaryButton = WebAppButton(
                visible = json.optBoolean("is_visible"),
                active = json.optBoolean("is_active", true),
                text = json.optString("text"),
                color = colorOf("color"),
                textColor = colorOf("text_color"),
                progress = json.optBoolean("is_progress_visible"),
                position = json.optString("position", "bottom"),
            )

            "web_app_setup_back_button" -> backVisible = json.optBoolean("is_visible")
            "web_app_setup_settings_button" -> settingsVisible = json.optBoolean("is_visible")
            "web_app_set_header_color" -> headerColor = colorOf("color")
                ?: when (json.optString("color_key")) {
                    "bg_color" -> scheme.background
                    "secondary_bg_color" -> scheme.surfaceVariant
                    else -> null
                }

            "web_app_set_background_color" -> backgroundColor = colorOf("color")
            "web_app_set_bottom_bar_color" -> bottomBarColor = colorOf("color")
            "web_app_setup_closing_behavior" ->
                closingConfirmation = json.optBoolean("need_confirmation")

            "web_app_setup_swipe_behavior" -> Unit
            "web_app_request_theme" ->
                sendEvent("theme_changed", """{"theme_params":${themeParamsJson()}}""")

            "web_app_request_viewport" -> sendEvent("viewport_changed", viewportJson())
            "web_app_request_write_access" -> writeAccessConfirm = true
            "web_app_request_phone" -> onRequestContact()
            "web_app_invoke_custom_method" -> onCustomMethod(
                json.optString("req_id"),
                json.optString("method"),
                json.opt("params")?.toString() ?: "{}",
            )

            "web_app_set_emoji_status" -> {
                if (!botEmojiStatusVisible(premium)) {
                    sendEvent("emoji_status_failed", """{"error":"USER_DECLINED"}""")
                    return@rememberUpdatedState
                }
                val documentId = json.optString("custom_emoji_id").toLongOrNull() ?: 0L
                val duration = json.optInt("duration", 0)
                val until = if (duration > 0) {
                    (System.currentTimeMillis() / 1000L).toInt() + duration
                } else {
                    0
                }
                pendingEmojiStatus = documentId to until
            }

            "web_app_request_emoji_status_access" ->
                if (botEmojiStatusVisible(premium)) {
                    emojiAccessConfirm = true
                } else {
                    sendEvent(
                        "emoji_status_access_requested",
                        """{"status":"cancelled"}""",
                    )
                }
            "web_app_share_prepared_message" -> onShareMessage(json.optString("id"))
            "web_app_switch_inline_query" -> {
                val types = json.optJSONArray("chat_types") ?: JSONArray()
                onSwitchInline(
                    json.optString("query"),
                    (0 until types.length()).map { types.optString(it) },
                )
            }

            "web_app_read_text_from_clipboard" -> {
                val reqId = json.optString("req_id")
                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE)
                    as android.content.ClipboardManager
                val text = manager.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(context)?.toString()
                sendEvent(
                    "clipboard_text_received",
                    JSONObject().put("req_id", reqId)
                        .put("data", text ?: JSONObject.NULL).toString(),
                )
            }

            "web_app_open_scan_qr_popup" -> qrScanText = json.optString("text")
            "web_app_close_scan_qr_popup" -> {
                qrScanText = null
                sendEvent("scan_qr_popup_closed", "{}")
            }

            "web_app_download_file" -> {
                val url = json.optString("url")
                val fileName = json.optString("file_name")
                val status = runCatching {
                    val request = DownloadManager.Request(Uri.parse(url))
                        .setNotificationVisibility(
                            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                        )
                        .setDestinationInExternalPublicDir(
                            Environment.DIRECTORY_DOWNLOADS,
                            fileName.ifBlank { Uri.parse(url).lastPathSegment ?: "download" },
                        )
                    val manager =
                        context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    manager.enqueue(request)
                    "downloading"
                }.getOrDefault("cancelled")
                sendEvent("file_download_requested", """{"status":"$status"}""")
            }

            "web_app_share_to_story" -> onNotice(
                "FAILED webapp-share-story: story composer is not integrated " +
                    "in this build",
            )

            "web_app_add_to_home_screen" -> {
                val added = runCatching { addWebAppShortcut(context, session.buttonText) }
                    .getOrDefault(false)
                if (added) sendEvent("home_screen_added", "{}")
                else onNotice(
                    "FAILED webapp-home-screen: launcher refused the shortcut",
                )
            }

            "web_app_check_home_screen" ->
                sendEvent("home_screen_checked", """{"status":"unknown"}""")

            "web_app_hide_keyboard" -> {
                val activity = context as? Activity
                activity?.window?.decorView?.let { decor ->
                    androidx.core.view.WindowCompat.getInsetsController(
                        activity.window, decor,
                    ).hide(androidx.core.view.WindowInsetsCompat.Type.ime())
                }
            }

            "web_app_request_fullscreen" -> {
                fullscreen = true
                expanded = true
                sendEvent("fullscreen_changed", """{"is_fullscreen":true}""")
            }

            "web_app_exit_fullscreen" -> {
                fullscreen = false
                sendEvent("fullscreen_changed", """{"is_fullscreen":false}""")
            }

            "web_app_lock_orientation" -> {
                (context as? Activity)?.requestedOrientation =
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                sendEvent("orientation_changed", """{"is_locked":true}""")
            }

            "web_app_unlock_orientation" -> {
                (context as? Activity)?.requestedOrientation =
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                sendEvent("orientation_changed", """{"is_locked":false}""")
            }

            "web_app_start_accelerometer" ->
                sendEvent("accelerometer_failed", """{"error":"UNSUPPORTED"}""")

            "web_app_stop_accelerometer" -> sendEvent("accelerometer_stopped", "{}")

            "web_app_stop_gyroscope" -> sendEvent("gyroscope_stopped", "{}")

            "web_app_stop_device_orientation" ->
                sendEvent("device_orientation_stopped", "{}")

            "web_app_request_safe_area" -> sendEvent("safe_area_changed", safeAreaJson())

            "web_app_request_content_safe_area" ->
                sendEvent("content_safe_area_changed", safeAreaJson())

            "web_app_start_gyroscope" ->
                sendEvent("gyroscope_failed", """{"error":"UNSUPPORTED"}""")

            "web_app_start_device_orientation" ->
                sendEvent("device_orientation_failed", """{"error":"UNSUPPORTED"}""")

            "web_app_request_location" ->
                sendEvent("location_requested", """{"available":false}""")

            "web_app_biometry_get_info" -> sendEvent(
                "biometry_info_received",
                """{"available":false,"type":"unknown","access_requested":false,""" +
                    """"access_granted":false,"token_saved":false,"device_id":""}""",
            )

            "web_app_biometry_request_access" -> sendEvent(
                "biometry_info_received",
                """{"available":false,"type":"unknown","access_requested":true,""" +
                    """"access_granted":false,"token_saved":false,"device_id":""}""",
            )

            "web_app_biometry_request_auth" ->
                sendEvent("biometry_auth_requested", """{"status":"failed"}""")

            else -> Unit
        }
    }

    LaunchedEffect(events, pageReady, webView) {
        if (!pageReady || webView == null) return@LaunchedEffect
        for (pending in events) {
            if (pending.seq <= deliveredEventSeq) continue
            if (!sendEvent(pending.type, pending.dataJson)) break
            deliveredEventSeq = pending.seq
            onClearEvent(pending.seq)
        }
    }
    LaunchedEffect(session.queryId) {
        if (session.queryId == null) return@LaunchedEffect
        while (true) {
            delay(60_000)
            onProlong()
        }
    }
    DisposableEffect(session.url) {
        onDispose {
            (context as? Activity)?.requestedOrientation =
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    BackHandler {
        if (backVisible) sendEvent("back_button_pressed", "{}") else requestClose()
    }

    AppDialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = backgroundColor ?: scheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (!fullscreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(headerColor ?: scheme.surface)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (backVisible) {
                            IconButton(
                                onClick = { sendEvent("back_button_pressed", "{}") },
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.dialog_back),
                                )
                            }
                        }
                        Text(
                            text = session.buttonText,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp),
                        )
                        if (settingsVisible) {
                            IconButton(
                                onClick = { sendEvent("settings_button_pressed", "{}") },
                            ) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription =
                                        stringResource(R.string.dialog_webapp_settings),
                                )
                            }
                        }
                        IconButton(onClick = { requestClose() }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.dialog_webapp_close),
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest,
                                    ): Boolean {
                                        val uri = request.url
                                        val scheme = uri.scheme?.lowercase()
                                        if (scheme == "http" || scheme == "https") {
                                            return false
                                        }
                                        if (!request.isForMainFrame) {
                                            return scheme != "about" &&
                                                scheme != "data" && scheme != "blob"
                                        }
                                        if (scheme != null && scheme in EXTERNAL_NAVIGATION_SCHEMES) {
                                            runCatching { uriHandler.openUri(uri.toString()) }
                                        }
                                        return true
                                    }

                                    override fun onPageStarted(
                                        view: WebView,
                                        url: String?,
                                        favicon: android.graphics.Bitmap?,
                                    ) {
                                        pageReady = false
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        if (!sameWebOrigin(url, session.url)) return
                                        view.evaluateJavascript(BRIDGE_SHIM_JS, null)
                                        pageReady = true
                                        sendEvent(
                                            "theme_changed",
                                            """{"theme_params":${themeParamsJson()}}""",
                                        )
                                        sendEvent("viewport_changed", viewportJson())
                                    }
                                }
                                val originRule = webOriginRule(session.url)
                                if (originRule != null && WebViewFeature.isFeatureSupported(
                                        WebViewFeature.WEB_MESSAGE_LISTENER,
                                    )
                                ) {
                                    WebViewCompat.addWebMessageListener(
                                        this,
                                        "TelegramWebviewProxy",
                                        setOf(originRule),
                                    ) { _, message, sourceOrigin, isMainFrame, _ ->
                                        if (!isMainFrame) return@addWebMessageListener
                                        if (!sameWebOrigin(
                                                sourceOrigin.toString(), session.url,
                                            )
                                        ) {
                                            return@addWebMessageListener
                                        }
                                        val payload = runCatching {
                                            JSONObject(message.data.orEmpty())
                                        }.getOrNull() ?: return@addWebMessageListener
                                        val eventType = payload.optString("eventType")
                                        if (eventType.isBlank()) {
                                            return@addWebMessageListener
                                        }
                                        val eventData = when (
                                            val raw = payload.opt("eventData")
                                        ) {
                                            is String -> raw
                                            null, JSONObject.NULL -> "{}"
                                            else -> raw.toString()
                                        }
                                        handleEvent.value(eventType, eventData)
                                    }
                                    if (WebViewFeature.isFeatureSupported(
                                            WebViewFeature.DOCUMENT_START_SCRIPT,
                                        )
                                    ) {
                                        WebViewCompat.addDocumentStartJavaScript(
                                            this, BRIDGE_SHIM_JS, setOf(originRule),
                                        )
                                    }
                                } else {
                                    post {
                                        onNotice(
                                            "FAILED webapp-bridge: WebView does not support " +
                                                "origin-bound messaging",
                                        )
                                    }
                                }
                                addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
                                    pageHeightPx = bottom - top
                                }
                                webView = this
                                loadUrl(webAppUrl(session.url, themeParamsJson()))
                            }
                        },
                        modifier = if (expanded || fullscreen) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.82f)
                        },
                        onRelease = { view ->
                            view.stopLoading()
                            view.destroy()
                            if (webView === view) webView = null
                        },
                    )
                }
                val buttonsBackground = bottomBarColor ?: scheme.surface
                if (secondaryButton.visible && secondaryButton.position == "top") {
                    WebAppActionButton(
                        button = secondaryButton,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(buttonsBackground)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        onClick = { sendEvent("secondary_button_pressed", "{}") },
                    )
                }
                if (mainButton.visible || secondaryButton.visible) {
                    val sideBySide = secondaryButton.visible &&
                        (secondaryButton.position == "left" ||
                            secondaryButton.position == "right")
                    if (sideBySide) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(buttonsBackground)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (secondaryButton.position == "left") {
                                WebAppActionButton(
                                    button = secondaryButton,
                                    modifier = Modifier.weight(1f),
                                    onClick = { sendEvent("secondary_button_pressed", "{}") },
                                )
                                WebAppActionButton(
                                    button = mainButton,
                                    modifier = Modifier.weight(1f),
                                    onClick = { sendEvent("main_button_pressed", "{}") },
                                )
                            } else {
                                WebAppActionButton(
                                    button = mainButton,
                                    modifier = Modifier.weight(1f),
                                    onClick = { sendEvent("main_button_pressed", "{}") },
                                )
                                WebAppActionButton(
                                    button = secondaryButton,
                                    modifier = Modifier.weight(1f),
                                    onClick = { sendEvent("secondary_button_pressed", "{}") },
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(buttonsBackground)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (secondaryButton.visible &&
                                secondaryButton.position != "top"
                            ) {
                                WebAppActionButton(
                                    button = secondaryButton,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { sendEvent("secondary_button_pressed", "{}") },
                                )
                            }
                            if (mainButton.visible) {
                                WebAppActionButton(
                                    button = mainButton,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { sendEvent("main_button_pressed", "{}") },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    popup?.let { current ->
        AppAlertDialog(
            onDismissRequest = {
                popup = null
                sendEvent("popup_closed", """{"button_id":null}""")
            },
            title = current.title.takeIf { it.isNotBlank() }?.let { { Text(it) } },
            text = { Text(current.message) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    current.buttons.forEach { button ->
                        TextButton(
                            onClick = {
                                popup = null
                                sendEvent(
                                    "popup_closed",
                                    JSONObject().put("button_id", button.id).toString(),
                                )
                            },
                        ) {
                            Text(
                                text = button.text.ifBlank {
                                    when (button.type) {
                                        "ok" -> stringResource(R.string.dialog_bot_ok)
                                        "close" -> stringResource(R.string.dialog_action_close)
                                        "cancel" -> stringResource(R.string.dialog_cancel)
                                        else -> button.id
                                    }
                                },
                                color = if (button.type == "destructive") {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                }
            },
        )
    }

    if (confirmClose) {
        AppAlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text(stringResource(R.string.dialog_webapp_closing_title)) },
            text = { Text(stringResource(R.string.dialog_webapp_closing_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClose = false
                        onClose()
                    },
                ) { Text(stringResource(R.string.dialog_webapp_closing_leave)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClose = false }) {
                    Text(stringResource(R.string.dialog_webapp_closing_stay))
                }
            },
        )
    }

    if (writeAccessConfirm) {
        AppAlertDialog(
            onDismissRequest = {
                writeAccessConfirm = false
                sendEvent("write_access_requested", """{"status":"cancelled"}""")
            },
            title = { Text(stringResource(R.string.dialog_webapp_write_access_title)) },
            text = { Text(stringResource(R.string.dialog_webapp_write_access_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        writeAccessConfirm = false
                        onWriteAccess()
                    },
                ) { Text(stringResource(R.string.dialog_webapp_allow)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        writeAccessConfirm = false
                        sendEvent("write_access_requested", """{"status":"cancelled"}""")
                    },
                ) { Text(stringResource(R.string.dialog_cancel)) }
            },
        )
    }

    if (emojiAccessConfirm && botEmojiStatusVisible(premium)) {
        AppAlertDialog(
            onDismissRequest = {
                emojiAccessConfirm = false
                sendEvent("emoji_status_access_requested", """{"status":"cancelled"}""")
            },
            title = { Text(stringResource(R.string.dialog_webapp_emoji_access_title)) },
            text = { Text(stringResource(R.string.dialog_webapp_emoji_access_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        emojiAccessConfirm = false
                        sendEvent("emoji_status_access_requested", """{"status":"allowed"}""")
                    },
                ) { Text(stringResource(R.string.dialog_webapp_allow)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        emojiAccessConfirm = false
                        sendEvent(
                            "emoji_status_access_requested",
                            """{"status":"cancelled"}""",
                        )
                    },
                ) { Text(stringResource(R.string.dialog_cancel)) }
            },
        )
    }

    pendingEmojiStatus?.takeIf { botEmojiStatusVisible(premium) }?.let { (documentId, until) ->
        AppAlertDialog(
            onDismissRequest = {
                pendingEmojiStatus = null
                sendEvent("emoji_status_failed", """{"error":"USER_DECLINED"}""")
            },
            title = { Text(stringResource(R.string.dialog_webapp_emoji_status_title)) },
            text = { Text(stringResource(R.string.dialog_webapp_emoji_status_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingEmojiStatus = null
                        onEmojiStatus(documentId, until)
                    },
                ) { Text(stringResource(R.string.dialog_webapp_allow)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingEmojiStatus = null
                        sendEvent("emoji_status_failed", """{"error":"USER_DECLINED"}""")
                    },
                ) { Text(stringResource(R.string.dialog_cancel)) }
            },
        )
    }

    qrScanText?.let { text ->
        BotWebAppQrScanner(
            text = text,
            onResult = { scanned ->
                qrScanText = null
                sendEvent(
                    "qr_text_received",
                    JSONObject().put("data", scanned).toString(),
                )
                sendEvent("scan_qr_popup_closed", "{}")
            },
            onDismiss = {
                qrScanText = null
                sendEvent("scan_qr_popup_closed", "{}")
            },
        )
    }
}

/** Emoji status is Premium-only; it hides only for a known free account. */
internal fun botEmojiStatusVisible(premium: Boolean?): Boolean = premium != false

@Composable
private fun WebAppActionButton(
    button: WebAppButton,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = button.active && !button.progress,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = button.color ?: MaterialTheme.colorScheme.primary,
            contentColor = button.textColor ?: MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        if (button.progress) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = button.textColor ?: MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
            )
        } else {
            Text(button.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BotWebAppQrScanner(
    text: String,
    onResult: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasPermission = granted }
    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    val onResultState = rememberUpdatedState(onResult)
    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (hasPermission) {
                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val providerFuture = ProcessCameraProvider.getInstance(ctx)
                            providerFuture.addListener({
                                val provider = providerFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                @Suppress("DEPRECATION")
                                val analysis = ImageAnalysis.Builder()
                                    .setTargetResolution(android.util.Size(1280, 720))
                                    .setBackpressureStrategy(
                                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST,
                                    )
                                    .build()
                                val executor = Executors.newSingleThreadExecutor()
                                var delivered = false
                                analysis.setAnalyzer(executor) { image ->
                                    try {
                                        if (!delivered) {
                                            val plane = image.planes[0]
                                            val buffer = plane.buffer
                                            val rowStride = plane.rowStride
                                            val width = image.width
                                            val height = image.height
                                            val luma = ByteArray(width * height)
                                            for (row in 0 until height) {
                                                buffer.position(row * rowStride)
                                                buffer.get(luma, row * width, width)
                                            }
                                            val decoded = runCatching {
                                                QrCode.decode(luma, width, height)
                                            }.getOrNull()
                                            if (!decoded.isNullOrBlank()) {
                                                delivered = true
                                                Handler(Looper.getMainLooper()).post {
                                                    onResultState.value(decoded)
                                                }
                                            }
                                        }
                                    } finally {
                                        image.close()
                                    }
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis,
                                )
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        },
                        modifier = Modifier.fillMaxSize(),
                        onRelease = {
                            runCatching {
                                ProcessCameraProvider.getInstance(context).get().unbindAll()
                            }
                        },
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = text.ifBlank {
                            stringResource(R.string.dialog_webapp_scan_qr_hint)
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = onDismiss) {
                        Text(
                            stringResource(R.string.dialog_cancel),
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

private fun parseWebColor(value: String): Color? {
    val hex = value.removePrefix("#")
    val argb = when (hex.length) {
        6 -> "ff$hex".toLongOrNull(16)
        8 -> hex.toLongOrNull(16)
        else -> null
    } ?: return null
    return Color(argb.toInt())
}

private fun webAppUrl(url: String, themeParamsJson: String): String {
    val hashIndex = url.indexOf('#')
    val base = if (hashIndex >= 0) url.substring(0, hashIndex) else url
    val fragment = if (hashIndex >= 0) url.substring(hashIndex + 1) else ""
    val params = fragment.split('&').filter { it.isNotBlank() }.toMutableList()
    fun has(name: String) = params.any { it.startsWith("$name=") }
    if (!has("tgWebAppVersion")) params += "tgWebAppVersion=8.0"
    if (!has("tgWebAppPlatform")) params += "tgWebAppPlatform=android"
    if (!has("tgWebAppThemeParams")) {
        params += "tgWebAppThemeParams=" + URLEncoder.encode(themeParamsJson, "UTF-8")
    }
    return base + "#" + params.joinToString("&")
}

private fun addWebAppShortcut(context: Context, label: String): Boolean {
    val shortcutManager =
        context.getSystemService(android.content.pm.ShortcutManager::class.java)
            ?: return false
    if (!shortcutManager.isRequestPinShortcutSupported) return false
    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: return false
    val shortcut = android.content.pm.ShortcutInfo.Builder(context, "bot-webapp")
        .setShortLabel(label.ifBlank { "WebApp" })
        .setIntent(launchIntent)
        .build()
    return shortcutManager.requestPinShortcut(shortcut, null)
}

private fun sameWebOrigin(current: String?, initial: String): Boolean {
    if (current.isNullOrBlank()) return false
    val currentUri = Uri.parse(current)
    val initialUri = Uri.parse(initial)
    fun port(uri: Uri): Int = when {
        uri.port >= 0 -> uri.port
        uri.scheme == "https" -> 443
        uri.scheme == "http" -> 80
        else -> -1
    }
    return currentUri.scheme == initialUri.scheme &&
        currentUri.host == initialUri.host &&
        port(currentUri) == port(initialUri)
}

private val EXTERNAL_NAVIGATION_SCHEMES =
    setOf("tel", "mailto", "sms", "smsto", "geo", "tg")

private const val BRIDGE_SHIM_JS =
    "(function(){var proxy=window.TelegramWebviewProxy;" +
        "if(!proxy||!proxy.postMessage||proxy.postEvent)return;" +
        "proxy.postEvent=function(eventType,eventData){" +
        "proxy.postMessage(JSON.stringify(" +
        "{eventType:eventType,eventData:eventData}));};})();"

private fun webOriginRule(url: String): String? {
    val uri = Uri.parse(url)
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host ?: return null
    val bracketedHost = if (host.contains(':')) "[$host]" else host
    val defaultPort = if (scheme == "https") 443 else 80
    return if (uri.port >= 0 && uri.port != defaultPort) {
        "$scheme://$bracketedHost:${uri.port}"
    } else {
        "$scheme://$bracketedHost"
    }
}
