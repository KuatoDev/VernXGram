package id.vern.zetagram.feature.dialog.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.models.BotCommand
import id.vern.zetagram.core.models.ReplyButton
import id.vern.zetagram.core.models.ReplyButtonType
import id.vern.zetagram.core.models.ReplyMarkup
import id.vern.zetagram.core.models.ReplyMarkupKind
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.components.verticalScrollWithFadingEdges

@Composable
internal fun BotKeyboardGrid(
    markup: ReplyMarkup,
    onClick: (ReplyButton, Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = markup.kind == ReplyMarkupKind.Inline,
    busyIndex: Int? = null,
) {
    if (markup.rows.isEmpty()) return
    val minHeight = if (compact) 40.dp else 48.dp
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
    ) {
        var flatIndex = 0
        markup.rows.forEach { row ->
            if (row.isEmpty()) return@forEach
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
            ) {
                row.forEach { button ->
                    val buttonIndex = flatIndex++
                    val busy = buttonIndex == busyIndex
                    // Other stays clickable so the store can name the
                    // unsupported type; Disabled is the bot's own off state.
                    val enabled = button.type != ReplyButtonType.Disabled && !busy
                    FilledTonalButton(
                        onClick = { onClick(button, buttonIndex) },
                        enabled = enabled,
                        shape = RoundedCornerShape(percent = 50),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = minHeight)
                            .semantics { contentDescription = button.text },
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                        Text(
                            text = button.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The bot's command menu, opened from the composer's Menu button. The dock
 * morphs the panel open from that button; each command then staggers in
 * (fade plus a short rise, first screenful only) while [visible] is true.
 * Rows animate through graphicsLayer only, so the stagger never relayouts
 * the panel or fights its expand animation. Animations off snaps.
 */
@Composable
internal fun BotCommandMenu(
    commands: List<BotCommand>,
    onClick: (BotCommand) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    if (commands.isEmpty()) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 320.dp)
                .verticalScrollWithFadingEdges(),
        ) {
            commands.forEachIndexed { index, command ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                // Animatable from 0, not animateFloatAsState: the panel
                // first composes already visible, so a state animation
                // would start at its target and the stagger never plays.
                val animations = animationsEnabled()
                val stagger = remember { Animatable(0f) }
                LaunchedEffect(visible, animations) {
                    when {
                        !animations -> stagger.snapTo(if (visible) 1f else 0f)
                        visible -> stagger.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 240,
                                delayMillis = index.coerceAtMost(8) * 35,
                            ),
                        )

                        else -> stagger.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 140),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = stagger.value
                            translationY = (1f - stagger.value) * 14.dp.toPx()
                        }
                        .clickable { onClick(command) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .semantics { contentDescription = "/${command.command}" },
                ) {
                    Text(
                        text = "/${command.command}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (command.description.isNotBlank()) {
                        Text(
                            text = command.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
