package org.monogram.core.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.monogram.core.ui.AppearanceMode
import org.monogram.core.ui.FolderIcon
import org.monogram.core.ui.perf.RecompositionProbe
import org.monogram.core.ui.theme.AppearanceTokens
import org.monogram.core.ui.theme.LocalAppearanceTokens
import org.monogram.core.ui.theme.appearanceElevation
import org.monogram.core.ui.theme.appearanceSurface

/**
 * A dialog filter: an id (`null` is "All chats"), a label and unread counters.
 *
 * [unread] and [mutedUnread] count unread *chats*, never total chats, and are hidden for the
 * all-chats and unread-only filters whose label already carries that meaning. [icon] is the
 * folder's locally chosen icon; All chats always carries the default.
 */
data class FolderChipItem(
    val id: Int?,
    val label: String,
    val unread: Int = 0,
    val mutedUnread: Int = 0,
    val isUnreadFilter: Boolean = false,
    val isAll: Boolean = false,
    val icon: FolderIcon = FolderIcon.Forum,
) {
    val showsBadge: Boolean get() = !isAll && !isUnreadFilter
}

/** The chip list as one immutable value to support structural equality skipping. */
@Immutable
data class FolderChips(val items: List<FolderChipItem>)

/**
 * Horizontally scrolling folder filters for the top of the chat list: the selected chip is a
 * filled chip with a check mark. The bottom placement uses [FolderFloatingTabBar] instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderChipRow(
    chips: FolderChips,
    selectedId: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    onManage: (() -> Unit)? = null,
    manageContentDescription: String? = null,
    onLongPress: ((FolderChipItem) -> Unit)? = null,
    edgeFadeColor: Color = Color.Unspecified,
) {
    RecompositionProbe("FolderChipRow")
    val folders = chips.items
    val listState = rememberLazyListState()
    LaunchedEffect(selectedId, folders.size) {
        val index = folders.indexOfFirst { it.id == selectedId }
        if (index >= 0) {
            val layoutInfo = listState.layoutInfo
            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            val itemWidth = visibleItem?.size ?: 0
            val viewportWidth = layoutInfo.viewportSize.width
            val centeredOffset = if (viewportWidth > 0 && itemWidth > 0) {
                -((viewportWidth - itemWidth) / 2)
            } else {
                0
            }
            listState.animateScrollToItem(index, centeredOffset)
        }
    }
    Box(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            contentPadding = PaddingValues(start = 16.dp, end = 32.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(folders, key = { it.id ?: ALL_CHATS_KEY }) { folder ->
                FolderChip(
                    folder = folder,
                    selected = selectedId == folder.id,
                    onSelect = onSelect,
                    onLongPress = onLongPress,
                )
            }
            if (onManage != null) {
                item(key = MANAGE_CHIP_KEY) {
                    val tokens = LocalAppearanceTokens.current
                    FilterChip(
                        selected = false,
                        onClick = onManage,
                        border = if (tokens.mode == AppearanceMode.MaterialDesign3) {
                            FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = false,
                            )
                        } else {
                            FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = false,
                                borderColor = tokens.borderColor,
                                selectedBorderColor = tokens.accent,
                                borderWidth = tokens.borderWidth,
                                selectedBorderWidth = tokens.selectedBorderWidth,
                            )
                        },
                        label = { Icon(Icons.Outlined.Add, contentDescription = null) },
                        modifier = Modifier
                            .then(
                                if (tokens.mode == AppearanceMode.Neumorphism) {
                                    Modifier.appearanceElevation(
                                        tokens,
                                        RoundedCornerShape(tokens.itemCornerRadius),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .semantics {
                                manageContentDescription?.let { contentDescription = it }
                            },
                        colors = if (tokens.mode == AppearanceMode.MaterialDesign3) {
                            FilterChipDefaults.filterChipColors()
                        } else {
                            FilterChipDefaults.filterChipColors(
                                containerColor = if (
                                    tokens.mode == AppearanceMode.Neumorphism
                                ) {
                                    tokens.surfaceContainerHigh
                                } else {
                                    tokens.surfaceContainerWithAlpha
                                },
                                labelColor = tokens.onSurface,
                                iconColor = tokens.onSurfaceVariant,
                            )
                        },
                    )
                }
            }
        }
        val resolvedEdgeFadeColor = if (edgeFadeColor == Color.Unspecified) {
            MaterialTheme.colorScheme.surface
        } else {
            edgeFadeColor
        }
        val edgeFadeBrush = remember(resolvedEdgeFadeColor) {
            Brush.horizontalGradient(listOf(Color.Transparent, resolvedEdgeFadeColor))
        }
        Box(modifier = Modifier.matchParentSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(20.dp)
                    .background(edgeFadeBrush),
            )
        }
    }
}

private data class FolderTabBounds(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * Height of the floating folder bar and compact pill. The compose FAB beside
 * them is pinned to the same value, so both share one top and bottom edge
 * instead of relying on the Material3 FAB default size.
 */
