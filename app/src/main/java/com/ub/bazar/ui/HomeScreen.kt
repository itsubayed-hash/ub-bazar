package com.ub.bazar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ub.bazar.R
import com.ub.bazar.domain.Money
import com.ub.bazar.domain.toBanglaDigits
import com.ub.bazar.domain.toBn
import com.ub.bazar.ui.theme.SuccessGreen
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    ui: MainUi,
    onStartShopping: () -> Unit,
    onAddItem: () -> Unit,
    onSetBudget: (Long) -> Unit,
    onSettings: () -> Unit,
    onCatalog: () -> Unit,
    onQuickAdd: (com.ub.bazar.data.FavoriteEntity) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    onQuickReminder: () -> Unit
) {
    var showBudgetDialog by remember { mutableStateOf(false) }
    val totals = ui.totals

    val hour = remember { LocalTime.now().hour }
    val greeting = stringResource(
        when (hour) {
            in 5..11 -> R.string.greeting_morning
            in 12..15 -> R.string.greeting_noon
            in 16..19 -> R.string.greeting_evening
            else -> R.string.greeting_night
        }
    )
    val dateText = remember {
        LocalDate.now()
            .format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("bn-BD")))
            .toBanglaDigits()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(greeting, style = MaterialTheme.typography.headlineMedium)
                    Text(dateText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.IconButton(onClick = onSettings, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title), modifier = Modifier.size(30.dp))
                }
            }
        }

        // Today's status
        item {
            UbCard(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.status_title), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                val message = when {
                    totals.totalItems == 0 -> stringResource(R.string.status_empty)
                    totals.remainingItems == 0 -> stringResource(R.string.status_done)
                    else -> stringResource(
                        R.string.status_progress,
                        totals.totalItems.toBn(),
                        totals.purchasedItems.toBn()
                    )
                }
                Text(message, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { totals.progress },
                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(stringResource(R.string.stat_total), totals.totalItems.toBn(), Modifier.weight(1f))
                StatTile(
                    stringResource(R.string.stat_purchased), totals.purchasedItems.toBn(), Modifier.weight(1f),
                    valueColor = SuccessGreen
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(stringResource(R.string.stat_remaining), totals.remainingItems.toBn(), Modifier.weight(1f))
                StatTile(
                    stringResource(R.string.stat_estimated), Money.formatTaka(totals.estimatedTotal), Modifier.weight(1f)
                )
            }
        }

        // Budget and spending
        item {
            UbCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.money_budget),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            if (totals.hasBudget) Money.formatTaka(totals.budget)
                            else stringResource(R.string.money_budget_none),
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    TextButton(onClick = { showBudgetDialog = true }) {
                        Text(stringResource(R.string.action_edit_budget), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(12.dp))
                MoneyRow(stringResource(R.string.money_spent), Money.formatTaka(totals.purchasedTotal))
                if (totals.hasBudget) {
                    Spacer(Modifier.height(8.dp))
                    if (totals.overBudget > 0) {
                        MoneyRow(
                            stringResource(R.string.money_over),
                            Money.formatTaka(totals.overBudget),
                            MaterialTheme.colorScheme.error
                        )
                    } else {
                        MoneyRow(
                            stringResource(R.string.money_left),
                            Money.formatTaka(totals.budgetRemaining),
                            SuccessGreen
                        )
                    }
                }
                if (totals.provisionalCount > 0) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.money_provisional),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Last finished shopping trip
        ui.last?.let { last ->
            item(key = "last_shopping") {
                UbCard(modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.last_title), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    val lastDate = remember(last.completedAt) {
                        Instant.ofEpochMilli(last.completedAt)
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()
                            .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("bn-BD")))
                            .toBanglaDigits()
                    }
                    Text(lastDate, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(
                            R.string.last_summary,
                            last.totals.purchasedItems.toBn(),
                            Money.formatTaka(last.totals.purchasedTotal)
                        ),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (last.totals.remainingItems > 0) {
                        Text(
                            stringResource(R.string.last_not_bought, last.totals.remainingItems.toBn()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Favorites: one tap adds the item to today's list.
        item {
            UbCard(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.favorites_title), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                if (ui.favorites.isEmpty()) {
                    Text(stringResource(R.string.favorites_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ui.favorites.forEach { f ->
                            androidx.compose.material3.AssistChip(
                                onClick = { onQuickAdd(f) },
                                label = { Text(f.name, style = MaterialTheme.typography.bodyLarge) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        }
        item {
            BigButton(
                text = stringResource(R.string.quick_reminder_button, ui.settings.quickDelayMinutes.toBn()),
                onClick = onQuickReminder,
                primary = false,
                icon = Icons.Filled.Notifications
            )
        }
        item {
            BigButton(text = stringResource(R.string.catalog_title), onClick = onCatalog, primary = false, icon = Icons.AutoMirrored.Filled.List)
        }
        item {
            BigButton(
                text = stringResource(R.string.action_start_shopping),
                onClick = onStartShopping,
                icon = Icons.Filled.PlayArrow
            )
        }
        item {
            BigButton(
                text = stringResource(R.string.action_add_item),
                onClick = onAddItem,
                primary = false,
                icon = Icons.Filled.Add
            )
        }
    }

    if (showBudgetDialog) {
        BudgetDialog(
            current = totals.budget,
            onSave = {
                onSetBudget(it)
                showBudgetDialog = false
            },
            onDismiss = { showBudgetDialog = false }
        )
    }
}

@Composable
private fun MoneyRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor)
    }
}

@Composable
private fun BudgetDialog(current: Long, onSave: (Long) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) Money.plainTaka(current) else "") }
    var invalid by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.budget_dialog_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        invalid = false
                    },
                    label = { Text(stringResource(R.string.budget_dialog_hint)) },
                    singleLine = true,
                    isError = invalid,
                    supportingText = {
                        Text(stringResource(if (invalid) R.string.err_price else R.string.budget_dialog_note))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val value = if (text.isBlank()) 0L else Money.parseTaka(text)
                if (value == null) invalid = true else onSave(value)
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
