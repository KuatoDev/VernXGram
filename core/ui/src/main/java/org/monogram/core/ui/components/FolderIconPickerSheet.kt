package org.monogram.core.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.monogram.core.ui.FolderIcon
import org.monogram.core.ui.R

private const val GRID_COLUMNS = 5

/** "MusicNote" reads as "Music Note" in search and accessibility labels. */
private fun FolderIcon.displayName(): String =
    name.replace(Regex("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])"), " ")

/**
 * Icon picker for one folder: every locally available folder icon in a searchable grid,
 * the current one ringed and scrolled into view. Picking applies at once and closes;
 * the choice is stored on this device only and never sent to the server. Shared by the
 * folder long-press menu and the folder editor so both entries offer the same picker.
 */
@Composable
fun FolderIconPickerSheet(
    title: String,
    folderLabel: String,
    selected: FolderIcon,
    onDismiss: () -> Unit,
    onPick: (FolderIcon) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    val icons = remember(query) {
        val needle = query.filter { it.isLetterOrDigit() }.lowercase()
        if (needle.isEmpty()) {
            FolderIcon.entries
        } else {
            FolderIcon.entries.filter { icon ->
                icon.name.lowercase().contains(needle) ||
                    icon.displayName().filter { it.isLetterOrDigit() }
                        .lowercase().contains(needle)
            }
        }
    }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex =
            (FolderIcon.entries.indexOf(selected) / GRID_COLUMNS) * GRID_COLUMNS,
    )
    var firstQuery by remember { mutableStateOf(true) }
    LaunchedEffect(query) {
        if (firstQuery) {
            firstQuery = false
        } else if (icons.isNotEmpty()) {
            gridState.scrollToItem(0)
        }
    }
    AppModalSheet(onDismissRequest = onDismiss) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
        )
        Text(
            text = folderLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        SearchField(
            query = query,
            onQueryChanged = { query = it },
            placeholder = stringResource(R.string.search_open),
            closeLabel = stringResource(R.string.search_close),
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .onFocusChanged { searchFocused = it.hasFocus },
        )
        if (icons.isEmpty()) {
            Text(
                text = stringResource(R.string.status_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(GRID_COLUMNS),
                state = gridState,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = tween(durationMillis = 220))
                    // Shrink while the keyboard is up so the sheet, which the modal
                    // pads above the IME, still fits the screen without clipping.
                    .heightIn(max = if (searchFocused) 200.dp else 360.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(icons, key = { it.name }) { icon ->
                    val isSelected = icon == selected
                    val itemShape = RoundedCornerShape(16.dp)
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = tween(durationMillis = 200),
                                placementSpec = tween(durationMillis = 200),
                                fadeOutSpec = tween(durationMillis = 200),
                            )
                            .height(56.dp)
                            .clip(itemShape)
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            )
                            .then(
                                if (isSelected) {
                                    Modifier.border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary,
                                        itemShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .selectable(
                                selected = isSelected,
                                interactionSource = interactionSource,
                                indication = ripple(),
                                role = Role.RadioButton,
                                onClick = { onPick(icon) },
                            )
                            .semantics {
                                contentDescription = "$folderLabel: ${icon.displayName()}"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            icon.imageVector,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