val FolderFloatingTabBarHeight: Dp = 56.dp

val AppearanceTokens.floatingTabContainerColor: Color
    get() = if (mode == AppearanceMode.MaterialDesign3) {
        surfaceContainerHigh
    } else {
        surfaceContainerHigh.copy(alpha = surfaceAlpha)
    }

fun AppearanceTokens.floatingTabBorder(): BorderStroke? =
    if (borderWidth > 0.dp) BorderStroke(borderWidth, borderColor) else null

/**
 * The folders-at-bottom placement for up to four folders: one floating tab bar, not a row of
 * chips. All folder tabs live inside a single pill-shaped surface; the selected tab expands to
 * icon plus label over a pill indicator that slides between tabs, and every other tab is icon
 * only. Tabs carry no border or container of their own. Tap selects, long press opens the
 * folder menu, and the bar scrolls horizontally when the folders outgrow the available width.
 */
@Composable
fun FolderFloatingTabBar(
    chips: FolderChips,
    selectedId: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    onManage: (() -> Unit)? = null,
    manageContentDescription: String? = null,
    onLongPress: ((FolderChipItem) -> Unit)? = null,
) {
    RecompositionProbe("FolderFloatingTabBar")
    val folders = chips.items
    val tokens = LocalAppearanceTokens.current
    val material = tokens.mode == AppearanceMode.MaterialDesign3
    val barColor = tokens.floatingTabContainerColor
    val scrollState = rememberScrollState()
    val tabBounds = remember { mutableStateMapOf<Int, FolderTabBounds>() }
    var viewportWidth by remember { mutableIntStateOf(0) }
    val selectedKey = selectedId ?: ALL_CHATS_KEY
    val selectedBounds = tabBounds[selectedKey]

    val indicatorX = remember { Animatable(0f) }
    val indicatorWidth = remember { Animatable(0f) }
    var indicatorPlaced by remember { mutableStateOf(false) }
    LaunchedEffect(selectedBounds) {
        val bounds = selectedBounds ?: return@LaunchedEffect
        if (!indicatorPlaced) {
            indicatorX.snapTo(bounds.x.toFloat())
            indicatorWidth.snapTo(bounds.width.toFloat())
            indicatorPlaced = true
        } else {
            val spec = spring<Float>(
                dampingRatio = 0.85f,
                stiffness = Spring.StiffnessMediumLow,
            )
            launch { indicatorX.animateTo(bounds.x.toFloat(), spec) }
            launch { indicatorWidth.animateTo(bounds.width.toFloat(), spec) }
        }
    }
    // Keep the selected tab centered, as the chip row did; badge-driven width
    // changes of an already centered tab do not recenter it.
    var centeredKey by remember { mutableStateOf<Int?>(null) }
    val layoutDirection = LocalLayoutDirection.current
    LaunchedEffect(selectedKey, selectedBounds, viewportWidth, layoutDirection) {
        val bounds = selectedBounds ?: return@LaunchedEffect
        if (viewportWidth <= 0 || centeredKey == selectedKey) return@LaunchedEffect
        centeredKey = selectedKey
        val center = bounds.x + bounds.width / 2
        // Scroll values run from the start edge, which is the right edge in RTL.
        val fromStart = if (layoutDirection == LayoutDirection.Ltr) {
            center
        } else {
            scrollState.maxValue + viewportWidth - center
        }
        scrollState.animateScrollTo((fromStart - viewportWidth / 2).coerceIn(0, scrollState.maxValue))
    }

    Surface(
        // Pinned, not derived from the 44.dp tabs plus 6.dp padding, so the
        // bar height stays exactly FolderFloatingTabBarHeight.
        modifier = modifier
            .height(FolderFloatingTabBarHeight)
            .then(
                if (material) {
                    Modifier
                } else {
                    // Same inset-ring surface as the FAB and compact pill
                    // beside it: the shadow/glow ring and border stay inside
                    // the 56.dp bounds, so the visual diameter and color
                    // match theirs exactly.
                    Modifier.appearanceSurface(
                        tokens = tokens,
                        shape = CircleShape,
                        containerColor = barColor,
                    )
                },
            ),
        shape = CircleShape,
        color = if (material) barColor else Color.Transparent,
        border = if (material) tokens.floatingTabBorder() else null,
        // 6.dp tonal matches the compose FAB's elevation beside the bar, so
        // both surfaces render the identical color.
        tonalElevation = if (material) 6.dp else 0.dp,
        shadowElevation = if (material) 6.dp else 0.dp,
    ) {
        Box(modifier = Modifier.clip(CircleShape)) {
            Box(
                modifier = Modifier
                    .onSizeChanged { viewportWidth = it.width }
                    .horizontalScroll(scrollState),
            ) {
                Box {
                    if (indicatorPlaced && selectedBounds != null) {
                        val density = LocalDensity.current
                        Box(
                            modifier = Modifier
                                .align(AbsoluteAlignment.TopLeft)
                                .absoluteOffset {
                                    IntOffset(indicatorX.value.roundToInt(), selectedBounds.y)
                                }
                                .width(with(density) { indicatorWidth.value.toDp() })
                                .height(with(density) { selectedBounds.height.toDp() })
                                .background(
                                    if (material) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        tokens.selectedTint
                                    },
                                    CircleShape,
                                )
                                .then(
                                    if (material) {
                                        Modifier
                                    } else {
                                        Modifier.border(
                                            tokens.selectedBorderWidth,
                                            tokens.accent,
                                            CircleShape,
                                        )
                                    },
                                ),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .padding(6.dp)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        folders.forEach { folder ->
                            FolderTab(
                                folder = folder,
                                selected = selectedId == folder.id,
                                onSelect = onSelect,
                                onLongPress = onLongPress,
                                onBounds = { bounds ->
                                    val key = folder.id ?: ALL_CHATS_KEY
                                    if (tabBounds[key] != bounds) tabBounds[key] = bounds
                                },
                            )
                        }
                        if (onManage != null) {
                            FolderManageTab(
                                onManage = onManage,
                                contentDescription = manageContentDescription,
                            )
                        }
                    }
                }
            }
            if (scrollState.canScrollForward) {
                val rtl = layoutDirection == LayoutDirection.Rtl
                val edgeFadeBrush = remember(barColor, rtl) {
                    if (rtl) {
                        Brush.horizontalGradient(listOf(barColor, Color.Transparent))
                    } else {
                        Brush.horizontalGradient(listOf(Color.Transparent, barColor))
                    }
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(tokens.shadowInset),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(24.dp)
                            .background(edgeFadeBrush),
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderTab(
    folder: FolderChipItem,
    selected: Boolean,
    onSelect: (Int?) -> Unit,
    onLongPress: ((FolderChipItem) -> Unit)?,
    onBounds: (FolderTabBounds) -> Unit,
) {
    RecompositionProbe("FolderTab", folder.id)
    val latestFolder = rememberUpdatedState(folder)
    val latestOnLongPress = rememberUpdatedState(onLongPress)
    val longPress = remember(onLongPress == null) {
        if (onLongPress == null) {
            Modifier
        } else {
            Modifier.onLongPressOnly { latestOnLongPress.value?.invoke(latestFolder.value) }
        }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val tokens = LocalAppearanceTokens.current
    val contentColor = if (selected) {
        if (tokens.mode == AppearanceMode.MaterialDesign3) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            tokens.onSurface
        }
    } else {
        tokens.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .height(44.dp)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInParent()
                onBounds(
                    FolderTabBounds(
                        x = position.x.roundToInt(),
                        y = position.y.roundToInt(),
                        width = coordinates.size.width,
                        height = coordinates.size.height,
                    ),
                )
            }
            .clip(CircleShape)
            .then(longPress)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Tab,
                onClick = { onSelect(folder.id) },
            )
            .then(
                if (selected) {
                    Modifier
                } else {
                    Modifier.semantics { contentDescription = folder.label }
                },
            )
            .padding(horizontal = if (selected) 16.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            folder.icon.imageVector,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = contentColor,
        )
        if (selected) {
            Text(
                text = folder.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp),
            )
            if (folder.showsBadge && (folder.unread > 0 || folder.mutedUnread > 0)) {
                UnreadCountRow(
                    unmuted = folder.unread,
                    muted = folder.mutedUnread,
                    compact = true,
                )
            }
        }
    }
}

@Composable
private fun FolderManageTab(
    onManage: () -> Unit,
    contentDescription: String?,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onManage,
            )
            .semantics {
                contentDescription?.let { this.contentDescription = it }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Add,
            contentDescription = null,
            tint = LocalAppearanceTokens.current.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderChip(
    folder: FolderChipItem,
    selected: Boolean,
    onSelect: (Int?) -> Unit,
    onLongPress: ((FolderChipItem) -> Unit)?,
) {
    RecompositionProbe("FolderChip", folder.id)
    val latestFolder = rememberUpdatedState(folder)
    val latestOnLongPress = rememberUpdatedState(onLongPress)
    val longPress = remember(onLongPress == null) {
        if (onLongPress == null) {
            Modifier
        } else {
            Modifier.onLongPressOnly { latestOnLongPress.value?.invoke(latestFolder.value) }
        }
    }
    val tokens = LocalAppearanceTokens.current
    val material = tokens.mode == AppearanceMode.MaterialDesign3
    FilterChip(
        selected = selected,
        onClick = { onSelect(folder.id) },
        border = if (material) {
            FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
            )
        } else {
            FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = tokens.borderColor,
                selectedBorderColor = tokens.accent,
                borderWidth = tokens.borderWidth,
                selectedBorderWidth = tokens.selectedBorderWidth,
            )
        },
        label = {
            Text(
                text = folder.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = longPress.then(
            if (tokens.mode == AppearanceMode.Neumorphism) {
                Modifier.appearanceElevation(tokens, RoundedCornerShape(tokens.itemCornerRadius))
            } else {
                Modifier
            },
        ),
        colors = if (material) {
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        } else {
            FilterChipDefaults.filterChipColors(
                containerColor = if (tokens.mode == AppearanceMode.Neumorphism) {
                    tokens.surfaceContainerHigh
                } else {
                    tokens.surfaceContainerWithAlpha
                },
                labelColor = tokens.onSurface,
                iconColor = tokens.onSurfaceVariant,
                selectedContainerColor = tokens.selectedTint,
                selectedLabelColor = tokens.onSurface,
                selectedLeadingIconColor = tokens.accent,
            )
        },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else {
            null
        },
        trailingIcon = if (folder.showsBadge && (folder.unread > 0 || folder.mutedUnread > 0)) {
            {
                UnreadCountRow(
                    unmuted = folder.unread,
                    muted = folder.mutedUnread,
                    compact = true,
                )
            }
        } else {
            null
        },
    )
}

internal const val ALL_CHATS_KEY = Int.MIN_VALUE
private const val MANAGE_CHIP_KEY = "folder-manage"

/**
 * Long press without giving up the child's own tap handling. The down event is observed in the
 * initial pass so the chip keeps its click, ripple and accessibility semantics, and the gesture
 * is dropped as soon as the pointer moves past the touch slop (that movement is a scroll).
 */
private fun Modifier.onLongPressOnly(onLongPress: () -> Unit): Modifier =
    this.pointerInput(onLongPress) {
        val slop = viewConfiguration.touchSlop * viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val pressed = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val delta = change.positionChange()
                    if (isScrollPastSlop(delta.x, delta.y, slop)) break
                }
                false
            } ?: true
            if (pressed) onLongPress()
        }
    }

/**
 * A gesture stops being a long press once the pointer travels past the touch slop; the
 * movement is a scroll. [touchSlopSquared] is already squared, so this compares in squared
 * units and stays a pure function the tests can pin.
 */
internal fun isScrollPastSlop(dx: Float, dy: Float, touchSlopSquared: Float): Boolean =
    dx * dx + dy * dy > touchSlopSquared
