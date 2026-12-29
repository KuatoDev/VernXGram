package id.vern.xgram.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.util.Locale

fun languageDisplayName(code: String, locale: Locale = Locale.getDefault()): String =
    Locale.forLanguageTag(code).getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }

@Composable
fun LanguagePickerDialog(
    title: String,
    searchLabel: String,
    emptyLabel: String,
    doneLabel: String,
    selected: Set<String>,
    multiple: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { LanguagePickerContent(searchLabel, emptyLabel, selected, multiple, onSelect) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(doneLabel) } },
    )
}

@Composable
fun LanguagePickerSheet(
    title: String,
    searchLabel: String,
    emptyLabel: String,
    doneLabel: String,
    clearSearchLabel: String,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AppModalSheet(onDismissRequest = onDismiss) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    FilledTonalIconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = doneLabel)
                    }
                }
                LanguagePickerContent(
                    searchLabel, emptyLabel, setOf(selected), multiple = false, onSelect = onSelect,
                    clearSearchLabel = clearSearchLabel,
                )
            }
        }
    }
}

@Composable
private fun LanguagePickerContent(
    searchLabel: String,
    emptyLabel: String,
    selected: Set<String>,
    multiple: Boolean,
    onSelect: (String) -> Unit,
    clearSearchLabel: String? = null,
) {
    var search by rememberSaveable { mutableStateOf("") }
    val locale = Locale.getDefault()
    // Keep the ordering stable while toggling multiple rows.
    val initiallySelected = remember { selected }
    val languages = remember(locale, initiallySelected) {
        Locale.getISOLanguages().asSequence()
            // Android includes "und", which parses as the root locale, not a selectable language.
            .filter { languageDisplayName(it, locale).isNotBlank() }
            .sortedWith(compareBy<String> { it !in initiallySelected }.thenBy {
                languageDisplayName(
                    it,
                    locale
                )
            })
            .toList()
    }
    val filtered = remember(languages, locale, search) {
        val query = search.trim()
        languages.filter {
            val nativeLocale = Locale.forLanguageTag(it)
            languageDisplayName(it, locale).contains(query, ignoreCase = true) ||
                    nativeLocale.getDisplayName(nativeLocale).contains(query, ignoreCase = true) ||
                    it.contains(query, ignoreCase = true)
        }
    }
    val inSheet = clearSearchLabel != null
    val inset = if (inSheet) Modifier.padding(horizontal = 12.dp) else Modifier
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (clearSearchLabel != null) {
            SearchField(
                query = search,
                onQueryChanged = { search = it },
                placeholder = searchLabel,
                closeLabel = clearSearchLabel,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        } else {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                singleLine = true,
                label = { Text(searchLabel) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (filtered.isEmpty()) {
            Text(emptyLabel, modifier = inset.padding(vertical = 12.dp))
        } else if (!multiple) {
            var expanded by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().then(inset)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { expanded = true }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        selected.firstOrNull()
                            ?.let { languageDisplayName(it, locale) }
                            .orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                SettingsDropdownMenu(
                    expanded = expanded,
                    onDismiss = { expanded = false },
                    options = filtered.map { code ->
                        SettingsDropdownOption(code, languageDisplayName(code, locale))
                    },
                    selected = selected.firstOrNull().orEmpty(),
                    onSelect = onSelect,
                )
            }
        } else {
            val listState = rememberLazyListState()
            LazyColumn(
                Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 360.dp)
                    .then(inset).verticalFadingEdges(listState),
                state = listState,
            ) {
                items(filtered, key = { code -> code }) { code ->
                    val checked = code in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (checked) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    Color.Transparent
                                },
                            )
                            .selectable(
                                selected = checked,
                                role = Role.Checkbox,
                                onClick = { onSelect(code) },
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Text(languageDisplayName(code, locale))
                    }
                }
            }
        }
    }
}
