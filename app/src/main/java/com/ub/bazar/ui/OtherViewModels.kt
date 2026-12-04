package com.ub.bazar.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ub.bazar.R
import com.ub.bazar.UbBazarApp
import com.ub.bazar.data.AddResult
import com.ub.bazar.data.AppSettings
import com.ub.bazar.data.CatalogProductEntity
import com.ub.bazar.data.ChatMessageEntity
import com.ub.bazar.data.FamilyGroupEntity
import com.ub.bazar.data.FamilyMemberEntity
import com.ub.bazar.data.HistoryRow
import com.ub.bazar.data.ReminderEntity
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.data.ShoppingRequestEntity
import com.ub.bazar.domain.BackupException
import com.ub.bazar.domain.HistoryStats
import com.ub.bazar.domain.Season
import com.ub.bazar.family.FamilyResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

// ------------------------------------------------------------------ Catalog

class CatalogViewModel(app: Application) : AndroidViewModel(app) {
    private val c = getApplication<UbBazarApp>().container
    private val msgs = Channel<UiEvent>(Channel.BUFFERED)
    val eventFlow = msgs.receiveAsFlow()

    val products: StateFlow<List<CatalogProductEntity>> =
        c.catalog.observeCatalog().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favoriteNames: StateFlow<Set<String>> =
        c.catalog.observeFavorites().map { list -> list.map { it.name.lowercase() }.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    val settings: StateFlow<AppSettings> =
        c.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun say(res: Int, arg: String? = null) { msgs.trySend(UiEvent.Message(res, arg)) }

    fun addToList(p: CatalogProductEntity) {
        viewModelScope.launch {
            when (val r = c.shopping.addProduct(p.name, p.category, p.defaultQtyMilli, p.defaultUnit, p.defaultPricePoisha)) {
                AddResult.Added -> say(R.string.msg_added, p.name)
                is AddResult.Duplicate -> say(R.string.msg_duplicate, r.name)
                AddResult.Invalid -> say(R.string.err_invalid)
            }
        }
    }

    fun toggleFavorite(p: CatalogProductEntity) {
        viewModelScope.launch {
            val now = c.catalog.isFavorite(p.name)
            c.catalog.setFavorite(p, !now)
        }
    }

    fun add(name: String, category: String, qtyMilli: Long, unit: String, pricePoisha: Long, seasons: Int) {
        viewModelScope.launch { say(if (c.catalog.addProduct(name, category, qtyMilli, unit, pricePoisha, seasons)) R.string.msg_saved else R.string.err_duplicate_or_invalid) }
    }

    fun update(p: CatalogProductEntity, newName: String) {
        viewModelScope.launch { say(if (c.catalog.updateProduct(p, newName)) R.string.msg_saved else R.string.err_duplicate_or_invalid) }
    }

    fun remove(id: String) { viewModelScope.launch { c.catalog.removeProduct(id) } }

    fun suggestedNow(list: List<CatalogProductEntity>, month: Int): List<CatalogProductEntity> {
        return list.filter { Season.isSuggested(it.seasons, month) }
    }
}

// ------------------------------------------------------------------ History

data class HistoryUi(
    val rows: List<HistoryRow> = emptyList(),
    val months: List<com.ub.bazar.domain.MonthSummary> = emptyList(),
    val total: Long = 0,
    val average: Long = 0
)

class HistoryViewModel(app: Application) : AndroidViewModel(app) {
    private val c = getApplication<UbBazarApp>().container
    private val zone get() = ZoneId.systemDefault()

    val query = MutableStateFlow("")
    val from = MutableStateFlow<Long?>(null)
    val to = MutableStateFlow<Long?>(null)
    private val productIds = MutableStateFlow<Set<String>?>(null)
    private val msgs = Channel<UiEvent>(Channel.BUFFERED)
    val eventFlow = msgs.receiveAsFlow()

