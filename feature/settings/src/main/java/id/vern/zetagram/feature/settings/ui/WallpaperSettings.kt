package id.vern.zetagram.feature.settings.ui

import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.core.ui.GeneratedWallpaperStyle
import id.vern.zetagram.core.ui.WallpaperMode
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.ChatWallpaper
import id.vern.zetagram.core.ui.components.GeneratedChatWallpaper
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsCard
import id.vern.zetagram.core.ui.components.SettingsDropdownTile
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.core.ui.components.SettingsCircularLoading
import id.vern.zetagram.core.ui.loading.MonogramBusyButton
import id.vern.zetagram.core.ui.loading.MonogramStateSwap
import id.vern.zetagram.core.ui.theme.scaledToMessageSize
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.feature.settings.SettingsComponent
import id.vern.zetagram.feature.settings.importWallpaper

@Composable
internal fun WallpaperPreview(
    path: String?,
    dim: Float,
    mode: WallpaperMode,
    modifier: Modifier = Modifier,
    generatedStyle: GeneratedWallpaperStyle = GeneratedWallpaperStyle.Gradient,
    messageTextSize: Int = AppearanceSettings.DEFAULT_MESSAGE_TEXT_SIZE,
    lineSpacing: Float = AppearanceSettings.DEFAULT_LINE_SPACING,
    letterSpacing: Float = AppearanceSettings.DEFAULT_LETTER_SPACING,
) {
    val bubbleStyle = MaterialTheme.typography.bodyLarge.scaledToMessageSize(
        messageTextSize,
        lineSpacing,
        letterSpacing,
    )
    Box(modifier.clip(MaterialTheme.shapes.extraLarge)) {
        ChatWallpaper(path, dim, mode, Modifier.matchParentSize(), generatedStyle = generatedStyle)
        // Scrim so the bubbles stay legible over a faint pattern instead of blending into it.
        Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.32f)))
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.82f),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = MaterialTheme.shapes.extraLarge,
                shadowElevation = 1.dp,
            ) {
                Text(
                    text = stringResource(R.string.settings_wallpaper_sample_in),
                    modifier = Modifier.padding(12.dp),
                    style = bubbleStyle,
                )
            }
            Surface(
                modifier = Modifier.align(Alignment.End),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = MaterialTheme.shapes.medium,
                shadowElevation = 1.dp,
            ) {
                Text(
                    text = stringResource(R.string.settings_wallpaper_sample_out),
                    modifier = Modifier.padding(12.dp),
                    style = bubbleStyle,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WallpaperSettings(component: SettingsComponent, innerPadding: PaddingValues) {
    val current by AppearanceSettings.state.collectAsStateWithLifecycle()
    var path by rememberSaveable { mutableStateOf(current.wallpaperPath) }
    var mode by rememberSaveable { mutableStateOf(current.wallpaperMode) }
    var generatedStyle by rememberSaveable { mutableStateOf(current.generatedWallpaperStyle) }
    val activity = LocalActivity.current
    DisposableEffect(path, activity) {
        val candidate = path
        onDispose {
            if (activity?.isChangingConfigurations != true && candidate != null &&
                candidate != AppearanceSettings.state.value.wallpaperPath) {
                CoroutineScope(Dispatchers.IO).launch { java.io.File(candidate).delete() }
            }
        }
    }
    var dim by rememberSaveable { mutableFloatStateOf(current.wallpaperDim) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var telegram by rememberSaveable { mutableStateOf(false) }
    var applied by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun select(uri: Uri) {
        scope.launch {
            busy = true
            error = false
            applied = false
            try {
                path = importWallpaper(context, uri)
                mode = WallpaperMode.Image
            }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { error = true }
            finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::select)
    }
    // The imported candidate is deleted when the picker is disposed, but its state is restored
    // when the page is revisited, so a restored selection must not point at a missing file.
    val previewPath by produceState<String?>(initialValue = path, path) {
        value = withContext(Dispatchers.IO) {
            path?.takeIf { java.io.File(it).isFile }
        }
    }
    val snackbar = remember { SnackbarHostState() }
    val appliedAll = stringResource(R.string.settings_wallpaper_applied_all)
    // Any change after applying makes the checkmark stale; the apply button
    // must come back so the new selection can be applied.
    LaunchedEffect(previewPath, dim, mode, generatedStyle) { applied = false }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        val listState = rememberLazyListState()
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 720.dp)
                .imePadding().verticalFadingEdges(listState, topInset = innerPadding.calculateTopPadding()),
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 16.dp,
                end = 16.dp,
                bottom = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                WallpaperPreview(
                    previewPath,
                    dim,
                    mode,
                    Modifier.fillMaxWidth().heightIn(min = 220.dp),
                    generatedStyle = generatedStyle,
                    messageTextSize = current.messageTextSize,
                    lineSpacing = current.lineSpacing,
                    letterSpacing = current.letterSpacing,
                )
            }

            item {
                SectionHeader(
                    text = stringResource(R.string.settings_wallpaper_sources),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                NavigationRow(
                    icon = Icons.Outlined.Image,
                    title = stringResource(R.string.settings_wallpaper_device),
                    enabled = !busy,
                    position = ItemPosition.TOP,
                    onClick = { picker.launch(arrayOf("image/*")) },
                )
                NavigationRow(
                    icon = Icons.Outlined.CloudDownload,
                    title = stringResource(R.string.settings_wallpaper_telegram),
                    enabled = !busy,
                    position = ItemPosition.BOTTOM,
                    onClick = { telegram = true },
                )
            }

            item { Spacer(Modifier.height(4.dp)) }
            item {
                val modes = buildList {
                    if (previewPath != null || mode == WallpaperMode.Image) add(WallpaperMode.Image)
                    add(WallpaperMode.Monogram)
                    add(WallpaperMode.Generated)
                    add(WallpaperMode.None)
                }
                SettingsDropdownTile(
                    icon = Icons.Outlined.Image,
                    iconColor = MaterialTheme.colorScheme.primary,
                    title = stringResource(R.string.settings_wallpaper),
                    options = modes.map { candidate ->
                        stringResource(
                            when (candidate) {
                                WallpaperMode.Image -> R.string.settings_wallpaper_selected
                                WallpaperMode.Monogram -> R.string.settings_wallpaper_reset
                                WallpaperMode.Generated -> R.string.settings_wallpaper_generated
                                WallpaperMode.None -> R.string.settings_wallpaper_none
                            },
                        )
                    },
                    selectedIndex = modes.indexOf(mode),
                    onSelect = { index -> mode = modes[index] },
                    enabled = !busy,
                    position = ItemPosition.STANDALONE,
                )
            }

            if (mode == WallpaperMode.Generated) item {
                GeneratedStylePicker(
                    selected = generatedStyle,
                    enabled = !busy,
                    onSelect = { generatedStyle = it },
                )
            }

            if (mode == WallpaperMode.Image) item {
                SettingsCard(position = ItemPosition.STANDALONE) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_wallpaper_dim, (dim * 100).toInt()),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = dim,
                            onValueChange = { dim = it },
                            valueRange = 0f..0.8f,
                            enabled = !busy,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(4.dp)) }
            item {
                if (busy) {
                    SettingsCircularLoading(centered = true)
                }
                if (error) {
                    Text(
                        text = stringResource(R.string.settings_wallpaper_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            ) {
                MonogramBusyButton(
                    onClick = {
                        AppearanceSettings.setWallpaper(previewPath, dim, mode, generatedStyle)
                        applied = true
                        scope.launch { snackbar.showSnackbar(appliedAll) }
                    },
                    busy = busy,
                    done = applied,
                    enabled = mode != WallpaperMode.Image || previewPath != null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50),
                ) {
                    Text(stringResource(R.string.settings_wallpaper_apply))
                }
            }
        }
    }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
    if (telegram) TelegramWallpapers(component, onDismiss = { telegram = false }, onSelect = { file ->
        telegram = false
        dim = 0f
        select(Uri.fromFile(file))
    })
}

