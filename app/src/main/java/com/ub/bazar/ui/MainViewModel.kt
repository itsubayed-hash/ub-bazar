package com.ub.bazar.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ub.bazar.R
import com.ub.bazar.UbBazarApp
import com.ub.bazar.data.AddResult
import com.ub.bazar.data.AppSettings
import com.ub.bazar.data.FavoriteEntity
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.data.ShoppingSessionEntity
import com.ub.bazar.domain.TapGate
import com.ub.bazar.domain.Validation
import com.ub.bazar.domain.ShoppingTotals
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LastSummary(val completedAt: Long, val totals: ShoppingTotals)

data class MainUi(
    val session: ShoppingSessionEntity? = null,
    val items: List<ShoppingItemEntity> = emptyList(),
    val totals: ShoppingTotals = ShoppingTotals.EMPTY,
    val last: LastSummary? = null,
    val settings: AppSettings = AppSettings(),
    val favorites: List<FavoriteEntity> = emptyList()
)

sealed interface EditorTarget {
    data object New : EditorTarget
    data class Edit(val item: ShoppingItemEntity) : EditorTarget
}

data class ItemDraft(
    val name: String,
    val category: String,
    val quantityMilli: Long,
    val unit: String,
    val estUnitPricePoisha: Long,
    val actualUnitPricePoisha: Long?
)

/** One-off messages shown in a snackbar. */
sealed interface UiEvent {
    data class Message(@StringRes val res: Int, val arg: String? = null) : UiEvent
    /** An item was just ticked; offer to undo. */
    data class Undo(val itemId: String, val name: String) : UiEvent
    /** A bought item came from a family request; offer to tell the requester. */
    data class TellRequester(val requestId: String, val product: String) : UiEvent
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val c = getApplication<UbBazarApp>().container
    private val gate = TapGate()