    val ui: StateFlow<HistoryUi> = combine(c.history.observeRows(), from, to, productIds) { rows, f, t, ids ->
        val summaries = HistoryStats.filter(rows.map { it.history }, f, t, ids)
        val keep = summaries.map { it.sessionId }.toSet()
        HistoryUi(
            rows = rows.filter { it.history.sessionId in keep },
            months = HistoryStats.byMonth(summaries, zone),
            total = HistoryStats.totalSpent(summaries),
            average = HistoryStats.averageSpent(summaries)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUi())

    fun setQuery(q: String) {
        query.value = q
        viewModelScope.launch { productIds.value = if (q.isBlank()) null else c.history.sessionsWithProduct(q) }
    }

    fun setRange(fromMs: Long?, toMs: Long?) { from.value = fromMs; to.value = toMs }
    fun thisMonth() { val now = System.currentTimeMillis(); setRange(HistoryStats.startOfMonth(now, zone), null) }
    fun lastDays(n: Int) { val now = System.currentTimeMillis(); setRange(HistoryStats.daysAgo(now, n, zone), null) }

    // detail
    fun summary(id: String) = c.history.observeSummary(id)
    fun session(id: String) = c.history.observeSession(id)
    fun items(id: String) = c.history.observeItems(id)

    fun saveNote(id: String, note: String) { viewModelScope.launch { c.history.saveNote(id, note) } }

    fun copyToActive(id: String) {
        viewModelScope.launch {
            val n = c.shopping.copyFromSession(id)
            msgs.trySend(UiEvent.Message(if (n > 0) R.string.msg_copied else R.string.msg_copied_none, n.toString()))
        }
    }

    suspend fun csvText(): String = withContext(Dispatchers.Default) { c.history.csv() }

    fun writeCsv(uri: Uri) {
        viewModelScope.launch {
            val ok = runCatching {
                val text = csvText()
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }.isSuccess
            msgs.trySend(UiEvent.Message(if (ok) R.string.msg_exported else R.string.err_file))
        }
    }
}

// ------------------------------------------------------------------ Settings

data class PendingRestore(val sessions: Int, val items: Int, val data: com.ub.bazar.domain.BackupData)

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val c = getApplication<UbBazarApp>().container
    private val msgs = Channel<UiEvent>(Channel.BUFFERED)
    val eventFlow = msgs.receiveAsFlow()

    val settings: StateFlow<AppSettings> = c.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    val reminders: StateFlow<List<ReminderEntity>> = c.reminders.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val pendingRestore = MutableStateFlow<PendingRestore?>(null)
    val familyAvailable get() = c.family.backend.isConfigured

    private fun say(res: Int, arg: String? = null) { msgs.trySend(UiEvent.Message(res, arg)) }

    fun setPoya(g: Int) { viewModelScope.launch { c.settings.setPoyaGrams(g) } }
    fun setDefaultUnit(u: String) { viewModelScope.launch { c.settings.setDefaultUnit(u) } }
    fun setTheme(t: String) { viewModelScope.launch { c.settings.setTheme(t) } }
    fun setLanguage(l: String) { viewModelScope.launch { c.settings.setLanguage(l) } }
    fun setQuickDelay(m: Int) { viewModelScope.launch { c.settings.setQuickDelay(m) } }
    fun setProfile(n: String) { viewModelScope.launch { c.settings.setProfileName(n) } }
    fun addUnit(u: String) { viewModelScope.launch { say(if (c.settings.addCustomUnit(u)) R.string.msg_saved else R.string.err_duplicate_or_invalid) } }
    fun removeUnit(u: String) { viewModelScope.launch { c.settings.removeCustomUnit(u) } }

    fun addScheduled(label: String, atMs: Long) { viewModelScope.launch { say(if (c.scheduler.addScheduled(label, atMs)) R.string.msg_saved else R.string.err_time_past) } }
    fun addRecurring(label: String, h: Int, m: Int, mask: Int) { viewModelScope.launch { say(if (c.scheduler.addRecurring(label, h, m, mask)) R.string.msg_saved else R.string.err_days) } }
    fun addQuick(minutes: Int) { viewModelScope.launch { say(if (c.scheduler.addQuick(minutes)) R.string.msg_reminder_set else R.string.err_invalid, minutes.toString()) } }
    fun toggleReminder(r: ReminderEntity, on: Boolean) { viewModelScope.launch { if (!c.scheduler.setEnabled(r, on)) say(R.string.err_time_past) } }
    fun deleteReminder(r: ReminderEntity) { viewModelScope.launch { c.scheduler.delete(r.id) } }

    // backup / restore
    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            val ok = runCatching {
                val text = c.backup.export()
                withContext(Dispatchers.IO) { getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) } }
            }.isSuccess
            say(if (ok) R.string.msg_backup_saved else R.string.err_file)
        }
    }

    /** Reads and validates a file. Nothing is changed until [confirmRestore]. */
    fun inspectBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { s ->
                        val bytes = s.readNBytes(MAX_BACKUP_BYTES + 1)
                        if (bytes.size > MAX_BACKUP_BYTES) throw BackupException("too large")
                        String(bytes, Charsets.UTF_8)
                    }
                }
                val data = c.backup.validate(text)
                pendingRestore.value = PendingRestore(data.sessions.size, data.items.size, data)
            } catch (e: BackupException) {
                say(R.string.err_backup_invalid)
            } catch (e: Exception) {
                say(R.string.err_file)
            }
        }
    }

    fun cancelRestore() { pendingRestore.value = null }

    fun confirmRestore() {
        val p = pendingRestore.value ?: return
        pendingRestore.value = null
        viewModelScope.launch {
            c.backup.restore(p.data)
            c.scheduler.cancelAll()
            c.scheduler.syncAll()
            say(R.string.msg_restored)
        }
    }

    /** Deletes personal data (and optionally everything, including settings and family data). */
    fun deleteAll() {
        viewModelScope.launch {
            c.scheduler.cancelAll()
            c.backup.wipePersonal()
            c.family.wipeLocal()
            c.settings.clearAll()
            c.shopping.ensureActiveSession()
            say(R.string.msg_deleted)
        }
    }

    companion object { const val MAX_BACKUP_BYTES = 20 * 1024 * 1024 }
}

