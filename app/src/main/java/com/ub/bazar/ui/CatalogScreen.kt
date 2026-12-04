package com.ub.bazar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ub.bazar.R
import com.ub.bazar.data.AppSettings
import com.ub.bazar.data.CatalogProductEntity
import com.ub.bazar.domain.Categories
import com.ub.bazar.domain.Money
import com.ub.bazar.domain.Season
import com.ub.bazar.domain.formatQuantity
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogScreen(onBack: () -> Unit, vm: CatalogViewModel = viewModel()) {
    val products by vm.products.collectAsState()
    val favNames by vm.favoriteNames.collectAsState()
    val settings by vm.settings.collectAsState()
    val host = remember { SnackbarHostState() }
    CollectEvents(vm.eventFlow, host)

    var query by rememberSaveable { mutableStateOf("") }
    var onlySeason by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CatalogProductEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    val month = remember { LocalDate.now().monthValue }

    val shown = remember(products, query, onlySeason) {
        val q = query.trim()
        val base = if (onlySeason) vm.suggestedNow(products, month) else products
        if (q.isEmpty()) base else base.filter { it.name.contains(q, ignoreCase = true) }
    }
    val groups = remember(shown) { shown.groupBy { it.category }.toList().sortedBy { Categories.orderOf(it.first) } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            item { ScreenHeader(stringResource(R.string.catalog_title), onBack) }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.catalog_search)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
                )
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = onlySeason, onClick = { onlySeason = !onlySeason },
                        label = {
                            Text(stringResource(if (Season.currentMask(month) == Season.WINTER) R.string.season_suggest_winter else R.string.season_suggest_summer))
                        }
                    )
                }
            }
            groups.forEach { (category, list) ->
                item(key = "h_$category") { SectionTitle(category) }
                items(list, key = { it.id }) { p ->
                    UbCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(p.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    formatQuantity(p.defaultQtyMilli, p.defaultUnit, settings.poyaMilli),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { vm.toggleFavorite(p) }, modifier = Modifier.size(48.dp)) {
                                val fav = p.name.lowercase() in favNames
                                Icon(
                                    Icons.Filled.Star, contentDescription = stringResource(R.string.cd_favorite),
                                    tint = if (fav) androidx.compose.ui.graphics.Color(0xFFFFC857) else MaterialTheme.colorScheme.outline
                                )
                            }
                            IconButton(onClick = { editing = p }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                            }
                            IconButton(onClick = { vm.addToList(p) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.catalog_add_to_list))
                            }
                        }
                    }
                }
            }
            if (shown.isEmpty()) item { Text(stringResource(R.string.list_no_results), style = MaterialTheme.typography.bodyLarge) }
            item { Spacer(Modifier.height(88.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.catalog_new)) }
        )
        SnackbarHost(host, Modifier.align(Alignment.BottomCenter))
    }

    if (adding) ProductDialog(null, settings, onDismiss = { adding = false }, onDelete = null) { n, c, q, u, pr, se ->
        vm.add(n, c, q, u, pr, se); adding = false
    }
    editing?.let { p ->
        ProductDialog(p, settings, onDismiss = { editing = null }, onDelete = { vm.remove(p.id); editing = null }) { n, c, q, u, pr, se ->
            vm.update(p.copy(category = c, defaultQtyMilli = q, defaultUnit = u, defaultPricePoisha = pr, seasons = se), n); editing = null
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductDialog(
    existing: CatalogProductEntity?,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (String, String, Long, String, Long, Int) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: Categories.DEFAULT) }
    var qty by remember { mutableStateOf(existing?.let { Money.plainQuantity(it.defaultQtyMilli) } ?: "1") }
    var unit by remember { mutableStateOf(existing?.defaultUnit ?: settings.defaultUnit) }
    var price by remember { mutableStateOf(existing?.defaultPricePoisha?.takeIf { it > 0 }?.let { Money.plainTaka(it) } ?: "") }
    var seasons by remember { mutableStateOf(existing?.seasons ?: Season.YEAR) }
    var invalid by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(if (existing == null) R.string.catalog_new else R.string.catalog_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it; invalid = false }, label = { Text(stringResource(R.string.editor_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.editor_category), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Categories.all.forEach { c -> FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) }) }
                }
                OutlinedTextField(
                    qty, { qty = it; invalid = false }, label = { Text(stringResource(R.string.editor_quantity)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    settings.allUnits.forEach { u -> FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) }) }
                }
                OutlinedTextField(
                    price, { price = it; invalid = false }, label = { Text(stringResource(R.string.editor_est_price)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.season_label), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Season.YEAR to R.string.season_year, Season.WINTER to R.string.season_winter, Season.SUMMER to R.string.season_summer).forEach { (bit, label) ->
                        FilterChip(selected = seasons and bit != 0, onClick = { seasons = seasons xor bit }, label = { Text(stringResource(label)) })
                    }
                }
                if (invalid) Text(stringResource(R.string.err_invalid), color = MaterialTheme.colorScheme.error)
                if (onDelete != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val q = Money.parseQuantityMilli(qty)
                val p = if (price.isBlank()) 0L else Money.parseTaka(price)
                if (name.isBlank() || q == null || q <= 0 || p == null) invalid = true else onSave(name, category, q, unit, p, seasons)
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
