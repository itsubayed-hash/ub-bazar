package com.ub.bazar.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.ub.bazar.R
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.domain.Money
import com.ub.bazar.domain.SortMode
import com.ub.bazar.domain.actualTotal
import com.ub.bazar.domain.estimatedTotal
import com.ub.bazar.domain.formatQuantity
import com.ub.bazar.domain.groupedByCategory
import com.ub.bazar.domain.isProvisional
import com.ub.bazar.domain.matching
import com.ub.bazar.domain.ordered
import com.ub.bazar.domain.toBn
import com.ub.bazar.ui.theme.SuccessGreen

@Composable
fun ListScreen(
    ui: MainUi,
    onAdd: () -> Unit,
    onEdit: (ShoppingItemEntity) -> Unit,
    onToggle: (ShoppingItemEntity) -> Unit,
    onFinish: (String) -> Unit,
    onShop: () -> Unit,
    onStar: (ShoppingItemEntity) -> Unit
) {
    var finishNote by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var confirmFinish by remember { mutableStateOf(false) }
    val totals = ui.totals

    var sortMode by rememberSaveable { mutableStateOf(SortMode.CATEGORY) }
    val allItemsLabel = stringResource(R.string.list_all_items)

    val visible = remember(ui.items, query) { ui.items.matching(query) }
    val pendingGroups = remember(visible, sortMode, allItemsLabel) {
        val pending = visible.filter { !it.purchased }
        when {
            pending.isEmpty() -> emptyList()
            sortMode == SortMode.CATEGORY -> pending.groupedByCategory()
            else -> listOf(allItemsLabel to pending.ordered(sortMode))
        }
    }
    val bought = remember(visible, sortMode) { visible.filter { it.purchased }.ordered(sortMode) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(stringResource(R.string.list_title), style = MaterialTheme.typography.headlineMedium)
            }

            // Live summary: bought count, spending, budget left
            item {
                UbCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(
                                R.string.list_summary_bought,
                                totals.purchasedItems.toBn(),
                                totals.totalItems.toBn()
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            Money.formatTaka(totals.purchasedTotal),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (totals.hasBudget) {
                        Spacer(Modifier.height(6.dp))
                        if (totals.overBudget > 0) {
                            Text(
                                stringResource(R.string.money_over) + ": " + Money.formatTaka(totals.overBudget),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(
                                stringResource(R.string.money_left) + ": " + Money.formatTaka(totals.budgetRemaining),
                                style = MaterialTheme.typography.bodyLarge,
                                color = SuccessGreen
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.list_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    shape = RoundedCornerShape(16.dp)
                )
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.sort_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SortMode.entries.forEach { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = { sortMode = mode },
                            label = {
                                Text(
                                    stringResource(
                                        when (mode) {
                                            SortMode.CATEGORY -> R.string.sort_category
                                            SortMode.NAME -> R.string.sort_name
                                            SortMode.PRICE -> R.string.sort_price
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        )
                    }
                }
            }

            if (ui.items.isEmpty()) {
                item {
                    UbCard(modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.list_empty_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.list_empty_body),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (visible.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.list_no_results),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            pendingGroups.forEach { (category, list) ->
                item(key = "header_$category") { SectionHeader(category) }
                items(list, key = { it.id }) { item ->
                    ItemRow(item = item, poya = ui.settings.poyaMilli, onToggle = { onToggle(item) }, onEdit = { onEdit(item) }, onStar = { onStar(item) })
                }
            }

            if (bought.isNotEmpty()) {
                item(key = "header_bought") {
                    SectionHeader(stringResource(R.string.list_purchased_header, bought.size.toBn()))
                }
                items(bought, key = { it.id }) { item ->
                    ItemRow(item = item, poya = ui.settings.poyaMilli, onToggle = { onToggle(item) }, onEdit = { onEdit(item) }, onStar = { onStar(item) })
                }
            }

            if (ui.items.any { !it.purchased }) {
                item(key = "shop_mode") {
                    BigButton(text = stringResource(R.string.shop_mode_start), onClick = onShop, icon = Icons.Filled.Check)
                }
            }
            if (ui.items.isNotEmpty()) {
                item(key = "finish") {
                    Spacer(Modifier.height(8.dp))
                    BigButton(
                        text = stringResource(R.string.action_finish),
                        onClick = { confirmFinish = true },
                        primary = false,
                        icon = Icons.Filled.Check
                    )
                }
            }

            // Room so the floating button never covers the last item.
            item(key = "bottom_space") { Spacer(Modifier.height(88.dp)) }
        }

        ExtendedFloatingActionButton(
            onClick = onAdd,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.action_add_item), style = MaterialTheme.typography.labelLarge) }
        )
    }

    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.finish_confirm_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.finish_confirm_body))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = finishNote, onValueChange = { finishNote = it.take(200) },
                        label = { Text(stringResource(R.string.history_note)) }, modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmFinish = false
                    onFinish(finishNote)
                    finishNote = ""
                }) { Text(stringResource(R.string.finish_confirm_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinish = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp)
    )
}

@Composable
private fun ItemRow(item: ShoppingItemEntity, poya: Long, onToggle: () -> Unit, onEdit: () -> Unit, onStar: () -> Unit) {
    val unitPrice = if (item.purchased) item.actualUnitPricePoisha ?: item.estUnitPricePoisha else item.estUnitPricePoisha
    val total = if (item.purchased) item.actualTotal() else item.estimatedTotal()
    val dimmed = if (item.purchased) 0.6f else 1f

    UbCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit),
        padding = 8.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 56dp tap area for the checkbox, easy to hit with a thumb.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clickable(onClickLabel = stringResource(R.string.cd_toggle_purchased), role = Role.Checkbox, onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                Checkbox(checked = item.purchased, onCheckedChange = null, modifier = Modifier.scale(1.4f))
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = dimmed),
                    textDecoration = if (item.purchased) TextDecoration.LineThrough else null
                )
                Text(
                    text = formatQuantity(item.quantityMilli, item.unit, poya),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (unitPrice > 0) {
                    Text(
                        text = stringResource(R.string.item_price_per, item.unit, Money.formatTaka(unitPrice)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            androidx.compose.material3.IconButton(onClick = onStar, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Star, contentDescription = stringResource(R.string.cd_favorite))
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 8.dp)) {
                Text(
                    text = Money.formatTaka(total),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (item.purchased) SuccessGreen else MaterialTheme.colorScheme.onSurface
                )
                if (item.isProvisional) {
                    Text(
                        text = stringResource(R.string.item_provisional),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