// ------------------------------------------------------------------ Family

data class FamilyUi(
    val group: FamilyGroupEntity? = null,
    val members: List<FamilyMemberEntity> = emptyList(),
    val messages: List<ChatMessageEntity> = emptyList(),
    val requests: List<ShoppingRequestEntity> = emptyList(),
    val unread: Int = 0,
    val myUid: String = "",
    val profileName: String = "",
    val busy: Boolean = false,
    val pendingCount: Int = 0
)

class FamilyViewModel(app: Application) : AndroidViewModel(app) {
    private val c = getApplication<UbBazarApp>().container
    private val repo = c.family
    private val msgs = Channel<UiEvent>(Channel.BUFFERED)
    val eventFlow = msgs.receiveAsFlow()
    val backend get() = repo.backend
    private val me = MutableStateFlow("")
    private val busy = MutableStateFlow(false)

    val ui: StateFlow<FamilyUi> = combine(
        combine(repo.observeGroup(), repo.observeMembers(), repo.observeMessages(), repo.observeRequests()) { g, m, ms, r -> arrayOf<Any?>(g, m, ms, r) },
        combine(c.settings.settings, me, busy) { s, uid, b -> Triple(s, uid, b) }
    ) { a, b ->
        @Suppress("UNCHECKED_CAST")
        val ms = a[2] as List<ChatMessageEntity>
        FamilyUi(
            group = a[0] as FamilyGroupEntity?, members = a[1] as List<FamilyMemberEntity>, messages = ms,
            requests = a[3] as List<ShoppingRequestEntity>, myUid = b.second, profileName = b.first.profileName, busy = b.third,
            pendingCount = ms.count { it.syncState != com.ub.bazar.data.SyncState.SENT }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FamilyUi())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val unread: StateFlow<Int> = me.flatMapLatest { repo.observeUnread(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        viewModelScope.launch { repo.myUid()?.let { me.value = it } }
        refresh()
    }

    private fun report(r: FamilyResult, okRes: Int? = null) {
        val res = when (r) {
            FamilyResult.Ok, is FamilyResult.Added -> okRes
            FamilyResult.AlreadyAdded -> R.string.msg_already_added
            FamilyResult.Invalid -> R.string.err_invalid
            FamilyResult.NotAllowed -> R.string.err_not_allowed
            FamilyResult.InvalidCode -> R.string.err_invite
            FamilyResult.Offline -> R.string.err_offline
            is FamilyResult.Failed -> R.string.err_family_failed
        }
        if (res != null) msgs.trySend(UiEvent.Message(res))
    }

    fun refresh() {
        viewModelScope.launch {
            busy.value = true
            try {
                val rep = repo.syncNow()
                if (me.value.isEmpty()) repo.myUid()?.let { me.value = it }
                if (rep.removedFromGroup) msgs.trySend(UiEvent.Message(R.string.msg_removed))
            } finally { busy.value = false }
        }
    }

    fun markRead() { viewModelScope.launch { repo.markRead() } }

    private fun run(okRes: Int?, block: suspend () -> FamilyResult) {
        viewModelScope.launch {
            busy.value = true
            try { report(block(), okRes) } finally { busy.value = false }
            repo.myUid()?.let { me.value = it }
        }
    }

    fun create(group: String, name: String) = run(R.string.msg_group_created) { repo.createGroup(group, name) }
    fun join(code: String, name: String) = run(R.string.msg_joined) { repo.joinGroup(code, name) }
    fun leave() = run(R.string.msg_left) { repo.leave() }
    fun newInvite() = run(R.string.msg_invite_new) { repo.newInvite() }
    fun remove(uid: String) = run(R.string.msg_member_removed) { repo.removeMember(uid) }

    fun send(text: String) {
        viewModelScope.launch {
            val name = c.settings.current().profileName
            report(repo.sendMessage(text, name))
            repo.syncNow()
        }
    }

    fun request(product: String, qtyMilli: Long, unit: String, note: String) {
        viewModelScope.launch {
            val name = c.settings.current().profileName
            report(repo.createRequest(product, qtyMilli, unit, note, name), R.string.msg_request_sent)
            repo.syncNow()
        }
    }

    fun setStatus(r: ShoppingRequestEntity, status: String) {
        viewModelScope.launch { report(repo.setStatus(r, status)); repo.syncNow() }
    }

    fun addToList(r: ShoppingRequestEntity) {
        viewModelScope.launch { report(repo.addToList(r.id), R.string.msg_added_request); repo.syncNow() }
    }

    fun retry() { viewModelScope.launch { repo.retryFailed() } }
}
