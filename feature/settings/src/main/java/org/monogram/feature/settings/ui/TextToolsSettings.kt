package org.monogram.feature.settings.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.monogram.core.common.TextToolsProviderConfig
import org.monogram.core.common.TextToolsProviderSettings
import org.monogram.core.ui.AppearanceSettings
import org.monogram.core.ui.TextToolsSettings as TranslationPreferences
import org.monogram.core.ui.components.ItemPosition
import org.monogram.core.ui.components.LanguagePickerDialog
import org.monogram.core.ui.components.SectionHeader
import org.monogram.core.ui.components.SettingsCard
import org.monogram.core.ui.components.SettingsCardRow
import org.monogram.core.ui.components.appearanceGroupBorder
import org.monogram.core.ui.components.appearanceSwitchColors
import org.monogram.core.ui.components.languageDisplayName
import org.monogram.core.ui.theme.LocalAppearanceTokens
import org.monogram.core.ui.theme.appearanceElevation
import org.monogram.core.ui.theme.appearanceSelectorOutline
import org.monogram.feature.settings.R
import org.monogram.feature.settings.SettingsComponent
import java.net.URI

@Composable
internal fun TextToolsSettings(
    component: SettingsComponent,
    modifier: Modifier = Modifier,
) {
    val accountId = component.activeAccountUserId
    val appearance by AppearanceSettings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var saved by remember(accountId) { mutableStateOf(TextToolsProviderConfig()) }
    var loaded by remember(accountId) { mutableStateOf(false) }
    var saving by remember(accountId) { mutableStateOf(false) }
    var provider by rememberSaveable(accountId) { mutableStateOf(saved.provider) }
    var baseUrl by rememberSaveable(accountId) { mutableStateOf(saved.baseUrl) }
    var model by rememberSaveable(accountId) { mutableStateOf(saved.model) }
    var apiKey by remember(accountId) { mutableStateOf(saved.apiKey) }
    var apiKeyVisible by remember(accountId, provider) { mutableStateOf(false) }
    LaunchedEffect(accountId) {
        val loadedConfig = withContext(Dispatchers.IO) {
            TextToolsProviderSettings.load(accountId ?: 0)
        }
        saved = loadedConfig
        provider = loadedConfig.provider
        baseUrl = loadedConfig.baseUrl
        model = loadedConfig.model
        apiKey = loadedConfig.apiKey
        loaded = true
    }
    var saveError by remember(accountId) { mutableStateOf(false) }
    var savedNotice by remember(accountId) { mutableStateOf(false) }
    fun clearSaveFeedback() {
        saveError = false
        savedNotice = false
    }
    var manualTranslation by remember { mutableStateOf(TranslationPreferences.manualTranslation()) }
    var chatTranslation by remember { mutableStateOf(TranslationPreferences.chatTranslation()) }
    var excludedLanguages by remember { mutableStateOf(TranslationPreferences.excludedLanguages()) }
    var choosingExclusions by rememberSaveable { mutableStateOf(false) }
    fun savePreferences(manual: Boolean, chat: Boolean, excluded: Set<String>) {
        TranslationPreferences.setGlobal(manual, chat, excluded)
        manualTranslation = manual
        chatTranslation = chat
        excludedLanguages = excluded
    }

    val endpoint = baseUrl.trim()
    val uri = remember(endpoint) { runCatching { URI(endpoint) }.getOrNull() }
    val validUrl =
        endpoint.length <= 200 && endpoint.none { it.isWhitespace() || it.isISOControl() } &&
                uri?.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null && uri.query == null
    val custom = provider == "openai-compatible"
    val needsKey = custom || provider == "deepl" || provider == "yandex"
    val config = saved.copy(
        provider = provider,
        baseUrl = if (custom) endpoint else saved.baseUrl,
        model = if (custom) model.trim() else saved.model,
        apiKey = if (needsKey) apiKey.trim() else saved.apiKey,
    )
    val changed = config != saved
    val canSave = loaded && !saving && accountId != null && changed && when {
        custom -> validUrl && model.isNotBlank() && apiKey.isNotBlank()
        needsKey -> apiKey.isNotBlank()
        else -> true
    }

    SettingsPageList(innerPadding = PaddingValues(0.dp), modifier = modifier) {
        item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SectionHeader(stringResource(R.string.settings_text_tools_translation))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val tokens = LocalAppearanceTokens.current
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = tokens.largeCornerRadius,
                                topEnd = tokens.largeCornerRadius,
                                bottomStart = 4.dp,
                                bottomEnd = 4.dp,
                            ),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .appearanceGroupBorder(
                                    tokens,
                                    ItemPosition.TOP,
                                    cornerRadius = tokens.largeCornerRadius,
                                )
                                .appearanceElevation(
                                    tokens,
                                    RoundedCornerShape(tokens.largeCornerRadius),
                                    bottomEdge = false,
                                ),
                        ) {
                            SettingsCardRow(
                                icon = Icons.Outlined.Translate,
                                iconColor = MaterialTheme.colorScheme.primary,
                                title = stringResource(R.string.settings_text_tools_manual_enabled),
                                toggle = manualTranslation,
                                onToggle = { savePreferences(it, chatTranslation, excludedLanguages) },
                                trailingContent = { CheckedThumbSwitch(manualTranslation) },
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .appearanceGroupBorder(
                                    LocalAppearanceTokens.current,
                                    ItemPosition.MIDDLE,
                                    cornerRadius = 4.dp,
                                )
                                .appearanceElevation(
                                    LocalAppearanceTokens.current,
                                    RoundedCornerShape(4.dp),
                                    topEdge = false,
                                    bottomEdge = false,
                                ),
                        ) {
                            SettingsCardRow(
                                icon = Icons.Outlined.Subtitles,
                                iconColor = MaterialTheme.colorScheme.primary,
                                title = stringResource(R.string.settings_text_tools_chat_enabled),
                                toggle = chatTranslation,
                                onToggle = { savePreferences(manualTranslation, it, excludedLanguages) },
                                trailingContent = { CheckedThumbSwitch(chatTranslation) },
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 4.dp,
                                topEnd = 4.dp,
                                bottomStart = LocalAppearanceTokens.current.largeCornerRadius,
                                bottomEnd = LocalAppearanceTokens.current.largeCornerRadius,
                            ),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .appearanceGroupBorder(
                                    LocalAppearanceTokens.current,
                                    ItemPosition.BOTTOM,
                                    cornerRadius = LocalAppearanceTokens.current.largeCornerRadius,
                                )
                                .appearanceElevation(
                                    LocalAppearanceTokens.current,
                                    RoundedCornerShape(
                                        LocalAppearanceTokens.current.largeCornerRadius,
                                    ),
                                    topEdge = false,
                                ),
                        ) {
                            SettingsCardRow(
                                icon = Icons.Outlined.Language,
                                iconColor = MaterialTheme.colorScheme.primary,
                                title = stringResource(R.string.settings_text_tools_excluded),
                                subtitle = excludedLanguages.map { languageDisplayName(it) }.sorted()
                                    .joinToString().takeIf { it.isNotEmpty() },
                                onClick = { choosingExclusions = true },
                                trailingContent = {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                            )
                        }
                    }
                    SettingsCard {
                        SettingsCardRow(
                            icon = Icons.Outlined.TextFields,
                            iconColor = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_input_bar_ai_button),
                            subtitle = stringResource(R.string.settings_input_bar_ai_button_sub),
                            toggle = appearance.showAiWritingButton,
                            onToggle = AppearanceSettings::setShowAiWritingButton,
                            trailingContent = { CheckedThumbSwitch(appearance.showAiWritingButton) },
                        )
                    }
                    SectionHeader(stringResource(R.string.settings_text_tools_provider))
                    val colors = MaterialTheme.colorScheme
                    Surface(
                        shape = RoundedCornerShape(LocalAppearanceTokens.current.cardCornerRadius),
                        color = colors.surfaceContainerLow,
                        modifier = Modifier
                            .appearanceGroupBorder(
                                LocalAppearanceTokens.current,
                                ItemPosition.STANDALONE,
                            )
                            .appearanceElevation(
                                LocalAppearanceTokens.current,
                                RoundedCornerShape(LocalAppearanceTokens.current.cardCornerRadius),
                            ),
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .animateContentSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text(
                                stringResource(R.string.settings_text_tools_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            ProviderPicker(provider, enabled = loaded && !saving) { selected ->
                                // A key entered for another service must not be sent to the selected one.
                                if (selected == "deepl" || selected == "yandex" ||
                                    selected == "openai-compatible"
                                ) {
                                    apiKey = if (saved.provider == selected) saved.apiKey else ""
                                }
                                provider = selected
                                clearSaveFeedback()
                            }
                            AnimatedContent(
                                targetState = provider,
                                transitionSpec = { (fadeIn() togetherWith fadeOut()).using(null) },
                                label = "Provider form",
                            ) { selectedProvider ->
                                val showCustom = selectedProvider == "openai-compatible"
                                val showKey = showCustom || selectedProvider == "deepl" ||
                                    selectedProvider == "yandex"
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        stringResource(
                                            when (selectedProvider) {
                                                "google" -> R.string.settings_text_tools_google_hint
                                                "deepl" -> R.string.settings_text_tools_deepl_hint
                                                "yandex" -> R.string.settings_text_tools_yandex_hint
                                                "openai-compatible" -> R.string.settings_text_tools_hint
                                                else -> R.string.settings_text_tools_telegram_hint
                                            }
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                    if (showKey) {
                                        val fieldShape = MaterialTheme.shapes.medium
                                        val editable = provider == selectedProvider && loaded && !saving
                                        val showUrlError = loaded && baseUrl.isNotEmpty() && !validUrl
                                        if (showCustom) OutlinedTextField(
                                            value = baseUrl,
                                            onValueChange = {
                                                baseUrl = it
                                                clearSaveFeedback()
                                            },
                                            label = { Text(stringResource(R.string.settings_text_tools_base_url)) },
                                            isError = showUrlError,
                                            supportingText = if (showUrlError) {
                                                { Text(stringResource(R.string.settings_text_tools_invalid_url)) }
                                            } else null,
                                            shape = fieldShape,
                                            enabled = editable,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        if (showCustom) OutlinedTextField(
                                            value = model,
                                            onValueChange = {
                                                model = it
                                                clearSaveFeedback()
                                            },
                                            label = { Text(stringResource(R.string.settings_text_tools_model)) },
                                            shape = fieldShape,
                                            enabled = editable,
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        OutlinedTextField(
                                            value = apiKey,
                                            onValueChange = {
                                                apiKey = it
                                                clearSaveFeedback()
                                            },
                                            label = { Text(stringResource(R.string.settings_text_tools_api_key)) },
                                            visualTransformation = if (apiKeyVisible) VisualTransformation.None
                                            else PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { apiKeyVisible = !apiKeyVisible },
                                                    enabled = editable,
                                                ) {
                                                    Icon(
                                                        imageVector = if (apiKeyVisible) Icons.Outlined.VisibilityOff
                                                        else Icons.Outlined.Visibility,
                                                        contentDescription = stringResource(
                                                            if (apiKeyVisible) R.string.settings_text_tools_hide_api_key
                                                            else R.string.settings_text_tools_show_api_key
                                                        ),
                                                    )
                                                }
                                            },
                                            shape = fieldShape,
                                            enabled = editable,
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                            if (needsKey || changed) {
                                Button(
                                    onClick = {
                                        val id = accountId ?: return@Button
                                        saving = true
                                        clearSaveFeedback()
                                        scope.launch {
                                            try {
                                                withContext(Dispatchers.IO) {
                                                    TextToolsProviderSettings.save(id, config)
                                                }
                                                saved = config
                                                savedNotice = true
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (_: Exception) {
                                                saveError = true
                                            } finally {
                                                saving = false
                                            }
                                        }
                                    },
                                    enabled = canSave,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    shape = CircleShape,
                                    border = if (LocalAppearanceTokens.current.borderWidth > 0.dp) {
                                        BorderStroke(
                                            LocalAppearanceTokens.current.borderWidth,
                                            LocalAppearanceTokens.current.borderColor,
                                        )
                                    } else {
                                        null
                                    },
                                ) { Text(stringResource(R.string.settings_text_tools_save)) }
                            }
                            if (saveError || savedNotice) {
                                Text(
                                    stringResource(
                                        if (saveError) R.string.settings_text_tools_save_error
                                        else R.string.settings_text_tools_saved
                                    ),
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (saveError) colors.error else colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (choosingExclusions) {
        LanguagePickerDialog(
            title = stringResource(R.string.settings_text_tools_excluded),
            searchLabel = stringResource(R.string.settings_text_tools_search_language),
            emptyLabel = stringResource(R.string.settings_text_tools_no_languages),
            doneLabel = stringResource(R.string.settings_notifications_chat_done),
            selected = excludedLanguages,
            multiple = true,
            onSelect = { code ->
                val excluded =
                    if (code in excludedLanguages) excludedLanguages - code else excludedLanguages + code
                savePreferences(manualTranslation, chatTranslation, excluded)
            },
            onDismiss = { choosingExclusions = false },
        )
    }
}

@Composable
private fun CheckedThumbSwitch(checked: Boolean) {
    Switch(
        colors = appearanceSwitchColors(),
        checked = checked,
        onCheckedChange = null,
        thumbContent = if (checked) {
            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
        } else null,
    )
}

@Composable
private fun ProviderPicker(provider: String, enabled: Boolean, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val options = listOf(
        "telegram" to R.string.settings_text_tools_telegram,
        "google" to R.string.settings_text_tools_google,
        "deepl" to R.string.settings_text_tools_deepl,
        "yandex" to R.string.settings_text_tools_yandex,
        "openai-compatible" to R.string.settings_text_tools_openai,
    )
    Column(
        Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, (value, label) ->
            val selected = provider == value
            val tokens = LocalAppearanceTokens.current
            val shape = RoundedCornerShape(
                topStart = if (index == 0) tokens.largeCornerRadius else 4.dp,
                topEnd = if (index == 0) tokens.largeCornerRadius else 4.dp,
                bottomStart = if (index == options.lastIndex) tokens.largeCornerRadius else 4.dp,
                bottomEnd = if (index == options.lastIndex) tokens.largeCornerRadius else 4.dp,
            )
            val containerColor by animateColorAsState(
                if (selected) {
                    tokens.selectedContainer(colors.surfaceContainerHigh)
                } else {
                    colors.surfaceContainerHigh
                },
                label = "Provider row color",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(containerColor)
                    .appearanceSelectorOutline(
                        tokens,
                        selected,
                        cornerRadius = if (index == 0) tokens.largeCornerRadius else 4.dp,
                        outlineUnselected = false,
                        topCornerRadius = if (index == 0) tokens.largeCornerRadius else 4.dp,
                        bottomCornerRadius = if (index == options.lastIndex) {
                            tokens.largeCornerRadius
                        } else {
                            4.dp
                        },
                    )
                    .selectable(selected, enabled = enabled, role = Role.RadioButton) {
                        onSelect(value)
                    }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else null,
                    color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                )
                if (selected) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = null,
                        tint = LocalAppearanceTokens.current.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
