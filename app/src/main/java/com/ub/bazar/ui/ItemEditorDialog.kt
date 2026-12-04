package com.ub.bazar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ub.bazar.R
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.domain.Categories
import com.ub.bazar.domain.Money
import com.ub.bazar.data.AppSettings
import com.ub.bazar.domain.quantityPresets
import com.ub.bazar.domain.Units
import com.ub.bazar.domain.formatQuantity

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemEditorDialog(
    existing: ShoppingItemEntity?,
    settings: AppSettings,
    onSave: (ItemDraft) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var category by rememberSaveable {
        mutableStateOf(existing?.category?.takeIf { it in Categories.all } ?: Categories.DEFAULT)
    }
    var customCategory by rememberSaveable {
        mutableStateOf(existing?.category?.takeIf { it !in Categories.all } ?: "")
    }
    var quantityText by rememberSaveable {
        mutableStateOf(existing?.let { Money.plainQuantity(it.quantityMilli) } ?: "1")
    }
    var unit by rememberSaveable { mutableStateOf(existing?.unit?.takeIf { it in settings.allUnits } ?: settings.defaultUnit) }
    var customUnit by rememberSaveable {
        mutableStateOf(existing?.unit?.takeIf { it !in settings.allUnits } ?: "")
    }
    var estText by rememberSaveable {
        mutableStateOf(existing?.estUnitPricePoisha?.takeIf { it > 0 }?.let { Money.plainTaka(it) } ?: "")
    }
    var actualText by rememberSaveable {
        mutableStateOf(existing?.actualUnitPricePoisha?.let { Money.plainTaka(it) } ?: "")
    }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    val parsedQuantity = Money.parseQuantityMilli(quantityText)
    val parsedEstimate = if (estText.isBlank()) 0L else Money.parseTaka(estText)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().padding(12.dp).imePadding()
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    stringResource(if (existing == null) R.string.editor_title_new else R.string.editor_title_edit),
                    style = MaterialTheme.typography.headlineMedium
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorRes = null },
                    label = { Text(stringResource(R.string.editor_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                SectionLabel(stringResource(R.string.editor_category))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Categories.all.forEach { option ->
                        FilterChip(
                            selected = customCategory.isBlank() && category == option,
                            onClick = { category = option; customCategory = "" },
                            label = { Text(option, style = MaterialTheme.typography.bodyMedium) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customCategory,
                    onValueChange = { customCategory = it },
                    label = { Text(stringResource(R.string.editor_category_custom)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                SectionLabel(stringResource(R.string.editor_quantity))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quantityPresets(settings.poyaMilli).forEach { preset ->
                        FilterChip(
                            selected = customUnit.isBlank() && unit == preset.unit && parsedQuantity == preset.milli,
                            onClick = {
                                quantityText = Money.plainQuantity(preset.milli)
                                unit = preset.unit
                                customUnit = ""
                                errorRes = null
                            },
                            label = {
                                Text(formatQuantity(preset.milli, preset.unit, settings.poyaMilli), style = MaterialTheme.typography.bodyMedium)
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it; errorRes = null },
                    label = { Text(stringResource(R.string.editor_quantity_custom)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = { Text(stringResource(R.string.editor_poya_note, settings.poyaGrams.toBn())) },
                    modifier = Modifier.fillMaxWidth()
                )

                SectionLabel(stringResource(R.string.editor_unit))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    settings.allUnits.forEach { option ->
                        FilterChip(
                            selected = customUnit.isBlank() && unit == option,
                            onClick = { unit = option; customUnit = "" },
                            label = { Text(option, style = MaterialTheme.typography.bodyMedium) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customUnit,
                    onValueChange = { customUnit = it },
                    label = { Text(stringResource(R.string.editor_unit_custom)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = estText,
                    onValueChange = { estText = it; errorRes = null },
                    label = { Text(stringResource(R.string.editor_est_price)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (existing != null) {
                    OutlinedTextField(
                        value = actualText,
                        onValueChange = { actualText = it; errorRes = null },
                        label = { Text(stringResource(R.string.editor_actual_price)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (parsedQuantity != null && parsedQuantity > 0 && parsedEstimate != null) {
                    Text(
                        stringResource(
                            R.string.editor_total_preview,
                            Money.formatTaka(Money.lineTotal(parsedEstimate, parsedQuantity))
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                errorRes?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onDelete != null) {
                        TextButton(onClick = onDelete) {
                            Text(
                                stringResource(R.string.action_delete),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                val finalName = name.trim()
                                val quantity = Money.parseQuantityMilli(quantityText)
                                val actualInvalid = actualText.isNotBlank() && Money.parseTaka(actualText) == null
                                errorRes = when {
                                    finalName.isEmpty() -> R.string.err_name
                                    quantity == null || quantity <= 0L -> R.string.err_quantity
                                    parsedEstimate == null || actualInvalid -> R.string.err_price
                                    else -> null
                                }
                                if (errorRes == null && quantity != null && parsedEstimate != null) {
                                    onSave(
                                        ItemDraft(
                                            name = finalName,
                                            category = customCategory.trim().ifBlank { category },
                                            quantityMilli = quantity,
                                            unit = customUnit.trim().ifBlank { unit },
                                            estUnitPricePoisha = parsedEstimate,
                                            actualUnitPricePoisha =
                                                if (actualText.isBlank()) null else Money.parseTaka(actualText)
                                        )
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
}
