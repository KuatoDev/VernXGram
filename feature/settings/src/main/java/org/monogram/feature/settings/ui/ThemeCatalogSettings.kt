package org.monogram.feature.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.monogram.core.common.AccountLocalSettings
import org.monogram.core.models.TelegramTheme
import org.monogram.core.ui.AccentPreset
import org.monogram.core.ui.AppearanceSettings
import org.monogram.core.ui.ThemePreference
import org.monogram.core.ui.components.AppAlertDialog
import org.monogram.core.ui.components.ItemPosition
import org.monogram.core.ui.components.SectionHeader
import org.monogram.core.ui.components.SettingsCard
import org.monogram.core.ui.components.SettingsCardRow
import org.monogram.feature.settings.AccountStore
import org.monogram.feature.settings.R
import org.monogram.feature.settings.SettingsComponent

private val EditorAccents = listOf(
    0xFF2AABEE.toInt(), 0xFF8774E1.toInt(), 0xFF0F9D58.toInt(), 0xFFF2994A.toInt(),
    0xFFEB5757.toInt(), 0xFF56CCF2.toInt(), 0xFFBB6BD9.toInt(), 0xFF27AE60.toInt(),
    0xFFF2C94C.toInt(), 0xFF333333.toInt(),
)

private val PresetAccents = listOf(
    AccentPreset.Monogram to 0xFF006A8C.toInt(),
    AccentPreset.Sakura to 0xFF984061.toInt(),
    AccentPreset.Ocean to 0xFF006780.toInt(),
    AccentPreset.Forest to 0xFF356A3D.toInt(),
    AccentPreset.Sunset to 0xFF9A4526.toInt(),
    AccentPreset.Violet to 0xFF6750A4.toInt(),
    AccentPreset.Amber to 0xFF785900.toInt(),
    AccentPreset.Rose to 0xFF8C4A62.toInt(),
    AccentPreset.Slate to 0xFF515E7D.toInt(),
    AccentPreset.Teal to 0xFF006A65.toInt(),
)

/** The local theme engine only has accent presets; pick the nearest one. */
private fun nearestAccentPreset(accent: Int): AccentPreset {
    fun channel(color: Int, shift: Int) = (color shr shift) and 0xFF
    return PresetAccents.minBy { (_, preset) ->
        listOf(16, 8, 0).sumOf { shift ->
            val diff = channel(accent, shift) - channel(preset, shift)
            diff * diff
        }
    }.first
}

