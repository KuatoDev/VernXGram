package org.monogram.feature.call.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallMade
import androidx.compose.material.icons.outlined.CallMissed
import androidx.compose.material.icons.outlined.CallReceived
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date
import org.monogram.core.models.CallHistoryEntry
import org.monogram.core.ui.components.PeerAvatar
import org.monogram.feature.call.CallHistoryComponent
import org.monogram.feature.call.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallHistoryScreen(component: CallHistoryComponent, modifier: Modifier = Modifier) {
    val state by component.state.collectAsStateWithLifecycle()
    // Recompose rows when the vault locks/unlocks under this screen.
    val chatLock by component.chatLockState.collectAsStateWithLifecycle()
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.call_history_title)) },
                navigationIcon = {
                    IconButton(onClick = component::back) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.call_close),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HistoryFilterChip(
                    label = stringResource(R.string.call_history_all),
                    selected = !state.missedOnly,
                    onClick = { component.setMissedOnly(false) },
                )
                HistoryFilterChip(
                    label = stringResource(R.string.call_history_missed),
                    selected = state.missedOnly,
                    onClick = { component.setMissedOnly(true) },
                )
            }
            if (state.lockedNotice) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.call_history_locked_notice),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = component::dismissLockedNotice) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.call_close),
                        )
                    }
                }
            }
            when {
                state.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

                state.entries.isEmpty() -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = state.error?.let {
                            stringResource(R.string.call_history_failed, it)
                        } ?: stringResource(
                            if (state.missedOnly) {
                                R.string.call_history_missed_empty
                            } else {
                                R.string.call_history_empty
                            },
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (state.error != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (state.error != null) {
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = component::retry, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.call_retry))
                        }
                    }
                }

                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(
                        state.entries,
                        // Message ids repeat across peers; the row key is
                        // the (peerId, messageId) pair.
                        key = { it.peerId.value to it.messageId },
                    ) { entry ->
                        val locked = entry.peerId.value in chatLock.lockedIds &&
                            !chatLock.sessionUnlocked
                        CallHistoryRow(
                            entry = entry,
                            locked = locked,
                            title = if (locked) {
                                stringResource(R.string.call_history_locked_peer)
                            } else {
                                component.visibleTitle(entry)
                                    .ifBlank { stringResource(R.string.call_unknown_peer) }
                            },
                            onOpenChat = { component.openChat(entry) },
                            onCallBack = { component.callBack(entry) },
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 84.dp))
                    }
                    if (state.error != null) {
                        item {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(
                                        R.string.call_history_failed,
                                        state.error.orEmpty(),
                                    ),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = component::loadMore,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.call_retry))
                                }
                            }
                        }
                    } else if (state.hasMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.loadingMore) {
                                    CircularProgressIndicator()
                                } else {
                                    OutlinedButton(
                                        onClick = component::loadMore,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(stringResource(R.string.call_history_load_more))
                                    }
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
private fun HistoryFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        border = BorderStroke(
            1.dp,
            if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    )
}

@Composable
private fun CallHistoryRow(
    entry: CallHistoryEntry,
    locked: Boolean,
    title: String,
    onOpenChat: () -> Unit,
    onCallBack: () -> Unit,
) {
    val dateText = remember(entry.date) {
        val date = Date(entry.date * 1000L)
        val day = DateFormat.getDateInstance(DateFormat.MEDIUM).format(date)
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(date)
        "$day, $time"
    }
    val status = callHistoryStatus(entry)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenChat)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PeerAvatar(title = title, size = 52.dp)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (!locked && entry.missed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    // A locked row shows no direction, status, date,
                    // duration or video detail: only that it is locked.
                    imageVector = when {
                        locked -> Icons.Outlined.Lock
                        entry.missed -> Icons.Outlined.CallMissed
                        entry.outgoing -> Icons.Outlined.CallMade
                        else -> Icons.Outlined.CallReceived
                    },
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (!locked && entry.missed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (locked) {
                        stringResource(R.string.call_history_locked_peer)
                    } else {
                        "$status · $dateText"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onCallBack) {
            Icon(
                imageVector = if (!locked && entry.video) {
                    Icons.Outlined.Videocam
                } else {
                    Icons.Outlined.Call
                },
                contentDescription = stringResource(
                    when {
                        locked -> R.string.call_history_locked_notice
                        entry.video -> R.string.call_history_call_back_video
                        else -> R.string.call_history_call_back
                    },
                ),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun callHistoryStatus(entry: CallHistoryEntry): String {
    val duration = entry.durationSeconds?.takeIf { it > 0 }
    return when {
        entry.missed -> stringResource(R.string.call_history_missed_label)
        entry.outgoing && entry.discardReason == "missed" ->
            stringResource(R.string.call_history_no_answer)

        entry.discardReason == "busy" -> stringResource(R.string.call_history_busy)
        duration != null -> stringResource(
            if (entry.outgoing) {
                R.string.call_history_outgoing_duration
            } else {
                R.string.call_history_incoming_duration
            },
            formatCallDuration(duration * 1000L),
        )

        entry.outgoing -> stringResource(R.string.call_history_outgoing)
        else -> stringResource(R.string.call_history_incoming)
    }
}
