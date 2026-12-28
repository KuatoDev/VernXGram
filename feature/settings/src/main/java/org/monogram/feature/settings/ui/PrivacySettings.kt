package org.monogram.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.monogram.core.ui.components.SectionHeader
import org.monogram.feature.settings.PrivacySettingsStore
import org.monogram.feature.settings.R
import org.monogram.feature.settings.SettingsComponent

internal fun LazyListScope.privacySettingsItems(component: SettingsComponent) {
    item(key = "privacy-settings-body") {
        PrivacySettingsBody(component)
    }
}

@Composable
private fun PrivacySettingsBody(component: SettingsComponent) {
    val state by component.privacySettings.collectAsStateWithLifecycle()
    LaunchedEffect(component) {
        component.onPrivacySettings(PrivacySettingsStore.Intent.Refresh)
    }
    Column {
        SectionHeader(stringResource(R.string.settings_privacy_default_reaction))
        Text(
            text = stringResource(R.string.settings_privacy_default_reaction_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (state.standardReactions.isEmpty() && (state.defaultReaction?.documentId ?: 0L) == 0L) {
            if (state.loading) {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp))
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.defaultReaction?.takeIf { it.documentId != 0L }?.let { custom ->
                    item(key = "custom-default-reaction") {
                        FilterChip(
                            selected = true,
                            onClick = {},
                            enabled = !state.savingReaction,
                            label = {
                                Text(
                                    custom.emoticon.ifBlank {
                                        stringResource(
                                            R.string.settings_privacy_default_reaction_custom,
                                        )
                                    },
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
                items(state.standardReactions, key = { it }) { emoticon ->
                    FilterChip(
                        selected = state.defaultReaction?.documentId == 0L &&
                            state.defaultReaction?.emoticon == emoticon,
                        onClick = {
                            component.onPrivacySettings(
                                PrivacySettingsStore.Intent.SetDefaultReaction(emoticon),
                            )
                        },
                        enabled = !state.savingReaction,
                        label = { Text(emoticon) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }
        if (state.savingReaction) {
            CircularProgressIndicator(modifier = Modifier.padding(horizontal = 16.dp))
        }

        SectionHeader(stringResource(R.string.settings_privacy_blocked_users))
        when {
            state.loading && !state.blockedLoaded -> {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp))
            }

            state.blockedLoaded && state.blocked.isEmpty() -> {
                Text(
                    text = stringResource(R.string.settings_privacy_blocked_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            else -> {
                state.blocked.forEach { peer ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = peer.title,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            peer.username?.takeIf { it.isNotBlank() }?.let { username ->
                                Text(
                                    text = "@$username",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (peer.canUnblock) {
                            OutlinedButton(
                                onClick = {
                                    component.onPrivacySettings(
                                        PrivacySettingsStore.Intent.Unblock(peer.id),
                                    )
                                },
                                enabled = state.unblockingId == null,
                            ) {
                                Text(stringResource(R.string.settings_privacy_unblock))
                            }
                        }
                    }
                }
                if (state.blockedNextOffset != null) {
                    Button(
                        onClick = {
                            component.onPrivacySettings(
                                PrivacySettingsStore.Intent.LoadMoreBlocked,
                            )
                        },
                        enabled = !state.loadingMore,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(R.string.settings_privacy_blocked_load_more))
                    }
                }
                if (state.loadingMore || state.unblockingId != null) {
                    CircularProgressIndicator(modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }
        state.error?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            OutlinedButton(
                onClick = {
                    component.onPrivacySettings(PrivacySettingsStore.Intent.Refresh)
                },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(stringResource(R.string.settings_privacy_retry))
            }
        }
    }
}
