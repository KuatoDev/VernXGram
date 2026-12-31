package id.vern.zetagram.core.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.Interests
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.ComposerSlotAction
import id.vern.zetagram.core.ui.ComposerStyle
import id.vern.zetagram.core.ui.loading.MonogramBusyIconButton
import id.vern.zetagram.core.ui.AppAnimatedVisibility
import id.vern.zetagram.core.ui.appAnimateColorAsState
import id.vern.zetagram.core.ui.animationsEnabled

fun composerSlotIcon(action: ComposerSlotAction, style: ComposerStyle): ImageVector =
    when (action) {
        ComposerSlotAction.None -> Icons.Outlined.Block
        ComposerSlotAction.Emoji -> Icons.Outlined.EmojiEmotions
        ComposerSlotAction.Stickers -> Icons.Outlined.Interests
        ComposerSlotAction.Gifs -> Icons.Outlined.GifBox
        ComposerSlotAction.Attach -> if (style == ComposerStyle.IOS) Icons.Outlined.Add else Icons.Outlined.AttachFile

        ComposerSlotAction.Photos -> Icons.Outlined.PhotoLibrary
        ComposerSlotAction.File -> Icons.AutoMirrored.Outlined.InsertDriveFile
        ComposerSlotAction.Location -> Icons.Outlined.LocationOn
    }