@Composable
private fun NavigationRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    enabled: Boolean,
    position: ItemPosition,
    onClick: () -> Unit,
) {
    SettingsTile(
        icon = icon,
        title = title,
        iconColor = MaterialTheme.colorScheme.primary,
        position = position,
        onClick = onClick,
        enabled = enabled,
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

@Composable
private fun TelegramWallpapers(component: SettingsComponent, onDismiss: () -> Unit, onSelect: (java.io.File) -> Unit) {
    val state by component.wallpapers.collectAsStateWithLifecycle()
    val context = LocalContext.current
    DisposableEffect(component) {
        component.onOpenWallpapers(context.cacheDir)
        onDispose { component.onCloseWallpapers() }
    }
    AppModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.9f).padding(horizontal = 16.dp)) {
            Text(
                stringResource(R.string.settings_wallpaper_telegram),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.loading) {
                SettingsCircularLoading(
                    modifier = Modifier.padding(vertical = 12.dp),
                    centered = true,
                )
            }
            if (state.error) {
                Text(stringResource(R.string.settings_wallpaper_catalog_error), color = MaterialTheme.colorScheme.error)
                SettingsSecondaryButton(
                    onClick = component::onRetryWallpapers,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.settings_wallpaper_retry)) }
            }
            if (!state.loading && !state.error && state.wallpapers.isEmpty()) {
                Text(stringResource(R.string.settings_wallpaper_empty), Modifier.padding(vertical = 24.dp))
            }
            val gridState = rememberLazyGridState()
            LazyVerticalGrid(columns = GridCells.Adaptive(104.dp), state = gridState, modifier = Modifier.weight(1f).verticalFadingEdges(gridState),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(state.wallpapers, key = { _, wallpaper -> wallpaper.id }) { index, wallpaper ->
                    val file = state.previews[wallpaper.id]
                    val failed = wallpaper.id in state.failedPreviews
                    LaunchedEffect(wallpaper.id) { component.onPreviewWallpaper(wallpaper) }
                    val label = stringResource(R.string.settings_wallpaper_item, index + 1)
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().aspectRatio(.58f)
                            .clip(MaterialTheme.shapes.large)
                            .clickable(enabled = file != null, onClickLabel = label) { file?.let(onSelect) }) {
                        Box(contentAlignment = Alignment.Center) {
                            MonogramStateSwap(
                                state = when {
                                    file != null -> "ready"
                                    failed -> "failed"
                                    else -> "loading"
                                },
                                label = "wallpaperPreview",
                            ) { previewState -> when (previewState) {
                                "ready" -> {
                                    val previewRequest = remember(context, file) {
                                        ImageRequest.Builder(context)
                                            .data(file)
                                            .size(360, 640)
                                            .build()
                                    }
                                    AsyncImage(previewRequest, label,
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                }
                                "failed" -> Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                ) {
                                    state.previewErrors[wallpaper.id]?.let { message ->
                                        Text(
                                            text = message,
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.labelSmall,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        )
                                    }
                                    IconButton(onClick = { component.onPreviewWallpaper(wallpaper) }) {
                                        Icon(Icons.Outlined.Refresh, stringResource(R.string.settings_wallpaper_retry))
                                    }
                                }
                                else -> SettingsCircularLoading()
                            } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneratedStylePicker(
    selected: GeneratedWallpaperStyle,
    enabled: Boolean,
    onSelect: (GeneratedWallpaperStyle) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GeneratedWallpaperStyle.entries.forEach { style ->
            val label = stringResource(
                when (style) {
                    GeneratedWallpaperStyle.Gradient -> R.string.settings_wallpaper_generated_gradient
                    GeneratedWallpaperStyle.Glow -> R.string.settings_wallpaper_generated_glow
                    GeneratedWallpaperStyle.Pattern -> R.string.settings_wallpaper_generated_pattern
                },
            )
            val isSelected = style == selected
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.72f)
                        .clip(MaterialTheme.shapes.large)
                        .clickable(enabled = enabled, onClickLabel = label) { onSelect(style) }
                        .semantics {
                            contentDescription = label
                            this.selected = isSelected
                        },
                ) {
                    GeneratedChatWallpaper(style, Modifier.matchParentSize())
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}
