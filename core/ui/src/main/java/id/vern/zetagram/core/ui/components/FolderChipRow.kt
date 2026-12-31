package id.vern.zetagram.core.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.AppAnimatedVisibility
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import id.vern.zetagram.core.ui.FolderIcon
import id.vern.zetagram.core.ui.perf.RecompositionProbe
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.ifAnimations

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
) {
    RecompositionProbe("FolderChipRow")
    val folders = chips.items
    // Static inside the chat morph window: badge-driven chip widths and
    // the centering scroll must not move alongside the avatar/title
    // morph. Animations is an effect key so a centering scroll already
    // in flight when the morph starts is cancelled into a snap instead
    // of finishing under it; when the window clears the effect reruns
    // onto the already-centered chip and does not move it.
    val morphWindow = navMorphWindowActive()
    val animations = animationsEnabled() && !morphWindow
    val listState = rememberLazyListState()
    LaunchedEffect(selectedId, folders.size, animations) {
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
            if (animations) {
                listState.animateScrollToItem(index, centeredOffset)
            } else {
                listState.scrollToItem(index, centeredOffset)
            }
        }
    }
    Box(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup().horizontalFadingEdges(listState),
            contentPadding = PaddingValues(start = 16.dp, end = 32.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(
                folders,
                key = { _, folder -> folder.id ?: ALL_CHATS_KEY },
            ) { index, folder ->
                FolderChip(
                    modifier = listItemMotion(
                        index = index,
                        animateAppearance = !morphWindow,
                        animatePlacement = !morphWindow,
                    ),
                    folder = folder,
                    selected = selectedId == folder.id,
                    onSelect = onSelect,
                    onLongPress = onLongPress,
                )
            }
            if (onManage != null) {
                item(key = MANAGE_CHIP_KEY) {
                    FilterChip(
                        modifier = listItemMotion(
                            index = folders.size,
                            animateAppearance = !morphWindow,
                            animatePlacement = !morphWindow,
                        ).semantics {
                            manageContentDescription?.let { contentDescription = it }
                        },
                        selected = false,
                        onClick = onManage,
                        label = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    )
                }
            }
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

/**
 * The folders-at-bottom placement for up to four folders: one floating tab bar, not a row of
 * chips. All folder tabs live inside a single pill-shaped surface; the selected tab expands to
 * icon plus label over the Material 3 secondaryContainer indicator (no border), and every
 * other tab is icon only in a uniform slot. Tabs carry no border or container of their own.
 * The label is capped to the width left by the uniform slots, edge padding and gaps, so the
 * bar never outgrows its centered space beside the FAB and clips a slot at one edge. Tap
 * selects, long press opens the folder menu, and the bar scrolls horizontally only when even
 * the minimum label width outgrows the available width.
 */
@Composable
fun FolderFloatingTabBar(
    chips: FolderChips,
    selectedId: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: ((FolderChipItem) -> Unit)? = null,
) {
    RecompositionProbe("FolderFloatingTabBar")
    // Static inside the chat morph window, as on the chip row: the
    // indicator, the bar size and the centering scroll snap instead of
    // gliding alongside the avatar/title morph.
    val morphWindow = navMorphWindowActive()
    val animations = animationsEnabled() && !morphWindow
    val folders = chips.items
    val barColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val scrollState = rememberScrollState()
    val tabBounds = remember { mutableStateMapOf<Int, FolderTabBounds>() }
    var viewportWidth by remember { mutableIntStateOf(0) }
    val selectedKey = selectedId ?: ALL_CHATS_KEY
    val selectedBounds = tabBounds[selectedKey]
    val motionEnabled = controlMotionEnabled()

    val indicatorX = remember { Animatable(0f) }
    val indicatorWidth = remember { Animatable(0f) }
    var indicatorPlaced by remember { mutableStateOf(false) }
    // morphWindow is a key so an indicator glide already in flight when
    // the morph starts snaps to its bounds instead of finishing under
    // it; when the window clears it animates to the same bounds.
    LaunchedEffect(selectedBounds, motionEnabled, morphWindow) {
        val bounds = selectedBounds ?: return@LaunchedEffect
        if (!indicatorPlaced || !animations) {
            indicatorX.snapTo(bounds.x.toFloat())
            indicatorWidth.snapTo(bounds.width.toFloat())
            indicatorPlaced = true
        } else if (!motionEnabled) {
            indicatorX.snapTo(bounds.x.toFloat())
            indicatorWidth.snapTo(bounds.width.toFloat())
        } else {
            val spec = spring<Float>(
                dampingRatio = 0.85f,
                stiffness = Spring.StiffnessMediumLow,
            ).ifAnimations(animations)
            launch { indicatorX.animateTo(bounds.x.toFloat(), spec) }
            launch { indicatorWidth.animateTo(bounds.width.toFloat(), spec) }
        }
    }
    // Keep the selected tab centered, as the chip row did; badge-driven width
    // changes of an already centered tab do not recenter it. Inside the
    // morph window the guard is bypassed so the snap below lands the tab
    // centered even when the window cancelled a centering scroll already
    // in flight; without it the bar stayed frozen off-center.
    var centeredKey by remember { mutableStateOf<Int?>(null) }
    val layoutDirection = LocalLayoutDirection.current
    LaunchedEffect(selectedKey, selectedBounds, viewportWidth, layoutDirection, animations) {
        val bounds = selectedBounds ?: return@LaunchedEffect
        if (viewportWidth <= 0 || (centeredKey == selectedKey && animations)) {
            return@LaunchedEffect
        }
        centeredKey = selectedKey
        val center = bounds.x + bounds.width / 2
        // Scroll values run from the start edge, which is the right edge in RTL.
        val fromStart = if (layoutDirection == LayoutDirection.Ltr) {
            center
        } else {
            scrollState.maxValue + viewportWidth - center
        }
        val target = (fromStart - viewportWidth / 2).coerceIn(0, scrollState.maxValue)
        if (animations) {
            scrollState.animateScrollTo(target)
        } else {
            scrollState.scrollTo(target)
        }
    }

    BoxWithConstraints(modifier = modifier) {
        // Symmetric geometry, identical for every selected position: one
        // padding value on all four sides, because the 44.dp tabs inside the
        // 56.dp bar leave 6.dp above and below and the row keeps the same
        // 6.dp at both edges. Tab bounds are measured in the row's content
        // area, after this padding, while the indicator is drawn from the
        // wrapping Box's edge, so the indicator adds barPadding back on both
        // axes. 2.dp between every pair of slots, one 30.dp slot per
        // icon-only tab, and 8.dp padding on both sides of the selected
        // pill's content. Only the label flexes: it is capped to whatever
        // width those fixed parts leave inside the available
        // (screen-centered, FAB-clear) width, so no slot is clipped at one
        // edge while the other edge keeps its padding.
        val barPadding = 6.dp
        val selectedFolder = folders.firstOrNull { it.id == selectedId }
        val fontScale = LocalDensity.current.fontScale
        val badgeReserve = if (
            selectedFolder != null && selectedFolder.showsBadge &&
            (selectedFolder.unread > 0 || selectedFolder.mutedUnread > 0)
        ) {
            val counts = listOf(selectedFolder.unread, selectedFolder.mutedUnread).filter { it > 0 }
            // 4.dp label-to-badge gap, then per badge 12.dp padding plus a
            // 7.dp-per-digit allowance at labelSmall, 4.dp between badges.
            (4.0 + counts.sumOf { 12.0 + it.toString().length * 7.0 * fontScale } +
                4.0 * (counts.size - 1)).toFloat().dp
        } else {
            0.dp
        }
        val slotCount = folders.size
        val fixedWidth = barPadding * 2 + 2.dp * (slotCount - 1) + 30.dp * (slotCount - 1) +
            40.dp + badgeReserve
        val labelMaxWidth = if (maxWidth == Dp.Infinity) {
            160.dp
        } else {
            // The 12.dp shadow room on both sides is inside maxWidth.
            (maxWidth - fixedWidth - 24.dp).coerceIn(24.dp, 160.dp)
        }
        // animateContentSize clips to its animated bounds, which cut the
        // bar's 6.dp elevation shadow off in a straight line at the bar
        // edge. The shadow room padding lives inside those bounds; the
        // caller compensates its outer padding by the same 12.dp, so the
        // bar itself keeps its exact position and size.
        Box(
            modifier = Modifier
                .animateContentSize(
                    animationSpec = if (animations) {
                        spring<IntSize>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                    } else {
                        snap<IntSize>()
                    },
                )
                .padding(12.dp),
        ) {
        Surface(
            // Pinned, not derived from the 44.dp tabs plus barPadding above
            // and below, so the bar height stays FolderFloatingTabBarHeight.
            modifier = Modifier.height(FolderFloatingTabBarHeight),
            shape = CircleShape,
            color = barColor,
            // 6.dp tonal matches the compose FAB's elevation beside the bar, so
            // both surfaces render the identical color.
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
        ) {
            Box(modifier = Modifier.clip(CircleShape)) {
                Box(
                    modifier = Modifier
                        .onSizeChanged { viewportWidth = it.width }
                        .horizontalFadingEdges(scrollState).horizontalScroll(scrollState),
                ) {
                    Box {
                        if (indicatorPlaced && selectedBounds != null) {
                            val density = LocalDensity.current
                            val barPaddingPx = with(density) { barPadding.roundToPx() }
                            Box(
                                modifier = Modifier
                                    .align(AbsoluteAlignment.TopLeft)
                                    .absoluteOffset {
                                        IntOffset(
                                            indicatorX.value.roundToInt() + barPaddingPx,
                                            selectedBounds.y + barPaddingPx,
                                        )
                                    }
                                    .width(with(density) { indicatorWidth.value.toDp() })
                                    .height(with(density) { selectedBounds.height.toDp() })
                                    .background(
                                        MaterialTheme.colorScheme.secondaryContainer,
                                        CircleShape,
                                    ),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .padding(barPadding)
                                .selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            folders.forEach { folder ->
                                FolderTab(
                                    folder = folder,
                                    selected = selectedId == folder.id,
                                    onSelect = onSelect,
                                    onLongPress = onLongPress,
                                    labelMaxWidth = labelMaxWidth,
                                    onBounds = { bounds ->
                                        val key = folder.id ?: ALL_CHATS_KEY
                                        if (tabBounds[key] != bounds) tabBounds[key] = bounds
                                    },
                                )
                            }
                        }
                    }
                }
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
    labelMaxWidth: Dp,
    onBounds: (FolderTabBounds) -> Unit,
) {
    RecompositionProbe("FolderTab", folder.id)
    val animations = animationsEnabled() && !navMorphWindowActive()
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
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .height(44.dp)
            .animateContentSize(
                animationSpec = if (animations) ControlMotion.size() else snap(),
            )
            // Bounds are relative to the bar row's content area, inside its
            // padding, so the caller adds barPadding back when drawing the
            // indicator from the wrapping Box's edge.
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
            .padding(horizontal = if (selected) 8.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            folder.icon.imageVector,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = contentColor,
        )
        AppAnimatedVisibility(
            visible = selected,
            enter = if (animations) {
                fadeIn(tween(180)) + expandHorizontally(
                    spring<IntSize>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                )
            } else {
                EnterTransition.None
            },
            exit = if (animations) {
                fadeOut(tween(120)) + shrinkHorizontally(
                    spring<IntSize>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                )
            } else {
                ExitTransition.None
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = folder.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = labelMaxWidth),
            )
            if (folder.showsBadge) {
                UnreadCountRow(
                    unmuted = folder.unread,
                    muted = folder.mutedUnread,
                    compact = true,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderChip(
    modifier: Modifier = Modifier,
    folder: FolderChipItem,
    selected: Boolean,
    onSelect: (Int?) -> Unit,
    onLongPress: ((FolderChipItem) -> Unit)?,
) {
    RecompositionProbe("FolderChip", folder.id)
    val animations = animationsEnabled() && !navMorphWindowActive()
    val latestFolder = rememberUpdatedState(folder)
    val latestOnLongPress = rememberUpdatedState(onLongPress)
    val longPress = remember(onLongPress == null) {
        if (onLongPress == null) {
            Modifier
        } else {
            Modifier.onLongPressOnly { latestOnLongPress.value?.invoke(latestFolder.value) }
        }
    }
    FilterChip(
        selected = selected,
        onClick = { onSelect(folder.id) },
        label = {
            Text(
                text = folder.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier
            .controlSelectedScale(selected)
            .animateContentSize(if (animations) ControlMotion.size() else snap())
            .then(longPress),
        leadingIcon = {
            AppAnimatedVisibility(
                visible = selected,
                enter = if (animations) {
                    fadeIn(ControlMotion.effects()) +
                        expandHorizontally(ControlMotion.size())
                } else {
                    EnterTransition.None
                },
                exit = if (animations) {
                    fadeOut(ControlMotion.effects()) +
                        shrinkHorizontally(ControlMotion.size())
                } else {
                    ExitTransition.None
                },
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        },
        trailingIcon = if (folder.showsBadge) {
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
