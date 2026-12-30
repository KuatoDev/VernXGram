package id.vern.zetagram.feature.folders.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.FolderTags
import id.vern.zetagram.core.models.SuggestedFolder
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.FolderTagPalette
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsCard
import id.vern.zetagram.core.ui.components.SettingsGroupGap
import id.vern.zetagram.core.ui.components.toUiMessage
import id.vern.zetagram.feature.folders.R

@Composable
internal fun FolderTagsAndSuggestedSection(
    folders: List<Folder>,
    loadTags: suspend () -> Outcome<FolderTags>,
    setTagsEnabled: suspend (Boolean) -> Outcome<Unit>,
    setFolderColor: suspend (Int, Int?) -> Outcome<Unit>,
    loadSuggested: suspend () -> Outcome<List<SuggestedFolder>>,
    addSuggested: suspend (String) -> Outcome<Unit>,
    onFoldersChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tags by remember { mutableStateOf<FolderTags?>(null) }
    var suggested by remember { mutableStateOf<List<SuggestedFolder>>(emptyList()) }
    var error by remember { mutableStateOf<TelegramError?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            when (val result = loadTags()) {
                is Outcome.Ok -> tags = result.value
                is Outcome.Err -> error = result.telegramError
            }
            when (val result = loadSuggested()) {
                is Outcome.Ok -> suggested = result.value
                is Outcome.Err -> error = result.telegramError
            }
        }
    }

    LaunchedEffect(Unit) { reload() }
    // Folder tags are a Premium feature: hidden only for a known free
    // account; unknown status and an already-enabled value stay visible.
    // Suggested folders below are not Premium and always stay.
    val download by DownloadSettings.state.collectAsStateWithLifecycle()
    val showTags = showFolderTags(download.premium, tags?.tagsEnabled == true)

    Column {
        if (showTags) {
        SectionHeader(text = stringResource(R.string.folders_tags_heading))
        SettingsCard(position = ItemPosition.STANDALONE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.folders_tags_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = tags?.tagsEnabled == true,
                    enabled = tags != null && !busy,
                    onCheckedChange = { enabled ->
                        busy = true
                        error = null
                        scope.launch {
                            when (val result = setTagsEnabled(enabled)) {
                                is Outcome.Ok -> {
                                    onFoldersChanged()
                                    reload()
                                }
                                is Outcome.Err -> error = result.telegramError
                            }
                            busy = false
                        }
                    },
                )
            }
        }
        if (tags?.tagsEnabled == true) {
            folders.filter { it.id > 1 }.forEach { folder ->
                Spacer(Modifier.height(SettingsGroupGap))
                SettingsCard(position = ItemPosition.STANDALONE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = folder.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        FolderTagPalette.colors.forEachIndexed { index, color ->
                            val selected = tags?.colors?.get(folder.id) == index
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .padding(2.dp)
                                    .background(color, CircleShape)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                2.dp,
                                                MaterialTheme.colorScheme.onSurface,
                                                CircleShape,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable(enabled = !busy) {
                                        busy = true
                                        error = null
                                        scope.launch {
                                            when (
                                                val result = setFolderColor(
                                                    folder.id,
                                                    if (selected) null else index,
                                                )
                                            ) {
                                                is Outcome.Ok -> {
                                                    onFoldersChanged()
                                                    reload()
                                                }
                                                is Outcome.Err -> error = result.telegramError
                                            }
                                            busy = false
                                        }
                                    },
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                }
            }
        }
        }
        if (suggested.isNotEmpty()) {
            SectionHeader(text = stringResource(R.string.folders_suggested_heading))
            suggested.forEachIndexed { index, item ->
                if (index > 0) {
                    Spacer(Modifier.height(SettingsGroupGap))
                }
                SettingsCard(position = ItemPosition.STANDALONE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primary
                                        .copy(alpha = 0.16f),
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (item.description.isNotBlank()) {
                                Text(
                                    text = item.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                busy = true
                                error = null
                                scope.launch {
                                    when (val result = addSuggested(item.title)) {
                                        is Outcome.Ok -> {
                                            onFoldersChanged()
                                            reload()
                                        }
                                        is Outcome.Err -> error = result.telegramError
                                    }
                                    busy = false
                                }
                            },
                        ) {
                            Text(stringResource(R.string.folders_suggested_add))
                        }
                    }
                }
            }
        }
        error?.let { failure ->
            Text(
                text = failure.toUiMessage(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

/** Folder tags hide only for a known free account; unknown never hides. */
internal fun showFolderTags(premium: Boolean?, tagsEnabled: Boolean): Boolean =
    premium != false || tagsEnabled
