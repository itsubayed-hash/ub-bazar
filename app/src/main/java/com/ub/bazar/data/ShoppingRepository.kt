package com.ub.bazar.data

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

/** A finished shopping trip, read-only. */
data class CompletedList(
    val session: ShoppingSessionEntity,
    val items: List<ShoppingItemEntity>
)

class ShoppingRepository(private val dao: ShoppingDao) {

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeLastCompleted(): Flow<CompletedList?> =
        dao.observeLastCompletedSession().flatMapLatest { session ->
            if (session == null) flowOf<CompletedList?>(null)
            else dao.observeItems(session.id).map { items -> CompletedList(session, items) }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeActive(): Flow<ActiveList> =
        dao.observeActiveSession()
            .filterNotNull()
            .flatMapLatest { session ->
                dao.observeItems(session.id).map { items -> ActiveList(session, items) }
            }

    suspend fun ensureActiveSession() = dao.ensureActiveSession(newSession())

    suspend fun upsertItem(item: ShoppingItemEntity) = dao.upsertItem(item)

    suspend fun deleteItem(id: String) = dao.deleteItem(id)

    suspend fun setPurchased(id: String, purchased: Boolean) =
        dao.setPurchased(id, purchased, System.currentTimeMillis())

    suspend fun setBudget(sessionId: String, budgetPoisha: Long) =
        dao.setBudget(sessionId, budgetPoisha, System.currentTimeMillis())

    /** Saves the current list as completed and starts a fresh empty one. */
    suspend fun completeActiveSession(sessionId: String) =
        dao.completeAndStartNew(sessionId, System.currentTimeMillis(), newSession())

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
