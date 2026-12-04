package com.ub.bazar.ui

import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ub.bazar.BuildConfig
import com.ub.bazar.R
import com.ub.bazar.data.AppLanguage
import com.ub.bazar.data.ReminderEntity
import com.ub.bazar.data.ReminderType
import com.ub.bazar.data.ThemeMode
import com.ub.bazar.domain.ReminderTime
import com.ub.bazar.domain.toBn
import com.ub.bazar.reminders.Notifications
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Page { MAIN, REMINDERS, UNITS, BACKUP, PRIVACY, ABOUT }

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = viewModel()) {
    var page by rememberSaveable { mutableStateOf(Page.MAIN) }
    val host = remember { SnackbarHostState() }
    CollectEvents(vm.eventFlow, host)
    val back: () -> Unit = { if (page == Page.MAIN) onBack() else page = Page.MAIN }
    androidx.activity.compose.BackHandler(enabled = page != Page.MAIN) { page = Page.MAIN }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            ScreenHeader(
                stringResource(
                    when (page) {
                        Page.MAIN -> R.string.settings_title; Page.REMINDERS -> R.string.reminders_title; Page.UNITS -> R.string.units_title
                        Page.BACKUP -> R.string.backup_title; Page.PRIVACY -> R.string.privacy_title; Page.ABOUT -> R.string.about_title
                    }
                ),
                back
            )
            when (page) {
                Page.MAIN -> MainSettings(vm) { page = it }
                Page.REMINDERS -> RemindersPage(vm)
                Page.UNITS -> UnitsPage(vm)
                Page.BACKUP -> BackupPage(vm)
                Page.PRIVACY -> TextPage(R.string.privacy_text)
                Page.ABOUT -> AboutPage()
            }
            Spacer(Modifier.height(32.dp))
        }
        SnackbarHost(host, Modifier.align(Alignment.BottomCenter))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainSettings(vm: SettingsViewModel, go: (Page) -> Unit) {
    val s by vm.settings.collectAsState()
    val context = LocalContext.current
    var name by remember(s.profileName) { mutableStateOf(s.profileName) }

    UbCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(s.language == AppLanguage.BANGLA, { if (s.language != AppLanguage.BANGLA) { vm.setLanguage(AppLanguage.BANGLA); (context as? Activity)?.recreate() } }, label = { Text("বাংলা") })
            FilterChip(s.language == AppLanguage.ENGLISH, { if (s.language != AppLanguage.ENGLISH) { vm.setLanguage(AppLanguage.ENGLISH); (context as? Activity)?.recreate() } }, label = { Text("English") })
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(ThemeMode.DARK to R.string.theme_dark, ThemeMode.LIGHT to R.string.theme_light, ThemeMode.SYSTEM to R.string.theme_system).forEach { (m, l) ->
                FilterChip(s.theme == m, { vm.setTheme(m) }, label = { Text(stringResource(l)) })
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.settings_currency), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.settings_currency_value), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(12.dp))
    UbCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.settings_default_unit), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            s.allUnits.forEach { u -> FilterChip(s.defaultUnit == u, { vm.setDefaultUnit(u) }, label = { Text(u) }) }
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.settings_poya), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.settings_poya_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(250, 200, 225, 300).forEach { g -> FilterChip(s.poyaGrams == g, { vm.setPoya(g) }, label = { Text(stringResource(R.string.grams_fmt, g.toBn())) }) }
        }
    }
    Spacer(Modifier.height(12.dp))
    UbCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.settings_profile), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(name, { name = it.take(30) }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.settings_profile_hint)) })
        TextButton(onClick = { vm.setProfile(name) }) { Text(stringResource(R.string.action_save)) }
    }
    Spacer(Modifier.height(12.dp))
    UbCard(Modifier.fillMaxWidth(), padding = 8.dp) {
        SettingRow(stringResource(R.string.reminders_title)) { go(Page.REMINDERS) }
        SettingRow(stringResource(R.string.units_title)) { go(Page.UNITS) }
        SettingRow(stringResource(R.string.backup_title)) { go(Page.BACKUP) }
        SettingRow(stringResource(R.string.privacy_title)) { go(Page.PRIVACY) }
        SettingRow(stringResource(R.string.about_title)) { go(Page.ABOUT) }
    }
}

// ---------------------------------------------------------------- reminders

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RemindersPage(vm: SettingsViewModel) {
    val s by vm.settings.collectAsState()
    val list by vm.reminders.collectAsState()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Notifications.canNotify(context)) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = Notifications.canNotify(context) }
    var showRecurring by remember { mutableStateOf(false) }

    if (!allowed) {
        UbCard(Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surfaceVariant) {
            Text(stringResource(R.string.notif_permission_needed), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            BigButton(stringResource(R.string.notif_allow), onClick = {
                if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            })
            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text(stringResource(R.string.notif_open_settings)) }
        }
        Spacer(Modifier.height(12.dp))
    }

    UbCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.reminder_quick_title), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 60, 120).forEach { m -> FilterChip(s.quickDelayMinutes == m, { vm.setQuickDelay(m) }, label = { Text(stringResource(R.string.minutes_fmt, m.toBn())) }) }
        }
        Spacer(Modifier.height(8.dp))
        BigButton(stringResource(R.string.quick_reminder_button, s.quickDelayMinutes.toBn()), onClick = { vm.addQuick(s.quickDelayMinutes) })
    }
    Spacer(Modifier.height(12.dp))
    BigButton(stringResource(R.string.reminder_add_scheduled), primary = false, onClick = {
        val now = java.util.Calendar.getInstance()
        DatePickerDialog(context, { _, y, mo, d ->
            TimePickerDialog(context, { _, h, mi ->
                val at = LocalDateTime.of(y, mo + 1, d, h, mi).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                vm.addScheduled("", at)
            }, now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE), true).show()
        }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH), now.get(java.util.Calendar.DAY_OF_MONTH)).show()
    })
    Spacer(Modifier.height(8.dp))
    BigButton(stringResource(R.string.reminder_add_recurring), primary = false, onClick = { showRecurring = true })

    SectionTitle(stringResource(R.string.reminder_list))
    if (list.isEmpty()) Text(stringResource(R.string.reminder_none), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    list.forEach { r -> ReminderRow(r, vm); Spacer(Modifier.height(8.dp)) }

    if (showRecurring) RecurringDialog(onDismiss = { showRecurring = false }) { label, h, m, mask -> vm.addRecurring(label, h, m, mask); showRecurring = false }
}

