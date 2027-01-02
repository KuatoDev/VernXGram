package id.vern.zetagram.core.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import id.vern.zetagram.core.ui.AppearanceSettings
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Shared backdrop for dialogs, sheets, dropdowns and menus.
 *
 * Radius and scrim follow Aplikasi-HD MD3 per overlay type, from its
 * source: the MD3 dialog branch calls DialogBlurEffect(blurRadiusDp = 32)
 * and sets no scrim of its own, so the dialog window keeps its default
 * dim over the blurred backdrop; the sheet wrapper sets a black scrim at
 * 0.35 alpha for both appearances, and the sheet window dim is cleared so
 * that scrim is not applied twice; the dropdown menu sets no scrim and
 * no dim, so its backdrop is the blurred snapshot only. Aplikasi-HD's
 * AnimatedDialog (black 0.12 over the window dim) is a separate
 * full-screen component with no counterpart wrapper here, so that value
 * is not applied to the generic custom dialog.
 *
 * The blurred layer is always an in-process snapshot: a downscaled
 * capture of the activity window, software-blurred once off the main
 * thread and shown full screen in a backdrop popup behind the overlay
 * card, so the blur is visible on every device. Native cross-window
 * blur alone is not visible everywhere: devices such as Samsung One UI
 * report it enabled yet do not render FLAG_BLUR_BEHIND behind a popup
 * window, which left the background sharp behind dialogs and dropdowns.
 * FLAG_BLUR_BEHIND (the Aplikasi-HD MD3 dialog mechanism, radius 32.dp)
 * is still applied to the backdrop window where the platform supports
 * it, under the snapshot. The snapshot composites the activity window
 * with every overlay window/view registered below this one, so a nested
 * overlay blurs the overlay under it instead of covering it. Capture is
 * PixelCopy on API 26+; API 24-25 has no PixelCopy window capture (that
 * overload is API 26), so there the activity decor view is drawn into
 * the snapshot with [View.draw] instead.
 */
object AppDialogBlurDefaults {
    val Radius: Dp = 32.dp
    const val SheetScrimAlpha: Float = 0.35f
    val SheetScrimColor: androidx.compose.ui.graphics.Color =
        androidx.compose.ui.graphics.Color.Black.copy(alpha = SheetScrimAlpha)
    val DialogScrimColor: androidx.compose.ui.graphics.Color =
        androidx.compose.ui.graphics.Color.Transparent
    val MenuScrimColor: androidx.compose.ui.graphics.Color =
        androidx.compose.ui.graphics.Color.Transparent
}

private sealed interface BlurOverlayEntry {
    class DialogWindow(val window: Window) : BlurOverlayEntry
    class PopupRoot(val view: View) : BlurOverlayEntry
}

/**
 * Overlay windows/views in composition order. A backdrop snapshots this
 * list when it first composes, before its own overlay registers, so the
 * snapshot holds exactly the overlays below it.
 */
private object BlurOverlayRegistry {
    val entries = mutableListOf<BlurOverlayEntry>()
}

@Composable
private fun RegisterBlurOverlay(entry: BlurOverlayEntry) {
    DisposableEffect(entry) {
        BlurOverlayRegistry.entries.add(entry)
        onDispose { BlurOverlayRegistry.entries.remove(entry) }
    }
}

/** Registers the enclosing popup root so a nested backdrop can capture it. */
@Composable
fun RegisterBlurOverlayRoot() {
    val view = LocalView.current
    RegisterBlurOverlay(remember(view) { BlurOverlayEntry.PopupRoot(view.rootView) })
}

