package com.ub.bazar.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.ub.bazar.R
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.domain.Money
import com.ub.bazar.domain.actualTotal
import com.ub.bazar.domain.estimatedTotal
import com.ub.bazar.domain.formatQuantity
import com.ub.bazar.domain.toBn
import com.ub.bazar.ui.theme.SuccessGreen

/**
 * Full-screen, big-row mode for use while walking through the market.
 * Tapping a pending row asks for the price actually paid; a bought row can be tapped to undo.
 */
@Composable
fun ShoppingModeScreen(
    ui: MainUi,
    onBack: () -> Unit,
    onBuy: (ShoppingItemEntity, Long?) -> Unit,
    onUnbuy: (ShoppingItemEntity) -> Unit,
    lastPrice: suspend (String) -> Long?
) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    var asking by remember { mutableStateOf<ShoppingItemEntity?>(null) }
    val pending = ui.items.filter { !it.purchased }.sortedBy { it.category }
    val bought = ui.items.filter { it.purchased }
    val totals = ui.totals

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.shop_mode_title), onBack)
        UbCard(modifier = Modifier.fillMaxWidth().padding16()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.shop_mode_left, totals.remainingItems.toBn()), style = MaterialTheme.typography.titleLarge)
                Text(Money.formatTaka(totals.purchasedTotal), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }
            if (totals.hasBudget) {
                val over = totals.overBudget > 0
                Text(
                    if (over) stringResource(R.string.money_over) + ": " + Money.formatTaka(totals.overBudget)
                    else stringResource(R.string.money_left) + ": " + Money.formatTaka(totals.budgetRemaining),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (over) MaterialTheme.colorScheme.error else SuccessGreen
                )
            }
        }
        if (pending.isEmpty()) {
            Text(
                stringResource(R.string.shop_mode_all_done), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding16(), color = SuccessGreen
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(pending, key = { it.id }) { item ->
                BigRow(item, ui.settings.poyaMilli, done = false) { asking = item }
            }
            if (bought.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.list_purchased_header, bought.size.toBn())) }
                items(bought, key = { "b" + it.id }) { item ->
                    BigRow(item, ui.settings.poyaMilli, done = true) { onUnbuy(item) }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    asking?.let { item ->
        PriceDialog(
            item = item,
            lastPrice = lastPrice,
            onConfirm = { price -> onBuy(item, price); asking = null },
            onDismiss = { asking = null }
        )
    }
}

private fun Modifier.padding16(): Modifier = this.padding(horizontal = 16.dp, vertical = 8.dp)

@Composable
private fun BigRow(item: ShoppingItemEntity, poya: Long, done: Boolean, onClick: () -> Unit) {
    UbCard(
        modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp).clickable(onClick = onClick),
        containerColor = if (done) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    item.name, style = MaterialTheme.typography.headlineMedium,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                Text(formatQuantity(item.quantityMilli, item.unit, poya), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
            }
            val total = if (done) item.actualTotal() else item.estimatedTotal()
            if (total > 0) Text(Money.formatTaka(total), style = MaterialTheme.typography.titleLarge, color = if (done) SuccessGreen else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun PriceDialog(item: ShoppingItemEntity, lastPrice: suspend (String) -> Long?, onConfirm: (Long?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(item.actualUnitPricePoisha?.let { Money.plainTaka(it) } ?: "") }
    var invalid by remember { mutableStateOf(false) }
    var previous by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(item.id) { previous = lastPrice(item.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(item.name) },
        text = {
            Column {
                Text(stringResource(R.string.shop_mode_price_ask, item.unit), style = MaterialTheme.typography.bodyLarge)
                previous?.takeIf { it > 0 }?.let {
                    Text(stringResource(R.string.shop_mode_last_price, Money.formatTaka(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it; invalid = false }, singleLine = true, isError = invalid,
                    label = { Text(stringResource(R.string.editor_actual_price)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = { if (invalid) Text(stringResource(R.string.err_price)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.isBlank()) onConfirm(null)
                else Money.parseTaka(text)?.let { onConfirm(it) } ?: run { invalid = true }
            }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.shop_mode_bought)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_cancel)) } }
    )
}
