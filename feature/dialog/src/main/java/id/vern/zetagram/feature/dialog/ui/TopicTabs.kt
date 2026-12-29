package id.vern.zetagram.feature.dialog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.ForumTopic
import id.vern.zetagram.core.models.ForumTopicsView
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.components.UnreadBadge
import id.vern.zetagram.core.ui.components.horizontalFadingEdges
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.core.ui.menu.AppDropdownMenu

/** Overflow menu switching this chat between the topic list and topic tabs. */
@Composable
internal fun TopicsViewMenu(
    view: ForumTopicsView,
    onCreateTopic: (() -> Unit)? = null,
    onReorderPinnedTopics: (() -> Unit)? = null,
    onSelect: (ForumTopicsView) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.dialog_topics_view),
            )
        }
        AppDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.dialog_topics_view_list)) },
                leadingIcon = {
                    if (view == ForumTopicsView.List) {
                        Icon(Icons.Outlined.Check, contentDescription = null)
                    } else {
                        Box(Modifier.size(24.dp))
                    }
                },
                onClick = {
                    expanded = false
                    onSelect(ForumTopicsView.List)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.dialog_topics_view_tabs)) },
                leadingIcon = {
                    if (view == ForumTopicsView.Tabs) {
                        Icon(Icons.Outlined.Check, contentDescription = null)
                    } else {
                        Box(Modifier.size(24.dp))
                    }
                },
                onClick = {
                    expanded = false
                    onSelect(ForumTopicsView.Tabs)
                },
            )
            if (onCreateTopic != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.dialog_topic_create)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                    },
                    onClick = {
                        expanded = false
                        onCreateTopic()
                    },
                )
            }
            if (onReorderPinnedTopics != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.dialog_topic_reorder)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Reorder, contentDescription = null)
                    },
                    onClick = {
                        expanded = false
                        onReorderPinnedTopics()
                    },
                )
            }
        }
    }
}

@Composable
internal fun TopicTabStrip(
    topics: List<ForumTopic>,
    currentTopicId: Int,
    hasMore: Boolean,
    onSelect: (ForumTopic) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = remember(topics, currentTopicId) {
        ForumIo.tabTopics(topics, currentTopicId)
    }
    val listState = rememberLazyListState()
    val animations = animationsEnabled()
    val selectedIndex = tabs.indexOfFirst { it.id == currentTopicId }
    LaunchedEffect(selectedIndex, tabs.size, animations) {
        if (selectedIndex > 0) {
            if (animations) listState.animateScrollToItem(selectedIndex)
            else listState.scrollToItem(selectedIndex)
        }
    }
    LaunchedEffect(listState, hasMore, tabs.size) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= tabs.lastIndex - 3
        }.collect { nearEnd ->
            if (nearEnd && hasMore) onLoadMore()
        }
    }
    if (tabs.isEmpty()) return
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer).horizontalFadingEdges(listState),
        state = listState,
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(tabs, key = { _, topic -> topic.id }) { _, topic ->
            TopicTab(
                topic = topic,
                selected = topic.id == currentTopicId,
                onClick = { if (topic.id != currentTopicId) onSelect(topic) },
            )
        }
    }
}

@Composable
private fun TopicTab(
    topic: ForumTopic,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val unreadLabel = if (topic.unreadCount > 0) {
        stringResource(R.string.dialog_topic_unread, topic.unreadCount)
    } else {
        ""
    }
    val description = buildString {
        append(topic.title)
        if (topic.closed) {
            append(" · ")
            append(stringResource(R.string.dialog_topic_closed))
        }
        if (unreadLabel.isNotEmpty()) {
            append(" · ")
            append(unreadLabel)
        }
    }
    Column(
        modifier = Modifier
            .widthIn(max = 180.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = description
                role = Role.Tab
                this.selected = selected
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (topic.closed) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = topic.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            UnreadBadge(count = topic.unreadCount, muted = false, compact = true)
        }
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    // The selected tab is already marked by its indicator fill;
                    // an accent underline would be a second line marker.
                    // The track stays for unselected tabs and keeps the height.
                    if (selected) {
                        Color.Transparent
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                ),
        )
    }
}