private fun Context.findActivity(): Activity? {
    var context: Context? = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

private fun crossWindowBlurAvailable(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val windowManager = context.getSystemService(WindowManager::class.java) ?: return false
    return windowManager.isCrossWindowBlurEnabled
}

@RequiresApi(Build.VERSION_CODES.O)
private suspend fun captureWindow(window: Window, width: Int, height: Int, scale: Int): Bitmap? {
    if (width <= 0 || height <= 0) return null
    val dest = Bitmap.createBitmap(
        maxOf(1, width / scale),
        maxOf(1, height / scale),
        Bitmap.Config.ARGB_8888,
    )
    val result = suspendCancellableCoroutine { continuation ->
        PixelCopy.request(
            window,
            Rect(0, 0, width, height),
            dest,
            { code -> if (continuation.isActive) continuation.resume(code) },
            Handler(Looper.getMainLooper()),
        )
    }
    if (result != PixelCopy.SUCCESS) {
        dest.recycle()
        return null
    }
    return dest
}

/** API 24-25 capture: the view draws itself, downscaled, into a bitmap. */
private fun drawViewSnapshot(view: View, width: Int, height: Int, scale: Int): Bitmap? {
    if (width <= 0 || height <= 0) return null
    val dest = Bitmap.createBitmap(
        maxOf(1, width / scale),
        maxOf(1, height / scale),
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(dest)
    canvas.scale(1f / scale, 1f / scale)
    return runCatching {
        view.draw(canvas)
        dest
    }.getOrElse {
        dest.recycle()
        null
    }
}

@Composable
private fun rememberBlurredBackdropBitmap(
    underlays: List<BlurOverlayEntry>,
    enabled: Boolean,
): Bitmap? {
    val context = LocalContext.current
    val density = LocalDensity.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(enabled) {
        if (!enabled) {
            bitmap = null
            return@LaunchedEffect
        }
        if (bitmap != null) return@LaunchedEffect
        val activity = context.findActivity() ?: return@LaunchedEffect
        val decor = activity.window.decorView
        val width = decor.width
        val height = decor.height
        if (width <= 0 || height <= 0) return@LaunchedEffect
        // Quarter-to-sixth resolution: the result is blurred and stretched
        // full screen, so a ~180px wide snapshot is indistinguishable and
        // keeps the one-off capture and software blur cheap.
        val scale = maxOf(4, ceil(width / 180f).toInt())
        // PixelCopy.request(Window, ...) is API 26; on API 24-25 the
        // decor view draws itself into the downscaled snapshot instead.
        var composite: Bitmap? = null
        var attempt = 0
        while (composite == null && attempt < 3) {
            if (attempt > 0) delay(100)
            composite = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                captureWindow(activity.window, width, height, scale)
            } else {
                drawViewSnapshot(decor, width, height, scale)
            }
            attempt++
        }
        val captured = composite ?: return@LaunchedEffect
        val canvas = Canvas(captured)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        for (entry in underlays) {
            when (entry) {
                is BlurOverlayEntry.DialogWindow -> {
                    val underDecor = entry.window.decorView
                    val underWidth = underDecor.width
                    val underHeight = underDecor.height
                    if (underWidth <= 0 || underHeight <= 0) continue
                    val underBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        captureWindow(entry.window, underWidth, underHeight, scale)
                    } else {
                        drawViewSnapshot(underDecor, underWidth, underHeight, scale)
                    } ?: continue
                    val location = IntArray(2)
                    underDecor.getLocationOnScreen(location)
                    canvas.drawBitmap(
                        underBitmap,
                        location[0].toFloat() / scale,
                        location[1].toFloat() / scale,
                        paint,
                    )
                    underBitmap.recycle()
                }
                is BlurOverlayEntry.PopupRoot -> {
                    val root = entry.view
                    if (root.width <= 0 || root.height <= 0 || !root.isAttachedToWindow) continue
                    val location = IntArray(2)
                    root.getLocationOnScreen(location)
                    canvas.save()
                    canvas.translate(location[0].toFloat() / scale, location[1].toFloat() / scale)
                    canvas.scale(1f / scale, 1f / scale)
                    runCatching { root.draw(canvas) }
                    canvas.restore()
                }
            }
        }
        val radiusPx = with(density) { AppDialogBlurDefaults.Radius.toPx() } / scale
        bitmap = withContext(Dispatchers.Default) {
            boxBlurBitmap(captured, radiusPx.roundToInt().coerceIn(2, 24))
        }
    }
    return bitmap
}

/** Two separable box-blur passes. */
private fun boxBlurBitmap(src: Bitmap, radius: Int): Bitmap {
    val width = src.width
    val height = src.height
    val pixels = IntArray(width * height)
    val tmp = IntArray(width * height)
    src.getPixels(pixels, 0, width, 0, 0, width, height)
    val count = radius * 2 + 1
    repeat(2) {
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                var r = 0
                var g = 0
                var b = 0
                for (dx in -radius..radius) {
                    val p = pixels[row + (x + dx).coerceIn(0, width - 1)]
                    r += Color.red(p)
                    g += Color.green(p)
                    b += Color.blue(p)
                }
                tmp[row + x] = Color.rgb(r / count, g / count, b / count)
            }
        }
        for (y in 0 until height) {
            for (x in 0 until width) {
                var r = 0
                var g = 0
                var b = 0
                for (dy in -radius..radius) {
                    val p = tmp[(y + dy).coerceIn(0, height - 1) * width + x]
                    r += Color.red(p)
                    g += Color.green(p)
                    b += Color.blue(p)
                }
                pixels[y * width + x] = Color.rgb(r / count, g / count, b / count)
            }
        }
    }
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, width, 0, 0, width, height)
    src.recycle()
    return out
}