/** Shared geometry for the real composer and its settings preview. The caller owns text input. */
@Composable
fun ChatComposerLayout(
    style: ComposerStyle,
    leftAction: ComposerSlotAction,
    rightAction: ComposerSlotAction,
    leftEnabled: Boolean,
    rightEnabled: Boolean,
    sendEnabled: Boolean,
    sending: Boolean,
    editing: Boolean,
    leftDescription: String,
    rightDescription: String,
    sendDescription: String,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onSend: () -> Unit,
    onSendLongClick: (() -> Unit)? = null,
    sendMenu: (@Composable () -> Unit)? = null,
    sendOptionsDescription: String? = null,
    draftText: String = "",
    trailingAction: (@Composable () -> Unit)? = null,
    topTrailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    field: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val ios = style == ComposerStyle.IOS
    // The composer does not morph inside the chat morph window: size,
    // send color and the trailing/editor slots land statically.
    val morphWindow = navMorphWindowActive()
    val sendColor by appAnimateColorAsState(
        if (sendEnabled) scheme.primary else scheme.surfaceContainerHighest,
        if (morphWindow) snap() else ControlMotion.effects(), label = "composerSendColor",
    )
    val actionSize = 48.dp
    val actionGap = 8.dp
    val iconSize = 40.dp
    val iconInset = 4.dp
    val showLeft = leftAction != ComposerSlotAction.None
    val showRight = rightAction != ComposerSlotAction.None
    val showTrailingAction = trailingAction != null && draftText.isNotBlank() && !sending
    val toolGap = if (showRight) 2.dp else 0.dp
    val fieldStart = if (showLeft) 2.dp else 14.dp
    val fieldEnd = 4.dp
    val slotColors = IconButtonDefaults.iconButtonColors(contentColor = scheme.onSurfaceVariant)
    val leftButton: @Composable () -> Unit = {
        IconButton(onClick = onLeft, enabled = leftEnabled, colors = slotColors, modifier = Modifier.size(iconSize).clip(CircleShape)) {
            ControlMorphContent(state = leftAction, label = "composerLeftAction") { action ->
                Icon(composerSlotIcon(action, style), leftDescription)
            }
        }
    }
    val rightButton: @Composable () -> Unit = {
        IconButton(onClick = onRight, enabled = rightEnabled, colors = slotColors, modifier = Modifier.size(iconSize).clip(CircleShape)) {
            ControlMorphContent(state = rightAction, label = "composerRightAction") { action ->
                Icon(composerSlotIcon(action, style), rightDescription)
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val textWidth = with(LocalDensity.current) {
            val leftWidth = if (showLeft) actionSize else 0.dp
            val rightWidth = if (showRight) iconSize else 0.dp
            val toolWidth = if (showTrailingAction) iconSize + toolGap else 0.dp
            val occupied = actionSize + actionGap + leftWidth + rightWidth + toolWidth + fieldStart + fieldEnd + iconInset
            (constraints.maxWidth - occupied.roundToPx()).coerceAtLeast(1)
        }
        val measurer = rememberTextMeasurer()
        // At the default text size, three lines leave room for the overlay above the bottom buttons.
        val showEditor = topTrailing != null && draftText.isNotEmpty() && measurer.measure(
            text = draftText,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 3,
            constraints = Constraints(maxWidth = textWidth),
        ).lineCount >= 3
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(actionGap),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .animateContentSize(
                        animationSpec = if (morphWindow) snap() else ControlMotion.size(),
                        alignment = Alignment.BottomStart,
                    )
                    .heightIn(min = actionSize),
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerHigh,
            ) {
                Box {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(end = iconInset),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        if (showLeft) {
                            Box(Modifier.size(actionSize), contentAlignment = Alignment.Center) { leftButton() }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = actionSize)
                                .padding(
                                    start = fieldStart,
                                    end = fieldEnd + if (showEditor && !showRight && !showTrailingAction) iconSize else 0.dp,
                                ),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            field()
                        }
                        Row(Modifier.height(actionSize), verticalAlignment = Alignment.CenterVertically) {
                            AppAnimatedVisibility(
                                visible = showTrailingAction,
                                enter = if (morphWindow) {
                                    EnterTransition.None
                                } else {
                                    fadeIn(ControlMotion.effects()) +
                                        expandHorizontally(animationSpec = ControlMotion.size())
                                },
                                exit = if (morphWindow) {
                                    ExitTransition.None
                                } else {
                                    fadeOut(ControlMotion.effects()) +
                                        shrinkHorizontally(animationSpec = ControlMotion.size())
                                },
                            ) {
                                Box(Modifier.padding(end = toolGap)) { trailingAction?.invoke() }
                            }
                            if (showRight) rightButton()
                        }
                    }
                    Box(Modifier.matchParentSize()) {
                        AppAnimatedVisibility(
                            visible = showEditor,
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = iconInset, end = iconInset),
                            enter = if (morphWindow) {
                                EnterTransition.None
                            } else {
                                fadeIn(ControlMotion.effects()) +
                                    scaleIn(ControlMotion.morph(), initialScale = 0.85f)
                            },
                            exit = if (morphWindow) {
                                ExitTransition.None
                            } else {
                                fadeOut(ControlMotion.effects()) +
                                    scaleOut(ControlMotion.exit(), targetScale = 0.85f)
                            },
                        ) {
                            topTrailing?.invoke()
                        }
                    }
                }
            }
            Box {
                MonogramBusyIconButton(
                    onClick = onSend,
                    onLongClick = onSendLongClick,
                    onLongClickLabel = sendOptionsDescription,
                    busy = sending,
                    enabled = sendEnabled,
                    modifier = Modifier.size(actionSize).controlSelectedScale(sendEnabled),
                    shape = if (style == ComposerStyle.Material) RoundedCornerShape(16.dp) else CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = sendColor,
                        contentColor = if (sendEnabled) scheme.onPrimary else scheme.onSurfaceVariant,
                        disabledContainerColor = sendColor,
                        disabledContentColor = if (sending) scheme.onPrimary else scheme.onSurfaceVariant,
                    ),
                    status = sendDescription,
                    icon = {
                        ControlMorphContent(state = editing, label = "composerSendIcon") { isEditing ->
                            Icon(
                                when {
                                    isEditing -> Icons.Outlined.Check
                                    ios -> Icons.Outlined.ArrowUpward
                                    else -> Icons.AutoMirrored.Outlined.Send
                                },
                                sendDescription,
                            )
                        }
                    },
                )
                sendMenu?.invoke()
            }
        }
    }
}
