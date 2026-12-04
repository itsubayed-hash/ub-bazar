package com.ub.bazar.ui

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ub.bazar.R
import com.ub.bazar.data.MemberRole
import com.ub.bazar.data.MessageKind
import com.ub.bazar.data.RequestStatus
import com.ub.bazar.data.ShoppingRequestEntity
import com.ub.bazar.data.SyncState
import com.ub.bazar.domain.InviteCodes
import com.ub.bazar.domain.Money
import com.ub.bazar.domain.formatQuantity
import com.ub.bazar.domain.toBanglaDigits
import com.ub.bazar.family.UnavailableReason
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun FamilyScreen(vm: FamilyViewModel = viewModel()) {
    val ui by vm.ui.collectAsState()
    val host = remember { SnackbarHostState() }
    CollectEvents(vm.eventFlow, host)

    Box(Modifier.fillMaxSize()) {
        when {
            !vm.backend.isConfigured -> UnavailableCard(vm.backend.unavailableReason)
            ui.group == null -> JoinOrCreate(ui, vm)
            else -> GroupView(ui, vm)
        }
        SnackbarHost(host, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun UnavailableCard(reason: UnavailableReason?) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.family_title), style = MaterialTheme.typography.headlineMedium)
        UbCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.family_off_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(if (reason == UnavailableReason.NOT_CONFIGURED) R.string.family_off_not_configured else R.string.family_off_local_build),
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.family_off_personal_ok), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
        }
        UbCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.family_how_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.family_how_body), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun JoinOrCreate(ui: FamilyUi, vm: FamilyViewModel) {
    var name by rememberSaveable(ui.profileName) { mutableStateOf(ui.profileName) }
    var group by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.family_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.family_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(name, { name = it.take(30) }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.settings_profile_hint)) })
        UbCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.family_create_title), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(group, { group = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.family_group_name)) })
            Spacer(Modifier.height(8.dp))
            BigButton(stringResource(R.string.family_create), onClick = { vm.create(group, name) })
        }
        UbCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.family_join_title), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(code, { code = it.take(12) }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.family_code)) })
            Spacer(Modifier.height(8.dp))
            BigButton(stringResource(R.string.family_join), primary = false, onClick = { vm.join(code, name) })
        }
        if (ui.busy) Text(stringResource(R.string.family_working), style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupView(ui: FamilyUi, vm: FamilyViewModel) {
    val group = ui.group!!
    var tab by rememberSaveable { mutableStateOf(0) }
    var leave by remember { mutableStateOf(false) }
    val isOwner = group.ownerUid == ui.myUid && ui.myUid.isNotEmpty()
    LaunchedEffect(ui.messages.size, tab) { if (tab == 0) vm.markRead() }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(16.dp)) {
            Text(group.name, style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(R.string.family_members_count, ui.members.size.toString().let { if (java.util.Locale.getDefault().language == "bn") it.toBanglaDigits() else it }),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (ui.pendingCount > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.family_waiting, ui.pendingCount), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::retry) { Text(stringResource(R.string.family_retry)) }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.family_tab_chat, R.string.family_tab_requests, R.string.family_tab_members).forEachIndexed { i, l ->
                    FilterChip(tab == i, { tab = i }, label = { Text(stringResource(l) + if (i == 0 && ui.unread > 0 && tab != 0) " (${ui.unread})" else "") })
                }
            }
        }
        when (tab) {
            0 -> ChatTab(ui, vm)
            1 -> RequestsTab(ui, vm)
            else -> MembersTab(ui, vm, isOwner) { leave = true }
        }
    }
    if (leave) {
        AlertDialog(
            onDismissRequest = { leave = false }, containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.family_leave)) },
            text = { Text(stringResource(if (isOwner) R.string.family_leave_owner_body else R.string.family_leave_body)) },
            confirmButton = { TextButton(onClick = { leave = false; vm.leave() }) { Text(stringResource(R.string.family_leave), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { leave = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

private fun timeText(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, HH:mm", java.util.Locale.getDefault()))

@Composable
private fun ChatTab(ui: FamilyUi, vm: FamilyViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    val state = rememberLazyListState()
    LaunchedEffect(ui.messages.size) { if (ui.messages.isNotEmpty()) state.animateScrollToItem(ui.messages.size - 1) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ui.messages.isEmpty()) item { Text(stringResource(R.string.family_chat_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(ui.messages, key = { it.id }) { m ->
                val mine = m.senderUid == ui.myUid
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    UbCard(
                        padding = 10.dp,
                        containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                    ) {
                        if (!mine) Text(m.senderName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        Text(
                            if (m.kind == MessageKind.REQUEST) stringResource(R.string.family_chat_request, m.text) else m.text,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            timeText(m.createdAt) + when (m.syncState) {
                                SyncState.PENDING -> "  ⏳"
                                SyncState.FAILED -> "  ⚠"
                                else -> ""
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it.take(1000) }, modifier = Modifier.weight(1f), placeholder = { Text(stringResource(R.string.family_message_hint)) }, maxLines = 3)
            IconButton(onClick = { if (text.isNotBlank()) { vm.send(text); text = "" } }, modifier = Modifier.padding(start = 4.dp)) {
                Icon(Icons.Filled.Send, contentDescription = stringResource(R.string.action_send))
            }
        }
    }
}

@Composable
private fun RequestsTab(ui: FamilyUi, vm: FamilyViewModel) {
    var show by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { BigButton(stringResource(R.string.family_new_request), onClick = { show = true }) }
        if (ui.requests.isEmpty()) item { Text(stringResource(R.string.family_requests_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(ui.requests, key = { it.id }) { r -> RequestCard(r, vm) }
    }
    if (show) RequestDialog(onDismiss = { show = false }) { p, q, u, n -> vm.request(p, q, u, n); show = false }
}

@Composable
private fun statusLabel(s: String) = stringResource(
    when (s) {
        RequestStatus.ADDED -> R.string.status_added
        RequestStatus.PURCHASED -> R.string.status_purchased
        RequestStatus.UNAVAILABLE -> R.string.status_unavailable
        else -> R.string.status_requested
    }
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequestCard(r: ShoppingRequestEntity, vm: FamilyViewModel) {
    UbCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(r.productName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(statusLabel(r.status), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Text(formatQuantity(r.quantityMilli, r.unit) + " · " + r.requesterName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (r.note.isNotBlank()) Text(r.note, style = MaterialTheme.typography.bodyMedium)
        if (r.syncState != SyncState.SENT) Text("⏳ " + stringResource(R.string.family_not_sent), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.status == RequestStatus.REQUESTED || r.status == RequestStatus.UNAVAILABLE)
                TextButton(onClick = { vm.addToList(r) }) { Text(stringResource(R.string.family_add_to_list)) }
            if (r.status == RequestStatus.REQUESTED || r.status == RequestStatus.ADDED)
                TextButton(onClick = { vm.setStatus(r, RequestStatus.UNAVAILABLE) }) { Text(stringResource(R.string.status_unavailable)) }
        }
    }
}

@Composable
private fun RequestDialog(onDismiss: () -> Unit, onSave: (String, Long, String, String) -> Unit) {
    var product by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf(com.ub.bazar.domain.Units.KG) }
    var note by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.family_new_request)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(product, { product = it; bad = false }, singleLine = true, label = { Text(stringResource(R.string.editor_name)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(qty, { qty = it; bad = false }, singleLine = true, label = { Text(stringResource(R.string.editor_quantity)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(unit, { unit = it.take(20) }, singleLine = true, label = { Text(stringResource(R.string.editor_unit)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it.take(200) }, label = { Text(stringResource(R.string.family_request_note)) }, modifier = Modifier.fillMaxWidth())
                if (bad) Text(stringResource(R.string.err_invalid), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val q = Money.parseQuantityMilli(qty)
                if (product.isBlank() || q == null || q <= 0) bad = true else onSave(product, q, unit, note)
            }) { Text(stringResource(R.string.action_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
private fun MembersTab(ui: FamilyUi, vm: FamilyViewModel, isOwner: Boolean, onLeave: () -> Unit) {
    val group = ui.group!!
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val expired = group.inviteExpiresAt < System.currentTimeMillis()
    val shown = InviteCodes.display(group.inviteCode)
    var removing by remember { mutableStateOf<String?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            UbCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.family_invite_title), style = MaterialTheme.typography.titleMedium)
                Text(shown, style = MaterialTheme.typography.headlineMedium, color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Text(
                    if (expired) stringResource(R.string.family_invite_expired)
                    else stringResource(R.string.family_invite_until, timeText(group.inviteExpiresAt)),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(group.inviteCode)) }) { Text(stringResource(R.string.action_copy)) }
                    TextButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.family_invite_share, group.name, shown))
                        context.startActivity(Intent.createChooser(send, null))
                    }) { Text(stringResource(R.string.action_share)) }
                    if (isOwner) TextButton(onClick = vm::newInvite) { Text(stringResource(R.string.family_invite_new)) }
                }
            }
        }
        items(ui.members, key = { it.id }) { m ->
            UbCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name + if (m.uid == ui.myUid) " (" + stringResource(R.string.family_you) + ")" else "", style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(if (m.role == MemberRole.OWNER) R.string.family_role_owner else R.string.family_role_member), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (isOwner && m.uid != ui.myUid) TextButton(onClick = { removing = m.uid }) { Text(stringResource(R.string.family_remove), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        item { BigButton(stringResource(R.string.family_leave), primary = false, onClick = onLeave) }
    }
    removing?.let { uid ->
        AlertDialog(
            onDismissRequest = { removing = null }, containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.family_remove)) }, text = { Text(stringResource(R.string.family_remove_body)) },
            confirmButton = { TextButton(onClick = { vm.remove(uid); removing = null }) { Text(stringResource(R.string.family_remove), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}
