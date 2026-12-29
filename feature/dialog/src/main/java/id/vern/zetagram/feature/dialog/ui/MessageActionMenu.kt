package id.vern.zetagram.feature.dialog.ui

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.ReactionChoice
import id.vern.zetagram.core.ui.menu.AppMenuDefaults
import id.vern.zetagram.core.ui.menu.AppMenuGroup
import id.vern.zetagram.core.ui.menu.AppMenuGrowth
import id.vern.zetagram.core.ui.menu.AppMenuItem
import id.vern.zetagram.core.ui.menu.AppMenuMotion
import id.vern.zetagram.core.ui.menu.AppMenuSurface
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.core.ui.AppAnimatedVisibility

data class MessageMenuActions(
    val canReply: Boolean,
    val canCopy: Boolean,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val canForward: Boolean,
    val canTranslate: Boolean = false,
    val canTranscribe: Boolean = false,
    val canSummarize: Boolean = false,
    val canPin: Boolean = false,
    val isPinned: Boolean = false,
    val canReport: Boolean = false,
    val canCopyLink: Boolean = false,
    val canSaveToSaved: Boolean = false,
    val canReplyElsewhere: Boolean = false,
    val forwardRestricted: Boolean,
    val translationError: TelegramError? = null,
    val providerRequired: Boolean = false,
)

