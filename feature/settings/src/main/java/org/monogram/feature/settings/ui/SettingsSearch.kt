package org.monogram.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.monogram.core.common.DebugLog
import org.monogram.core.common.DebugStats
import org.monogram.core.ui.components.ItemPosition
import org.monogram.core.ui.components.SearchField
import org.monogram.core.ui.components.SettingsTile
import org.monogram.feature.settings.R
import org.monogram.feature.settings.ResolvedSettingsSearchEntry
import org.monogram.feature.settings.SettingsComponent
import org.monogram.feature.settings.SettingsPage
import org.monogram.feature.settings.filterSettingsSearch
import org.monogram.feature.settings.settingsSearchIndex

@Composable
internal fun SettingsSearch(
    component: SettingsComponent,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val entries = remember(component.updatesEnabled, component.debugNotifications) {
        settingsSearchIndex(
            updatesEnabled = component.updatesEnabled,
            debugNotifications = component.debugNotifications,
            logsEnabled = DebugLog.enabled,
            debugStatsEnabled = DebugStats.enabled,
        )
    }
    val resolved = entries.map { entry ->
        ResolvedSettingsSearchEntry(
            entry = entry,
            title = stringResource(entry.titleRes),
            subtitle = entry.subtitleRes?.let { stringResource(it) },
            path = entry.pathRes.map { stringResource(it) },
        )
    }
    val results = remember(resolved, query) { filterSettingsSearch(resolved, query) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    Column(
        modifier = modifier
            .fillMaxSize()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 720.dp),
    ) {
        SearchField(
            query = query,
            onQueryChanged = { query = it },
            placeholder = stringResource(R.string.settings_search_hint),
            closeLabel = stringResource(R.string.settings_logs_search_clear),
            focusRequester = focusRequester,
        )
        if (query.isBlank()) {
            Text(
                text = stringResource(R.string.settings_search_hint_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        } else if (results.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_search_no_results, query.trim()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 8.dp,
                    end = 16.dp,
                    bottom = WindowInsets.navigationBars.asPaddingValues()
                        .calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                itemsIndexed(
                    results,
                    key = { _, result ->
                        "${result.entry.page}:${result.entry.titleRes}:" +
                            result.path.joinToString("/")
                    },
                ) { index, result ->
                    SettingsTile(
                        icon = Icons.Outlined.Search,
                        title = result.title,
                        subtitle = (result.path + result.title).joinToString(" → "),
                        iconColor = MaterialTheme.colorScheme.primary,
                        position = when {
                            results.size == 1 -> ItemPosition.STANDALONE
                            index == 0 -> ItemPosition.TOP
                            index == results.lastIndex -> ItemPosition.BOTTOM
                            else -> ItemPosition.MIDDLE
                        },
                        onClick = {
                            if (result.entry.page == SettingsPage.Home) {
                                component.popPage()
                            } else {
                                component.openPage(result.entry.page)
                            }
                        },
                        trailingContent = {
                            Icon(
                                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }
        }
    }
}