@Composable
internal fun ThemeCatalogSettings(
    component: SettingsComponent,
    innerPadding: PaddingValues,
) {
    val state by component.account.collectAsStateWithLifecycle()
    var editorOpen by remember { mutableStateOf(false) }
    // Bookmark state is the device-local mirror of server-confirmed saves;
    // the server catalog itself carries no saved flag.
    val local by AccountLocalSettings.state.collectAsStateWithLifecycle()
    val savedIds = local.savedThemeIds
    LaunchedEffect(component) {
        component.onAccount(AccountStore.Intent.RefreshThemes)
    }
    // Local theme changes only after the server confirmed (Outcome.Ok).
    LaunchedEffect(state.appliedThemeDark, state.appliedThemeAccent) {
        val dark = state.appliedThemeDark ?: return@LaunchedEffect
        AppearanceSettings.setTheme(
            if (dark) ThemePreference.Dark else ThemePreference.Light,
        )
        state.appliedThemeAccent?.let {
            AppearanceSettings.setAccentPreset(nearestAccentPreset(it))
        }
        component.onAccount(AccountStore.Intent.ConsumeAppliedTheme)
    }
    SettingsPageList(innerPadding) {
        if (state.loading) {
            item(key = "themes-loading") {
                Box(
                    Modifier.fillMaxWidth().padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            }
        }
        state.message?.let { message ->
            item(key = "themes-message") {
                Text(
                    accountMessageText(message),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        state.error?.let { error ->
            item(key = "themes-error") {
                Text(
                    error,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        item(key = "themes-editor") {
            SettingsCard(position = ItemPosition.STANDALONE) {
                SettingsCardRow(
                    icon = Icons.Outlined.Add,
                    iconColor = MaterialTheme.colorScheme.primary,
                    title = stringResource(R.string.settings_theme_editor),
                    subtitle = stringResource(R.string.settings_theme_editor_sub),
                    onClick = { editorOpen = true },
                )
            }
        }
        item(key = "themes-import") {
            SettingsCard(position = ItemPosition.STANDALONE) {
                SettingsCardRow(
                    icon = Icons.Outlined.FileUpload,
                    iconColor = MaterialTheme.colorScheme.error,
                    title = stringResource(R.string.settings_theme_import),
                    subtitle = stringResource(R.string.settings_theme_import_failed),
                    enabled = false,
                    onClick = {},
                )
            }
        }
        item(key = "themes-section") {
            SectionHeader(stringResource(R.string.settings_theme_catalog))
            Text(
                stringResource(R.string.settings_theme_saved_local_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Text(
                stringResource(R.string.settings_theme_accent_limit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (state.themes.isEmpty() && !state.loading) {
            item(key = "themes-empty") {
                Text(
                    stringResource(R.string.settings_theme_catalog_empty),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(state.themes, key = { it.id }) { theme ->
            ThemeRow(
                theme = theme,
                saved = theme.id in savedIds,
                onInstall = {
                    component.onAccount(AccountStore.Intent.InstallTheme(theme))
                },
                onSave = {
                    // No optimistic flip: the bookmark changes only after
                    // the server confirms (store flips the local mirror on
                    // Outcome.Ok; a failure leaves it untouched).
                    val unsave = theme.id in savedIds
                    component.onAccount(AccountStore.Intent.SaveTheme(theme, unsave))
                },
            )
        }
    }
    if (editorOpen) {
        ThemeEditorDialog(
            onDismiss = { editorOpen = false },
            onCreate = { title, accent, dark ->
                val slug = title.lowercase()
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .ifBlank { "theme" } + "_" +
                    (System.currentTimeMillis() % 100000).toString()
                component.onAccount(
                    AccountStore.Intent.CreateTheme(title, slug, accent, dark),
                )
                editorOpen = false
            },
        )
    }
}

@Composable
private fun ThemeRow(
    theme: TelegramTheme,
    saved: Boolean,
    onInstall: () -> Unit,
    onSave: () -> Unit,
) {
    val accent = theme.accentColor?.let { Color(it or (0xFF shl 24)) }
        ?: MaterialTheme.colorScheme.primary
    SettingsCard(position = ItemPosition.STANDALONE) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onInstall)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    theme.emoticon ?: theme.title.take(1).uppercase(),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                Text(theme.title, style = MaterialTheme.typography.bodyLarge)
                val installs = theme.installsCount
                Text(
                    when {
                        theme.isDefault -> stringResource(R.string.settings_theme_default)
                        installs != null ->
                            stringResource(R.string.settings_theme_installs, installs)
                        else -> theme.slug
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                if (theme.dark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(8.dp))
            Icon(
                if (saved) Icons.Filled.Bookmark else Icons.Outlined.Bookmark,
                contentDescription = stringResource(
                    if (saved) {
                        R.string.settings_theme_unsave
                    } else {
                        R.string.settings_theme_save
                    },
                ),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onSave)
                    .padding(8.dp),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ThemeEditorDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Int, Boolean) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var accent by remember { mutableIntStateOf(EditorAccents.first()) }
    var dark by remember { mutableStateOf(false) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_theme_editor)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.settings_theme_editor_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.settings_accent),
                    style = MaterialTheme.typography.labelLarge,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(EditorAccents) { color ->
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(color))
                                .clickable { accent = color },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (accent == color) {
                                Icon(
                                    Icons.Outlined.Palette,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settings_theme_editor_dark),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = dark,
                        onCheckedChange = { dark = it },
                        colors = settingsSwitchColors(),
                    )
                }
            }
        },
        confirmButton = {
            SettingsSecondaryButton(
                onClick = { onCreate(title.trim(), accent, dark) },
                enabled = title.isNotBlank(),
            ) {
                Text(stringResource(R.string.settings_theme_editor_create))
            }
        },
        dismissButton = {
            SettingsSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}
