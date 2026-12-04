package com.ub.bazar.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ub.bazar.R
import com.ub.bazar.domain.Money
import com.ub.bazar.domain.formatQuantity
import com.ub.bazar.domain.toBanglaDigits
import com.ub.bazar.domain.toBn
import com.ub.bazar.domain.actualTotal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun dateText(ms: Long, pattern: String = "d MMMM yyyy"): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())).let { if (Locale.getDefault().language == "bn") it.toBanglaDigits() else it }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(onOpen: (String) -> Unit, vm: HistoryViewModel = viewModel()) {
    val ui by vm.ui.collectAsState()
    val query by vm.query.collectAsState()
    val host = remember { SnackbarHostState() }
    CollectEvents(vm.eventFlow, host)
    var filter by remember { mutableStateOf(0) } // 0 all, 1 this month, 2 last 7 days, 3 last 30 days

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> if (uri != null) vm.writeCsv(uri) }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
            item { Text(stringResource(R.string.history_title), style = MaterialTheme.typography.headlineMedium) }
            item {
                OutlinedTextField(
                    query, { vm.setQuery(it) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.history_search)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
                )
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.filter_all, R.string.filter_month, R.string.filter_7, R.string.filter_30).forEachIndexed { i, label ->
                        FilterChip(selected = filter == i, onClick = {
                            filter = i
                            when (i) { 0 -> vm.setRange(null, null); 1 -> vm.thisMonth(); 2 -> vm.lastDays(7); else -> vm.lastDays(30) }
                        }, label = { Text(stringResource(label)) })
                    }
                }
            }
            if (ui.rows.isEmpty()) {
                item { UbCard(Modifier.fillMaxWidth()) { Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyLarge) } }
            } else {
                item {
                    UbCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(stringResource(R.string.history_total), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(Money.formatTaka(ui.total), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(stringResource(R.string.history_average), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(Money.formatTaka(ui.average), style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
                item { SectionTitle(stringResource(R.string.history_months)) }
                items(ui.months, key = { "m${it.year}-${it.month}" }) { m ->
                    UbCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            val label = java.time.LocalDate.of(m.year, m.month, 1).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
                                .let { if (Locale.getDefault().language == "bn") it.toBanglaDigits() else it }
                            Column {
                                Text(label, style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.history_trips, m.trips.toBn()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(Money.formatTaka(m.spentPoisha), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                item { SectionTitle(stringResource(R.string.history_trips_title)) }
                items(ui.rows, key = { it.history.sessionId }) { row ->
                    UbCard(Modifier.fillMaxWidth().clickable { onOpen(row.history.sessionId) }, padding = 12.dp) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(dateText(row.history.completedAt), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.history_items_line, row.history.purchasedItems.toBn(), row.history.totalItems.toBn()),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (row.note.isNotBlank()) Text(row.note, style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.secondary)
                            }
                            Text(Money.formatTaka(row.history.spentPoisha), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                item {
                    BigButton(text = stringResource(R.string.history_export_csv), primary = false, onClick = { exporter.launch("ub-bazar-history.csv") })
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
        SnackbarHost(host, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun HistoryDetailScreen(sessionId: String, onBack: () -> Unit, vm: HistoryViewModel = viewModel()) {
    val summary by vm.summary(sessionId).collectAsState(initial = null)
    val session by vm.session(sessionId).collectAsState(initial = null)
    val items by vm.items(sessionId).collectAsState(initial = emptyList())
    val host = remember { SnackbarHostState() }
    CollectEvents(vm.eventFlow, host)
    var note by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(session?.note) { if (!loaded && session != null) { note = session?.note ?: ""; loaded = true } }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            item { ScreenHeader(summary?.let { dateText(it.completedAt) } ?: "", onBack) }
            summary?.let { s ->
                item {
                    UbCard(Modifier.fillMaxWidth()) {
                        Text(Money.formatTaka(s.spentPoisha), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.history_items_line, s.purchasedItems.toBn(), s.totalItems.toBn()), style = MaterialTheme.typography.bodyLarge)
                        if (s.budgetPoisha > 0) Text(stringResource(R.string.money_budget) + ": " + Money.formatTaka(s.budgetPoisha), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                OutlinedTextField(
                    note, { note = it.take(200) }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.history_note)) }
                )
                androidx.compose.material3.TextButton(onClick = { vm.saveNote(sessionId, note) }) { Text(stringResource(R.string.action_save)) }
            }
            items(items, key = { it.id }) { it ->
                UbCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(it.name, style = MaterialTheme.typography.titleMedium)
                            Text(formatQuantity(it.quantityMilli, it.unit), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            if (it.purchased) Money.formatTaka(it.actualTotal()) else stringResource(R.string.history_not_bought),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                BigButton(text = stringResource(R.string.history_copy), onClick = { vm.copyToActive(sessionId) })
                Text(stringResource(R.string.history_copy_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        SnackbarHost(host, Modifier.align(Alignment.BottomCenter))
    }
}