/**
 * Full-screen blurred backdrop. It lives in its own popup window (or in
 * the caller's full-screen popup, for the in-window sheet), never as a
 * dialog window background: a wrap-content dialog window would clip the
 * snapshot to the card, where the opaque card hides it. [progress] drives
 * scrim/snapshot alpha in the draw phase and the native radius through a
 * snapshot flow, so entry/drag/dismiss animations un-blur without
 * recomposing the overlay content.
 */
@Composable
fun AppBlurBackdrop(
    modifier: Modifier = Modifier,
    progress: () -> Float = { 1f },
    scrimColor: androidx.compose.ui.graphics.Color = AppDialogBlurDefaults.DialogScrimColor,
    onClick: (() -> Unit)? = null,
) {
    val view = LocalView.current
    val context = LocalContext.current
    val density = LocalDensity.current
    // Snapshot the registry before this overlay registers itself, so the
    // capture holds only the overlays below this backdrop.
    val underlays = remember { BlurOverlayRegistry.entries.toList() }
    val appearance by AppearanceSettings.state.collectAsState()
    val blurEnabled = appearance.blurEnabled
    // applyPopupBlur is captured by long-lived effects (progress collector,
    // attach listener) from the first composition; reading through this
    // state keeps those captures on the current switch value.
    val currentBlurEnabled = rememberUpdatedState(blurEnabled)
    val native = remember(context) { crossWindowBlurAvailable(context) }
    val bitmap = rememberBlurredBackdropBitmap(underlays = underlays, enabled = blurEnabled)
    val radiusPx = with(density) { AppDialogBlurDefaults.Radius.toPx() }
    val appliedRadius = remember { intArrayOf(-1) }

    fun clearPopupBlur() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val root = view.rootView
        val params = root.layoutParams as? WindowManager.LayoutParams ?: return
        if (params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND == 0 &&
            params.blurBehindRadius == 0
        ) {
            return
        }
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        params.blurBehindRadius = 0
        appliedRadius[0] = -1
        val windowManager = context.getSystemService(WindowManager::class.java) ?: return
        runCatching { windowManager.updateViewLayout(root, params) }
    }

    fun applyPopupBlur(value: Float) {
        if (!currentBlurEnabled.value) {
            clearPopupBlur()
            return
        }
        if (!native || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val root = view.rootView
        val params = root.layoutParams as? WindowManager.LayoutParams ?: return
        val fraction = value.coerceIn(0f, 1f)
        val target = (radiusPx * fraction).roundToInt()
        if (kotlin.math.abs(target - appliedRadius[0]) < 4 && fraction != 0f && fraction != 1f) {
            return
        }
        appliedRadius[0] = target
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        params.blurBehindRadius = target
        val windowManager = context.getSystemService(WindowManager::class.java) ?: return
        runCatching { windowManager.updateViewLayout(root, params) }
    }

    val currentProgress = rememberUpdatedState(progress)
    SideEffect { applyPopupBlur(progress()) }
    LaunchedEffect(Unit) {
        snapshotFlow { progress() }.collect { applyPopupBlur(it) }
    }
    DisposableEffect(view) {
        // The popup root may not be attached (no layout params yet) when
        // the first SideEffect runs, and a constant progress never emits
        // again; re-apply on attach and after layout, as Aplikasi-HD's
        // DialogBlurEffect does for its dialog window.
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                applyPopupBlur(currentProgress.value())
            }
            override fun onViewDetachedFromWindow(v: View) {}
        }
        view.addOnAttachStateChangeListener(attachListener)
        view.post { applyPopupBlur(currentProgress.value()) }
        onDispose { view.removeOnAttachStateChangeListener(attachListener) }
    }
    DisposableEffect(Unit) {
        onDispose { clearPopupBlur() }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = progress().coerceIn(0f, 1f) }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (blurEnabled && bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor),
        )
    }
}

private object BackdropOriginPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

/**
 * Full-screen backdrop popup to compose immediately before a dialog, so
 * the dialog window stacks above it and the blurred backdrop stays
 * visible around the card on every path (native, snapshot, scrim-only).
 */
@Composable
fun AppDialogBackdropPopup(
    progress: () -> Float = { 1f },
    scrimColor: androidx.compose.ui.graphics.Color = AppDialogBlurDefaults.DialogScrimColor,
    onClick: (() -> Unit)? = null,
) {
    Popup(
        popupPositionProvider = BackdropOriginPositionProvider,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            clippingEnabled = false,
        ),
        onDismissRequest = onClick,
    ) {
        AppBlurBackdrop(progress = progress, scrimColor = scrimColor, onClick = onClick)
    }
}

