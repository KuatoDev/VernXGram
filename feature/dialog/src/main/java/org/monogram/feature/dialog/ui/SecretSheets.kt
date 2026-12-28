package org.monogram.feature.dialog.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.monogram.core.ui.components.AppModalSheet
import org.monogram.feature.dialog.R

/** Auto-delete periods offered by the selector, in seconds; 0 is off. */
internal val AUTO_DELETE_PERIODS = listOf(0, 86_400, 604_800, 2_592_000)

/** Self-destruct media timers in seconds; [Int.MAX_VALUE] is view-once. */
internal val MEDIA_TTL_OPTIONS = listOf(Int.MAX_VALUE, 5, 10, 30, 60)

@Composable
private fun SecretChoiceRow(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
        )
    }
}

@Composable
private fun SecretSheetShell(
    title: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    AppModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth()) {
            CreationSheetHeader(title = title, onDismiss = onDismiss)
            if (busy) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            } else {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 16.dp),
                ) {
                    content()
                }
            }
        }
    }
}

/** Units offered for a custom auto-delete period, in seconds. */
internal val AUTO_DELETE_CUSTOM_UNITS = listOf(3_600, 86_400, 604_800)

/** Custom period from the sheet input; null when the amount is not usable. */
internal fun customAutoDeletePeriod(amountText: String, unitSeconds: Int): Int? {
    val amount = amountText.trim().toLongOrNull() ?: return null
    if (amount <= 0 || unitSeconds !in AUTO_DELETE_CUSTOM_UNITS) return null
    val period = amount * unitSeconds
    return if (period in 1..Int.MAX_VALUE.toLong()) period.toInt() else null
}

/** Largest amount for [unitSeconds] whose period still fits the wire int. */
internal fun customAutoDeleteMaxAmount(unitSeconds: Int): Int =
    if (unitSeconds in AUTO_DELETE_CUSTOM_UNITS) Int.MAX_VALUE / unitSeconds else 0

/** True when the amount is a positive number but its period overflows. */
internal fun customAutoDeleteOverflows(amountText: String, unitSeconds: Int): Boolean {
    val amount = amountText.trim().toLongOrNull() ?: return false
    return amount > 0 && unitSeconds in AUTO_DELETE_CUSTOM_UNITS &&
        amount > customAutoDeleteMaxAmount(unitSeconds)
}

/** Largest exact unit for a custom period label: (string res, amount). */
internal fun autoDeletePeriodLabel(periodSeconds: Int): Pair<Int, Int> = when {
    periodSeconds % 604_800 == 0 && periodSeconds >= 604_800 ->
        R.string.dialog_auto_delete_custom_weeks to periodSeconds / 604_800
    periodSeconds % 86_400 == 0 && periodSeconds >= 86_400 ->
        R.string.dialog_auto_delete_custom_days to periodSeconds / 86_400
    periodSeconds % 3_600 == 0 && periodSeconds >= 3_600 ->
        R.string.dialog_auto_delete_custom_hours to periodSeconds / 3_600
    periodSeconds % 60 == 0 && periodSeconds >= 60 ->
        R.string.dialog_auto_delete_custom_minutes to periodSeconds / 60
    else -> R.string.dialog_auto_delete_custom_seconds to periodSeconds
}

/**
 * Auto-delete timer selector. [periodSeconds] is the server value (null
 * while loading); a load failure shows the named error with retry instead
 * of an endless spinner, and a set in flight keeps the sheet open with
 * visible progress until it succeeds or fails by name. A custom server
 * period outside the offered choices is shown as its own selected row so
 * it is never silently replaced, and a custom period can be created here.
 */