@Composable
private fun ReminderRow(r: ReminderEntity, vm: SettingsViewModel) {
    val fmt = remember { DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault()) }
    val title = when (r.type) {
        ReminderType.QUICK -> stringResource(R.string.reminder_type_quick)
        ReminderType.RECURRING -> stringResource(R.string.reminder_type_recurring, "%02d:%02d".format(r.hour, r.minute))
        else -> r.label.ifBlank { stringResource(R.string.reminder_type_scheduled) }
    }
    val detail = when {
        !r.enabled -> stringResource(R.string.reminder_off)
        r.type == ReminderType.RECURRING -> dayNames(r.daysMask)
        r.triggerAt > 0 -> Instant.ofEpochMilli(r.triggerAt).atZone(ZoneId.systemDefault()).format(fmt)
        else -> ""
    }
    UbCard(Modifier.fillMaxWidth(), padding = 12.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = r.enabled, onCheckedChange = { vm.toggleReminder(r, it) })
        }
        TextButton(onClick = { vm.deleteReminder(r) }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun dayNames(mask: Int): String {
    val names = stringArrayResourceCompat()
    return DayOfWeek.entries.filter { mask and ReminderTime.dayBit(it) != 0 }.joinToString(", ") { names[it.value - 1] }
}

@Composable
private fun stringArrayResourceCompat(): List<String> =
    listOf(R.string.day_mon, R.string.day_tue, R.string.day_wed, R.string.day_thu, R.string.day_fri, R.string.day_sat, R.string.day_sun).map { stringResource(it) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurringDialog(onDismiss: () -> Unit, onSave: (String, Int, Int, Int) -> Unit) {
    val context = LocalContext.current
    var hour by remember { mutableIntStateOf(8) }
    var minute by remember { mutableIntStateOf(0) }
    var mask by remember { mutableIntStateOf(ReminderTime.ALL_DAYS) }
    var label by remember { mutableStateOf("") }
    val names = stringArrayResourceCompat()
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.reminder_add_recurring)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(label, { label = it.take(60) }, singleLine = true, label = { Text(stringResource(R.string.reminder_label)) }, modifier = Modifier.fillMaxWidth())
                BigButton("%02d:%02d".format(hour, minute), primary = false, onClick = {
                    TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { d ->
                        val bit = ReminderTime.dayBit(d)
                        FilterChip(mask and bit != 0, { mask = mask xor bit }, label = { Text(names[d.value - 1]) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(label, hour, minute, mask) }, enabled = mask != 0) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

// ---------------------------------------------------------------- units

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitsPage(vm: SettingsViewModel) {
    val s by vm.settings.collectAsState()
    var text by remember { mutableStateOf("") }
    Text(stringResource(R.string.units_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(text, { text = it.take(20) }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.editor_unit_custom)) })
    BigButton(stringResource(R.string.action_add), onClick = { vm.addUnit(text); text = "" })
    SectionTitle(stringResource(R.string.units_yours))
    if (s.customUnits.isEmpty()) Text(stringResource(R.string.units_none), style = MaterialTheme.typography.bodyLarge)
    s.customUnits.forEach { u ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(u, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.removeUnit(u) }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
        }
    }
}

// ---------------------------------------------------------------- backup, delete

@Composable
private fun BackupPage(vm: SettingsViewModel) {
    val pending by vm.pendingRestore.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? -> if (uri != null) vm.exportTo(uri) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> if (uri != null) vm.inspectBackup(uri) }

    Text(stringResource(R.string.backup_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    BigButton(stringResource(R.string.backup_export), onClick = { save.launch("ub-bazar-backup.json") })
    Spacer(Modifier.height(8.dp))
    BigButton(stringResource(R.string.backup_import), primary = false, onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) })
    SectionTitle(stringResource(R.string.delete_title))
    Text(stringResource(R.string.delete_help), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    BigButton(stringResource(R.string.delete_button), primary = false, onClick = { confirmDelete = true })

    pending?.let { p ->
        AlertDialog(
            onDismissRequest = vm::cancelRestore, containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.restore_title)) },
            text = { Text(stringResource(R.string.restore_body, p.sessions.toBn(), p.items.toBn())) },
            confirmButton = { TextButton(onClick = vm::confirmRestore) { Text(stringResource(R.string.restore_yes)) } },
            dismissButton = { TextButton(onClick = vm::cancelRestore) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
    if (confirmDelete) {
        val word = stringResource(R.string.delete_word)
        AlertDialog(
            onDismissRequest = { confirmDelete = false; typed = "" }, containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.delete_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.delete_confirm_body, word))
                    OutlinedTextField(typed, { typed = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = typed.trim().equals(word, ignoreCase = true), onClick = { vm.deleteAll(); confirmDelete = false; typed = "" }) {
                    Text(stringResource(R.string.delete_button), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false; typed = "" }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
private fun TextPage(res: Int) {
    Text(stringResource(res), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun AboutPage() {
    UbCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.about_text), style = MaterialTheme.typography.bodyLarge)
    }
}