    val ui: StateFlow<MainUi> = combine(c.shopping.observeActive(), c.shopping.observeLastCompleted(), c.settings.settings, c.catalog.observeFavorites()) { active, last, settings, favs ->
        MainUi(
            session = active.session,
            items = active.items,
            totals = ShoppingTotals.compute(active.items, active.session.budgetPoisha),
            last = last?.let { LastSummary(it.session.completedAt ?: it.session.updatedAt, ShoppingTotals.compute(it.items, it.session.budgetPoisha)) },
            settings = settings,
            favorites = favs
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUi())

    private val events = Channel<UiEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    private val _editor = MutableStateFlow<EditorTarget?>(null)
    val editor: StateFlow<EditorTarget?> = _editor

    init {
        viewModelScope.launch { c.shopping.ensureActiveSession() }
    }

    private fun say(res: Int, arg: String? = null) { events.trySend(UiEvent.Message(res, arg)) }

    fun openNew() { _editor.value = EditorTarget.New }
    fun openEdit(item: ShoppingItemEntity) { _editor.value = EditorTarget.Edit(item) }
    fun closeEditor() { _editor.value = null }

    fun saveItem(draft: ItemDraft) {
        val target = _editor.value
        viewModelScope.launch {
            when (target) {
                is EditorTarget.Edit -> {
                    if (!Validation.isValidName(draft.name) || !Validation.isValidQuantity(draft.quantityMilli) ||
                        !Validation.isValidPrice(draft.estUnitPricePoisha) || !Validation.isValidPrice(draft.actualUnitPricePoisha ?: 0L)
                    ) { say(R.string.err_invalid); return@launch }
                    c.shopping.saveItem(
                        target.item.copy(
                            name = Validation.cleanName(draft.name), category = draft.category, quantityMilli = draft.quantityMilli,
                            unit = draft.unit, estUnitPricePoisha = draft.estUnitPricePoisha,
                            actualUnitPricePoisha = draft.actualUnitPricePoisha, updatedAt = System.currentTimeMillis()
                        )
                    )
                    _editor.value = null
                }
                else -> when (val r = c.shopping.addProduct(draft.name, draft.category, draft.quantityMilli, draft.unit, draft.estUnitPricePoisha)) {
                    AddResult.Added -> { _editor.value = null; say(R.string.msg_added, draft.name) }
                    is AddResult.Duplicate -> say(R.string.msg_duplicate, r.name)
                    AddResult.Invalid -> say(R.string.err_invalid)
                }
            }
        }
    }

    fun deleteItem(id: String) {
        viewModelScope.launch { c.shopping.deleteItem(id); _editor.value = null }
    }

    /** Ticks or un-ticks an item. [actualUnitPrice] (poisha) is the real price paid, when the user typed one. */
    fun setPurchased(item: ShoppingItemEntity, purchased: Boolean, actualUnitPrice: Long? = null) {
        if (!gate.allow("buy-${item.id}", System.currentTimeMillis())) return
        viewModelScope.launch {
            if (purchased && actualUnitPrice != null && Validation.isValidPrice(actualUnitPrice)) {
                c.shopping.saveItem(item.copy(actualUnitPricePoisha = actualUnitPrice, updatedAt = System.currentTimeMillis()))
            }
            c.shopping.setPurchased(item.id, purchased)
            val req = item.requestId
            if (purchased) {
                events.trySend(UiEvent.Undo(item.id, item.name))
                if (req != null) c.family.onItemPurchased(req)?.let { events.trySend(UiEvent.TellRequester(it.id, it.productName)) }
            } else if (req != null) {
                c.family.onItemUnpurchased(req)
            }
        }
    }

    fun togglePurchased(item: ShoppingItemEntity) = setPurchased(item, !item.purchased)

    fun undoPurchase(itemId: String) {
        val item = ui.value.items.firstOrNull { it.id == itemId } ?: return
        viewModelScope.launch {
            c.shopping.setPurchased(itemId, false)
            item.requestId?.let { c.family.onItemUnpurchased(it) }
        }
    }

    fun tellRequester(requestId: String) {
        viewModelScope.launch {
            val name = c.settings.current().profileName
            c.family.syncNow()
            if (name.isNotBlank()) say(R.string.msg_requester_told)
        }
    }

    fun setBudget(poisha: Long) {
        val s = ui.value.session ?: return
        if (poisha < 0 || poisha > com.ub.bazar.domain.Limits.MAX_BUDGET_POISHA) return
        viewModelScope.launch { c.shopping.setBudget(s.id, poisha) }
    }

    fun finishShopping(note: String) {
        val s = ui.value.session ?: return
        viewModelScope.launch { c.shopping.completeActiveSession(s.id, note); say(R.string.msg_finished) }
    }

    fun quickAdd(f: FavoriteEntity) {
        if (!gate.allow("fav-${f.id}", System.currentTimeMillis())) return
        viewModelScope.launch {
            when (val r = c.shopping.addProduct(f.name, f.category, f.qtyMilli, f.unit, f.pricePoisha)) {
                AddResult.Added -> say(R.string.msg_added, f.name)
                is AddResult.Duplicate -> say(R.string.msg_duplicate, r.name)
                AddResult.Invalid -> say(R.string.err_invalid)
            }
        }
    }

    fun starItem(item: ShoppingItemEntity) {
        viewModelScope.launch {
            val ok = c.catalog.saveFavorite(
                FavoriteEntity(java.util.UUID.randomUUID().toString(), item.name, item.category, item.quantityMilli, item.unit, item.estUnitPricePoisha, System.currentTimeMillis())
            )
            say(if (ok) R.string.msg_favorite_saved else R.string.err_invalid)
        }
    }

    fun removeFavorite(id: String) { viewModelScope.launch { c.catalog.removeFavorite(id) } }

    fun quickReminder() {
        viewModelScope.launch {
            val minutes = c.settings.current().quickDelayMinutes
            val ok = c.scheduler.addQuick(minutes)
            say(if (ok) R.string.msg_reminder_set else R.string.err_invalid, minutes.toString())
        }
    }

    suspend fun lastPriceFor(name: String): Long? = c.shopping.lastPrice(name)?.unitPricePoisha
}