@Composable
internal fun AutoDeleteSheet(
    periodSeconds: Int?,
    busy: Boolean,
    error: String?,
    failedPeriodSeconds: Int? = null,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    var customOpen by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("") }
    var unitSeconds by remember { mutableStateOf(86_400) }
    SecretSheetShell(
        title = stringResource(R.string.dialog_auto_delete),
        busy = false,
        onDismiss = onDismiss,
    ) {
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (periodSeconds == null && !busy && error != null) {
            Text(
                text = stringResource(R.string.dialog_auto_delete_load_failed, error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            Button(
                onClick = onRetry,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.dialog_retry_load))
            }
            return@SecretSheetShell
        }
        if (periodSeconds == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            }
            return@SecretSheetShell
        }
        if (error != null) {
            Text(
                text = stringResource(R.string.dialog_auto_delete_set_failed, error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            if (failedPeriodSeconds != null) {
                Button(
                    onClick = { onSelect(failedPeriodSeconds) },
                    enabled = !busy,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.dialog_retry_load))
                }
            }
        }
        val labels = mapOf(
            0 to stringResource(R.string.dialog_auto_delete_off),
            86_400 to stringResource(R.string.dialog_auto_delete_1_day),
            604_800 to stringResource(R.string.dialog_auto_delete_1_week),
            2_592_000 to stringResource(R.string.dialog_auto_delete_1_month),
        )
        AUTO_DELETE_PERIODS.forEach { period ->
            SecretChoiceRow(
                label = labels.getValue(period),
                selected = periodSeconds == period,
                enabled = true,
                onClick = { onSelect(period) },
            )
        }
        if (periodSeconds !in AUTO_DELETE_PERIODS) {
            val (labelRes, amount) = autoDeletePeriodLabel(periodSeconds)
            SecretChoiceRow(
                label = stringResource(labelRes, amount),
                selected = true,
                enabled = false,
                onClick = {},
            )
        }
        SecretChoiceRow(
            label = stringResource(R.string.dialog_auto_delete_custom),
            selected = customOpen,
            enabled = true,
            onClick = { customOpen = !customOpen },
        )
        if (customOpen) {
            Column(
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit).take(6) },
                    label = { Text(stringResource(R.string.dialog_auto_delete_custom_amount)) },
                    singleLine = true,
                    enabled = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AUTO_DELETE_CUSTOM_UNITS.forEach { unit ->
                        FilterChip(
                            selected = unitSeconds == unit,
                            onClick = { unitSeconds = unit },
                            enabled = true,
                            label = {
                                Text(
                                    stringResource(
                                        when (unit) {
                                            3_600 -> R.string.dialog_auto_delete_unit_hours
                                            604_800 -> R.string.dialog_auto_delete_unit_weeks
                                            else -> R.string.dialog_auto_delete_unit_days
                                        },
                                    ),
                                )
                            },
                        )
                    }
                }
                val customPeriod = customAutoDeletePeriod(amountText, unitSeconds)
                if (customAutoDeleteOverflows(amountText, unitSeconds)) {
                    Text(
                        text = stringResource(
                            R.string.dialog_auto_delete_custom_overflow,
                            customAutoDeleteMaxAmount(unitSeconds),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = { customPeriod?.let(onSelect) },
                    enabled = customPeriod != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.dialog_auto_delete_custom_set))
                }
            }
        }
        Text(
            text = stringResource(R.string.dialog_auto_delete_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}

/** View-once / self-destruct timer selector for a single photo or video. */
@Composable
internal fun MediaTtlSheet(
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    SecretSheetShell(
        title = stringResource(R.string.dialog_media_ttl),
        busy = false,
        onDismiss = onDismiss,
    ) {
        MEDIA_TTL_OPTIONS.forEach { ttl ->
            SecretChoiceRow(
                label = if (ttl == Int.MAX_VALUE) {
                    stringResource(R.string.dialog_media_view_once)
                } else {
                    stringResource(R.string.dialog_media_ttl_seconds, ttl)
                },
                selected = false,
                enabled = true,
                onClick = { onSelect(ttl) },
            )
        }
        Text(
            text = stringResource(R.string.dialog_media_ttl_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}
