package id.vern.zetagram.feature.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import id.vern.zetagram.core.common.DebugLog
import id.vern.zetagram.core.common.DebugStats
import id.vern.zetagram.core.ui.components.AppTopBarScrollLayout
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SearchField
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.navSettingsTitleKey
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.feature.settings.ResolvedSettingsSearchEntry
import id.vern.zetagram.feature.settings.SettingsComponent
import id.vern.zetagram.feature.settings.SettingsPage
import id.vern.zetagram.feature.settings.filterSettingsSearch
import id.vern.zetagram.feature.settings.settingsSearchIndex

@Composable
internal fun SettingsSearch(
    component: SettingsComponent,
    innerPadding: PaddingValues,
    isPremium: Boolean? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val entries = remember(component.debugNotifications, isPremium) {
        settingsSearchIndex(
            debugNotifications = component.debugNotifications,
            logsEnabled = DebugLog.enabled,
            debugStatsEnabled = DebugStats.enabled,
            isPremium = isPremium,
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
    AppTopBarScrollLayout(
        modifier = Modifier
            .fillMaxSize()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 720.dp),
        header = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = innerPadding.calculateTopPadding()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    SearchField(
                        query = query,
                        onQueryChanged = { query = it },
                        placeholder = stringResource(R.string.settings_search_hint),
                        closeLabel = stringResource(R.string.settings_logs_search_clear),
                        focusRequester = focusRequester,
                        autoFocus = true,
                    )
                }
            }
        },
    ) { headerHeight ->
        Box(modifier = Modifier.fillMaxSize()) {
        if (query.isBlank()) {
            Text(
                text = stringResource(R.string.settings_search_hint_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = headerHeight).padding(horizontal = 20.dp, vertical = 16.dp),
            )
        } else if (results.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_search_no_results, query.trim()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = headerHeight).padding(horizontal = 20.dp, vertical = 16.dp),
            )
        } else {
            val listState = rememberLazyListState()
            LazyColumn(
                modifier = Modifier.fillMaxSize().verticalFadingEdges(listState, topInset = headerHeight),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = headerHeight + 8.dp,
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
                        modifier = listItemMotion(animateAppearance = false, index = index),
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
                        sharedKey = navSettingsTitleKey(
                            settingsPageKey(result.entry.page),
                        ),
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
}
