package com.ub.bazar.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ub.bazar.UbBazarApp
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.data.ShoppingSessionEntity
import com.ub.bazar.domain.ShoppingTotals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** Summary of the most recently finished shopping trip. */
data class LastSummary(val completedAt: Long, val totals: ShoppingTotals)

data class MainUi(
    val session: ShoppingSessionEntity? = null,
    val items: List<ShoppingItemEntity> = emptyList(),
    val totals: ShoppingTotals = ShoppingTotals.EMPTY,
    val last: LastSummary? = null
)

sealed interface EditorTarget {
    data object New : EditorTarget
    data class Edit(val item: ShoppingItemEntity) : EditorTarget
}

/** What the editor form hands back; the ViewModel turns it into a saved item. */
data class ItemDraft(
    val name: String,
    val category: String,
    val quantityMilli: Long,
    val unit: String,
    val estUnitPricePoisha: Long,
    val actualUnitPricePoisha: Long?
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = getApplication<UbBazarApp>().repository

    val ui: StateFlow<MainUi> = combine(repo.observeActive(), repo.observeLastCompleted()) { active, last ->
            MainUi(
                session = active.session,
                items = active.items,
                totals = ShoppingTotals.compute(active.items, active.session.budgetPoisha),
                last = last?.let {
                    LastSummary(
                        completedAt = it.session.completedAt ?: it.session.updatedAt,
                        totals = ShoppingTotals.compute(it.items, it.session.budgetPoisha)
                    )
                }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUi())

    private val _editor = MutableStateFlow<EditorTarget?>(null)
    val editor: StateFlow<EditorTarget?> = _editor

    init {
        viewModelScope.launch { repo.ensureActiveSession() }
    }

    fun openNew() { _editor.value = EditorTarget.New }
    fun openEdit(item: ShoppingItemEntity) { _editor.value = EditorTarget.Edit(item) }
    fun closeEditor() { _editor.value = null }

    fun saveItem(draft: ItemDraft) {
        val target = _editor.value
        val session = ui.value.session ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val entity = when (target) {
                is EditorTarget.Edit -> target.item.copy(
                    name = draft.name,
                    category = draft.category,
                    quantityMilli = draft.quantityMilli,
                    unit = draft.unit,
                    estUnitPricePoisha = draft.estUnitPricePoisha,
                    actualUnitPricePoisha = draft.actualUnitPricePoisha,
                    updatedAt = now
                )
                else -> ShoppingItemEntity(
                    id = UUID.randomUUID().toString(),
                    sessionId = session.id,
                    name = draft.name,
                    category = draft.category,
                    quantityMilli = draft.quantityMilli,
                    unit = draft.unit,
                    estUnitPricePoisha = draft.estUnitPricePoisha,
                    actualUnitPricePoisha = draft.actualUnitPricePoisha,
                    purchased = false,
                    createdAt = now,
                    updatedAt = now
                )
            }
            repo.upsertItem(entity)
            _editor.value = null
        }
    }

    fun deleteItem(id: String) {
        viewModelScope.launch {
            repo.deleteItem(id)
            _editor.value = null
        }
    }

    fun togglePurchased(item: ShoppingItemEntity) {
        viewModelScope.launch { repo.setPurchased(item.id, !item.purchased) }
    }

    fun setBudget(poisha: Long) {
        val session = ui.value.session ?: return
        viewModelScope.launch { repo.setBudget(session.id, poisha) }
    }

    fun finishShopping() {
        val session = ui.value.session ?: return
        viewModelScope.launch { repo.completeActiveSession(session.id) }
    }
}
