package id.vern.zetagram.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.R
import java.io.File

/**
 * The one peer row every contact / group / channel / member picker uses:
 * avatar, name, status or username subtitle, and a check badge on the
 * avatar when the peer is selected. [selected] null renders a plain
 * navigation row; non-null makes the row a toggle ([multiSelect]) or a
 * radio choice. A null [onClick] renders a non-clickable row (no ripple)
 * for peers that are only listed, and [showAvatar] false drops the avatar
 * (the chat-avatar appearance setting) and moves the selected check to
 * the trailing edge so the selection stays visible without an avatar.
 */
@Composable
fun PeerPickerRow(
    title: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    selected: Boolean? = null,
    multiSelect: Boolean = true,
    enabled: Boolean = true,
    showAvatar: Boolean = true,
    avatarFile: File? = null,
    avatarPreviewBytes: ByteArray? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val clickModifier = when {
        onClick == null -> Modifier
        selected == null -> Modifier.clickable(enabled = enabled, onClick = onClick)
        multiSelect -> Modifier.toggleable(
            value = selected,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = { onClick() },
        )
        else -> Modifier.selectable(
            selected = selected,
            enabled = enabled,
            role = Role.RadioButton,
            onClick = onClick,
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(clickModifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showAvatar) Box {
            PeerAvatar(
                title = title,
                size = 48.dp,
                imageFile = avatarFile,
                previewBytes = avatarPreviewBytes,
            )
            if (selected == true) {
                SelectedCheckBadge(modifier = Modifier.align(Alignment.BottomEnd))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.takeIf { it.isNotBlank() }?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
        if (!showAvatar && selected == true) {
            SelectedCheckBadge()
        }
    }
}

@Composable
private fun SelectedCheckBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .border(2.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Check,
            contentDescription = stringResource(R.string.peer_picker_selected),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(12.dp),
        )
    }
}

/**
 * Full-height picker sheet: title, optional search field, a virtualized
 * [LazyColumn] body and an optional footer (confirm / cancel actions).
 * Peer pickers use this instead of an alert dialog so long contact and
 * group lists get the same surface Telegram gives them.
 */
@Composable
fun PeerPickerSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    query: String? = null,
    onQueryChange: ((String) -> Unit)? = null,
    searchPlaceholder: String = "",
    searchCloseLabel: String = "",
    header: @Composable (() -> Unit)? = null,
    footer: @Composable (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    AppModalSheet(
        onDismissRequest = onDismiss,
        modifier = modifier.fillMaxHeight(0.92f),
    ) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
            )
            header?.invoke()
            if (query != null && onQueryChange != null) {
                SearchField(
                    query = query,
                    onQueryChanged = onQueryChange,
                    placeholder = searchPlaceholder,
                    closeLabel = searchCloseLabel,
                )
            }
            val listState = rememberLazyListState()
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f).verticalFadingEdges(listState), state = listState) {
                content()
            }
            footer?.invoke()
        }
    }
}
