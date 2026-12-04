package com.ub.bazar.data

import com.ub.bazar.domain.HistoryBuilder
import com.ub.bazar.domain.Validation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.UUID

data class ActiveList(
    val session: ShoppingSessionEntity,
    val items: List<ShoppingItemEntity>
)

/** A finished trip, read-only. */
data class CompletedList(
    val session: ShoppingSessionEntity,
    val items: List<ShoppingItemEntity>
)

sealed interface AddResult {
    data object Added : AddResult
    /** An unbought product with the same name is already on the list. */
    data class Duplicate(val name: String) : AddResult
    data object Invalid : AddResult
}

class ShoppingRepository(private val db: AppDatabase) {

    private val dao = db.shoppingDao()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeActive(): Flow<ActiveList> =
        dao.observeActiveSession()
            .filterNotNull()
            .flatMapLatest { session ->
                dao.observeItems(session.id).map { items -> ActiveList(session, items) }
            }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeLastCompleted(): Flow<CompletedList?> =
        dao.observeLastCompletedSession().flatMapLatest { session ->
            if (session == null) flowOf<CompletedList?>(null)
            else dao.observeItems(session.id).map { items -> CompletedList(session, items) }
        }

    suspend fun ensureActiveSession() = dao.ensureActiveSession(newSession())

    suspend fun activeSession(): ShoppingSessionEntity {
        ensureActiveSession()
        return dao.getActiveSession()!!
    }

    suspend fun saveItem(item: ShoppingItemEntity) = dao.upsertItem(item)

    suspend fun deleteItem(id: String) = dao.deleteItem(id)

    suspend fun setPurchased(id: String, purchased: Boolean) =
        dao.setPurchased(id, purchased, System.currentTimeMillis())

    suspend fun setBudget(sessionId: String, budgetPoisha: Long) =
        dao.setBudget(sessionId, budgetPoisha, System.currentTimeMillis())

    /** Saves the active list into history and starts a fresh empty one. Safe to call twice. */
    suspend fun completeActiveSession(sessionId: String, note: String = "") =
        dao.completeAndStartNew(sessionId, System.currentTimeMillis(), note.trim().take(200), newSession())

    /** Adds a product to the active list unless an unbought one with the same name is already there. */
    suspend fun addProduct(
        name: String,
        category: String,
        quantityMilli: Long,
        unit: String,
        estPricePoisha: Long
    ): AddResult {
        if (!Validation.isValidName(name) || !Validation.isValidQuantity(quantityMilli) || !Validation.isValidPrice(estPricePoisha)) {
            return AddResult.Invalid
        }
        val session = activeSession()
        val clean = Validation.cleanName(name)
        val existing = dao.getItems(session.id)
        if (existing.any { !it.purchased && it.name.equals(clean, ignoreCase = true) }) return AddResult.Duplicate(clean)
        val now = System.currentTimeMillis()
        dao.upsertItem(
            ShoppingItemEntity(
                id = UUID.randomUUID().toString(), sessionId = session.id, name = clean, category = category,
                quantityMilli = quantityMilli, unit = unit, estUnitPricePoisha = estPricePoisha,
                actualUnitPricePoisha = null, purchased = false, createdAt = now, updatedAt = now
            )
        )
        return AddResult.Added
    }

    suspend fun itemsOfActive(): List<ShoppingItemEntity> = dao.getItems(activeSession().id)

    /** Copies the products of a finished list into the active list as new, unbought items. The original is not changed. */
    suspend fun copyFromSession(sourceSessionId: String): Int {
        val source = dao.getItems(sourceSessionId)
        val active = activeSession()
        val existing = dao.getItems(active.id).filter { !it.purchased }.map { it.name }.toSet()
        val copies = HistoryBuilder.copyItems(source, active.id, existing, { UUID.randomUUID().toString() }, System.currentTimeMillis())
        if (copies.isNotEmpty()) dao.insertItems(copies)
        return copies.size
    }

    suspend fun lastPrice(name: String): PriceHistoryEntity? = dao.lastPrice(Validation.cleanName(name))

    private fun newSession(): ShoppingSessionEntity {
        val now = System.currentTimeMillis()
        return ShoppingSessionEntity(
            id = UUID.randomUUID().toString(),
            title = "আজকের বাজার",
            budgetPoisha = 0L,
            status = SessionStatus.ACTIVE,
            createdAt = now,
            updatedAt = now
        )
    }
}