/**
 * Call from inside dialog content: registers the dialog window so a
 * nested overlay's snapshot composites this dialog instead of covering
 * it. The dialog window keeps its default dim over the blurred
 * backdrop, as in Aplikasi-HD MD3, which sets no dialog scrim. Only the
 * sheet passes [clearDim]: its backdrop already owns the black 0.35
 * sheet scrim, so the sheet window must not dim a second time.
 */
@Composable
fun RegisterDialogWindow(clearDim: Boolean = false) {
    val view = LocalView.current
    var window by remember(view) { mutableStateOf<Window?>(null) }
    SideEffect {
        if (window == null) {
            var parent: android.view.ViewParent? = view.parent
            var found: Window? = (view as? DialogWindowProvider)?.window
            while (found == null && parent != null) {
                if (parent is DialogWindowProvider) found = parent.window
                parent = parent.parent
            }
            window = found
        }
        val dialogWindow = window ?: return@SideEffect
        if (!clearDim) return@SideEffect
        val params = dialogWindow.attributes
        val cleared = params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()
        if (params.flags != cleared || params.dimAmount != 0f) {
            params.flags = cleared
            params.dimAmount = 0f
            dialogWindow.attributes = params
        }
    }
    val dialogWindow = window
    if (dialogWindow != null) {
        RegisterBlurOverlay(
            remember(dialogWindow) { BlurOverlayEntry.DialogWindow(dialogWindow) },
        )
    }
}

/**
 * Custom dialog over the shared full-screen blurred backdrop. Content
 * that fills the screen covers the backdrop; card content leaves the
 * blurred backdrop visible around it on every device.
 */
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    val motion = rememberDialogMotion(onDismissRequest)
    AppDialogBackdropPopup(
        progress = { motion.progress.value },
        onClick = if (properties.dismissOnClickOutside) motion.requestDismiss else null,
    )
    Dialog(onDismissRequest = motion.requestDismiss, properties = properties) {
        RegisterDialogWindow()
        // A top bar inside the dialog must not sample the screen behind it.
        CompositionLocalProvider(LocalTopBarBackdropLayer provides null) {
            Box(
                modifier = Modifier.graphicsLayer {
                    val progress = motion.progress.value
                    alpha = progress.coerceIn(0f, 1f)
                    val scale = 0.96f + 0.04f * progress
                    scaleX = scale
                    scaleY = scale
                },
            ) {
                content()
            }
        }
    }
}

/** Material 3 modal bottom sheet over the shared blurred backdrop. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: androidx.compose.ui.graphics.Color = BottomSheetDefaults.ContainerColor,
    contentColor: androidx.compose.ui.graphics.Color = contentColorFor(containerColor),
    tonalElevation: Dp = BottomSheetDefaults.Elevation,
    scrimColor: androidx.compose.ui.graphics.Color = AppDialogBlurDefaults.SheetScrimColor,
    dragHandle: (@Composable () -> Unit)? = { BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    content: @Composable ColumnScope.() -> Unit,
) {
    val contentScrollLock = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = Offset(0f, available.y)

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity = Velocity(0f, available.y)
        }
    }
    val contentDragLock = rememberDraggableState { }
    AppDialogBackdropPopup(scrimColor = scrimColor)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = androidx.compose.ui.graphics.Color.Transparent,
        dragHandle = dragHandle,
        contentWindowInsets = contentWindowInsets,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = false,
            shouldDismissOnClickOutside = false,
        ),
    ) {
        RegisterDialogWindow(clearDim = true)
        CompositionLocalProvider(LocalTopBarBackdropLayer provides null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(contentScrollLock)
                    .draggable(
                        state = contentDragLock,
                        orientation = Orientation.Vertical,
                    ),
            ) {
                content()
            }
        }
    }
}

/** Material 3 date picker dialog over the shared blurred backdrop. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    shape: Shape = DatePickerDefaults.shape,
    tonalElevation: Dp = DatePickerDefaults.TonalElevation,
    colors: DatePickerColors = DatePickerDefaults.colors(),
    properties: DialogProperties = DialogProperties(),
    content: @Composable ColumnScope.() -> Unit,
) {
    AppDialogBackdropPopup(
        onClick = if (properties.dismissOnClickOutside) onDismissRequest else null,
    )
    DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            RegisterDialogWindow()
            confirmButton()
        },
        modifier = modifier,
        dismissButton = dismissButton,
        shape = shape,
        tonalElevation = tonalElevation,
        colors = colors,
        properties = properties,
        content = content,
    )
}