@Composable
fun MessageActionMenu(
    expanded: Boolean,
    message: Message?,
    actions: MessageMenuActions,
    onDismiss: () -> Unit,
    onReply: (Message) -> Unit,
    onCopy: (Message) -> Unit,
    onEdit: (Message) -> Unit,
    onDelete: (Message) -> Unit,
    onForward: (Message) -> Unit,
    onPin: (Message, Boolean) -> Unit = { _, _ -> },
    onExtraAction: (Message, MessageExtraAction) -> Unit = { _, _ -> },
    onTranslate: (Message) -> Unit = {},
    onTranscribe: (Message) -> Unit = {},
    onRetryTranslationAvailability: () -> Unit = {},
    onSummarize: (Message) -> Unit = {},
    onReact: ((emoticon: String, documentId: Long) -> Unit)? = null,
    recentReactions: List<ReactionChoice> = emptyList(),
    outgoing: Boolean = false,
    alignToAnchorEnd: Boolean = outgoing,
    growth: AppMenuGrowth? = null,
    seenByRow: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    visibilityState: MutableTransitionState<Boolean>? = null,
) {
    val visible = visibilityState ?: remember { MutableTransitionState(false) }
    visible.targetState = expanded && message != null
    if (visible.isIdle && !visible.currentState && !visible.targetState) return
    val target = message ?: return
    val origin = TransformOrigin(
        pivotFractionX = if (alignToAnchorEnd) 1f else 0f,
        pivotFractionY = if (growth == AppMenuGrowth.Above) 1f else 0f,
    )
    AppAnimatedVisibility(
        visibleState = visible,
        enter = fadeIn(AppMenuMotion.OpenSpec) + scaleIn(
            AppMenuMotion.OpenSpec,
            initialScale = AppMenuMotion.InitialScale,
            transformOrigin = origin
        ),
        exit = fadeOut(AppMenuMotion.CloseSpec),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.widthIn(min = 196.dp, max = AppMenuDefaults.MaxWidth),
            horizontalAlignment = if (alignToAnchorEnd) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(AppMenuDefaults.SurfaceGap),
        ) {
            if (onReact != null) {
                ReactionPickerStrip(
                    recent = recentReactions,
                    compact = true,
                    onReact = { emoji, doc ->
                        onReact(emoji, doc)
                        onDismiss()
                    },
                )
            }
            seenByRow?.invoke()
            AppMenuSurface(modifier = Modifier.fillMaxWidth()) {
                AppMenuGroup {
                    if (actions.providerRequired) TextToolsProviderHint()
                    actions.translationError?.let {
                        TextToolsError(
                            it, onRetryTranslationAvailability
                        )
                    }
                    if (actions.canTranslate && actions.translationError == null) {
                        AppMenuItem(
                            text = stringResource(R.string.dialog_tools_translate),
                            icon = Icons.Outlined.Translate,
                            onClick = {
                                onTranslate(target)
                                onDismiss()
                            },
                        )
                    }
                    if (actions.canTranscribe) {
                        AppMenuItem(
                            text = stringResource(R.string.dialog_mc_transcribe),
                            icon = Icons.Outlined.Subtitles,
                            onClick = {
                                onTranscribe(target)
                                onDismiss()
                            },
                        )
                    }
                    if (actions.canSummarize) {
                        AppMenuItem(
                            text = stringResource(R.string.dialog_tools_summary),
                            icon = Icons.Outlined.Summarize,
                            onClick = {
                                onSummarize(target)
                                onDismiss()
                            },
                        )
                    }
                    if (actions.canReply) {
                        AppMenuItem(
                            text = stringResource(R.string.dialog_reply),
                            icon = Icons.AutoMirrored.Outlined.Reply,
                            onClick = {
                                onReply(target)
                                onDismiss()
                            },
                        )
                    }
                    if (actions.canPin) {
                        AppMenuItem(
                            text = stringResource(
                                if (actions.isPinned) {
                                    R.string.dialog_unpin_message
                                } else {
                                    R.string.dialog_pin_message
                                },
                            ),
                            icon = Icons.Outlined.PushPin,
                            onClick = {
                                onPin(target, !actions.isPinned)
                                onDismiss()
                            },
                        )
                    }
                    if (actions.canReplyElsewhere) {
                        AppMenuItem(
                            text = stringResource(R.string.dialog_reply_elsewhere_title),
                            icon = Icons.AutoMirrored.Outlined.Reply,
                            onClick = {
                                onExtraAction(target, MessageExtraAction.ReplyElsewhere)
                                onDismiss()
                            },
                        )
                    }
                    if (actions.canSaveToSaved) {
                        AppMenuItem(
                            text = stringResource(R.string.dialog_save_to_saved),
                            icon = Icons.Outlined.Bookmark,
                            onClick = {
                                onExtraAction(target, MessageExtraAction.SaveToSaved)
                                onDismiss()
                            },
                        )
                    }
                    if (actions.canCopyLink) {
                        AppMenuItem(
                            text = stringResource(R.string.dialog_copy_link),
                            icon = Icons.Outlined.Link,
                            onClick = {
                                onExtraAction(target, MessageExtraAction.CopyLink)
                                onDismiss()
                            },
                        )
                    }
                    if (actions.forwardRestricted || actions.canForward) {
                        AppMenuItem(
                            text = stringResource(R.string.dialog_forward),
                            icon = Icons.AutoMirrored.Outlined.Forward,
                            enabled = actions.canForward,
                            contentDescription = if (actions.forwardRestricted && !actions.canForward) {
                                stringResource(R.string.dialog_forward_restricted)
                            } else {
                                null
                            },
                            onClick = {
                                onForward(target)
                                onDismiss()
                            },
                        )
                    }
                }
                if (actions.canCopy || actions.canEdit) {
                    AppMenuGroup {
                        if (actions.canCopy) {
                            AppMenuItem(
                                text = stringResource(R.string.dialog_copy),
                                icon = Icons.Outlined.ContentCopy,
                                onClick = {
                                    onCopy(target)
                                    onDismiss()
                                },
                            )
                        }
                        if (actions.canEdit) {
                            AppMenuItem(
                                text = stringResource(R.string.dialog_edit),
                                icon = Icons.Outlined.Edit,
                                onClick = {
                                    onEdit(target)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
                if (actions.canReport || actions.canDelete) {
                    AppMenuGroup {
                        if (actions.canReport) {
                            AppMenuItem(
                                text = stringResource(R.string.dialog_report_action),
                                icon = Icons.Outlined.Flag,
                                onClick = {
                                    onExtraAction(target, MessageExtraAction.Report)
                                    onDismiss()
                                },
                            )
                        }
                        if (actions.canDelete) {
                        AppMenuItem(
                            text = stringResource(R.string.dialog_delete),
                            icon = Icons.Outlined.Delete,
                            destructive = true,
                            onClick = {
                                onDelete(target)
                                onDismiss()
                            },
                        )
                        }
                    }
                }
            }
        }
    }
}
