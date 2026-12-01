package com.ub.bazar.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ShoppingDao {

    @Query("SELECT * FROM shopping_sessions WHERE status = 'ACTIVE' ORDER BY createdAt DESC LIMIT 1")
    abstract fun observeActiveSession(): Flow<ShoppingSessionEntity?>

    @Query("SELECT * FROM shopping_sessions WHERE status = 'ACTIVE' ORDER BY createdAt DESC LIMIT 1")
    abstract suspend fun getActiveSession(): ShoppingSessionEntity?

    @Query("SELECT * FROM shopping_sessions WHERE status = 'COMPLETED' ORDER BY completedAt DESC LIMIT 1")
    abstract fun observeLastCompletedSession(): Flow<ShoppingSessionEntity?>

    @Insert
    abstract suspend fun insertSession(session: ShoppingSessionEntity)

    @Query("SELECT * FROM shopping_items WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    abstract fun observeItems(sessionId: String): Flow<List<ShoppingItemEntity>>

    @Upsert
    abstract suspend fun upsertItem(item: ShoppingItemEntity)

    @Query("DELETE FROM shopping_items WHERE id = :id")
    abstract suspend fun deleteItem(id: String)

    @Query("UPDATE shopping_items SET purchased = :purchased, updatedAt = :now WHERE id = :id")
    abstract suspend fun setPurchased(id: String, purchased: Boolean, now: Long)

    @Query("UPDATE shopping_sessions SET budgetPoisha = :budget, updatedAt = :now WHERE id = :id")
    abstract suspend fun setBudget(id: String, budget: Long, now: Long)

    @Query("UPDATE shopping_sessions SET status = 'COMPLETED', completedAt = :now, updatedAt = :now WHERE id = :id")
    abstract suspend fun markCompleted(id: String, now: Long)

    @Transaction
    open suspend fun ensureActiveSession(newSession: ShoppingSessionEntity) {
        if (getActiveSession() == null) insertSession(newSession)
    }

    @Transaction
    open suspend fun completeAndStartNew(id: String, now: Long, newSession: ShoppingSessionEntity) {
        markCompleted(id, now)
        insertSession(newSession)
    }
}
