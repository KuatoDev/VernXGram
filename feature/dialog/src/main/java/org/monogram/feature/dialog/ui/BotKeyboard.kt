package org.monogram.feature.dialog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.monogram.core.models.BotCommand
import org.monogram.core.models.ReplyButton
import org.monogram.core.models.ReplyButtonType
import org.monogram.core.models.ReplyMarkup
import org.monogram.core.models.ReplyMarkupKind
import org.monogram.core.ui.theme.LocalAppearanceTokens
import org.monogram.core.ui.theme.appearanceBorder
import org.monogram.core.ui.theme.appearanceSurface

@Composable
internal fun BotKeyboardGrid(
    markup: ReplyMarkup,
    onClick: (ReplyButton) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = markup.kind == ReplyMarkupKind.Inline,
) {
    if (markup.rows.isEmpty()) return
    val appearanceTokens = LocalAppearanceTokens.current
    val minHeight = if (compact) 40.dp else 48.dp
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
    ) {
        markup.rows.forEach { row ->
            if (row.isEmpty()) return@forEach
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
            ) {
                row.forEach { button ->
                    val enabled = button.type != ReplyButtonType.Other && button.type != ReplyButtonType.Disabled
                    FilledTonalButton(
                        onClick = { onClick(button) },
                        enabled = enabled,
                        shape = appearanceTokens.pillShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = minHeight)
                            .appearanceBorder(
                                appearanceTokens,
                                appearanceTokens.pillShape,
                            )
                            .semantics { contentDescription = button.text },
                    ) {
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

/** The bot's command menu, opened from the composer's Menu button. */
@Composable
internal fun BotCommandMenu(
    commands: List<BotCommand>,
    onClick: (BotCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (commands.isEmpty()) return
    val appearanceTokens = LocalAppearanceTokens.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .appearanceSurface(
                tokens = appearanceTokens,
                shape = MaterialTheme.shapes.large,
                containerColor = appearanceTokens.surfaceContainerWithAlpha,
                elevated = true,
            ),
        color = Color.Transparent,
        shape = MaterialTheme.shapes.large,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            commands.forEachIndexed { index, command ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        color = if (appearanceTokens.borderWidth > 0.dp) {
                            appearanceTokens.borderColor
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClick(command) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .semantics { contentDescription = "/${command.command}" },
                ) {
                    Text(
                        text = "/${command.command}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = appearanceTokens.accent,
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
