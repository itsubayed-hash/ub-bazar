package com.ub.bazar.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.ub.bazar.domain.HistoryBuilder
import kotlinx.coroutines.flow.Flow

/** A finished trip as shown in the History list: the saved totals plus the optional note. */
data class HistoryRow(
    @Embedded val history: ShoppingHistoryEntity,
    val note: String
)

@Dao
abstract class ShoppingDao {

    @Query("SELECT * FROM shopping_sessions WHERE status = 'ACTIVE' ORDER BY createdAt DESC LIMIT 1")
    abstract fun observeActiveSession(): Flow<ShoppingSessionEntity?>

    @Query("SELECT * FROM shopping_sessions WHERE status = 'ACTIVE' ORDER BY createdAt DESC LIMIT 1")
    abstract suspend fun getActiveSession(): ShoppingSessionEntity?

    @Query("SELECT * FROM shopping_sessions WHERE id = :id")
    abstract suspend fun getSession(id: String): ShoppingSessionEntity?

    @Query("SELECT * FROM shopping_sessions WHERE status = 'COMPLETED' ORDER BY completedAt DESC LIMIT 1")
    abstract fun observeLastCompletedSession(): Flow<ShoppingSessionEntity?>

    @Insert
    abstract suspend fun insertSession(session: ShoppingSessionEntity)

    @Query("SELECT * FROM shopping_items WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    abstract fun observeItems(sessionId: String): Flow<List<ShoppingItemEntity>>

    @Query("SELECT * FROM shopping_items WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    abstract suspend fun getItems(sessionId: String): List<ShoppingItemEntity>

    @Upsert
    abstract suspend fun upsertItem(item: ShoppingItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertItems(items: List<ShoppingItemEntity>)

    @Query("DELETE FROM shopping_items WHERE id = :id")
    abstract suspend fun deleteItem(id: String)

    /** Explicit true/false (not a toggle), so a repeated tap or retry can never flip the state twice. */
    @Query("UPDATE shopping_items SET purchased = :purchased, updatedAt = :now WHERE id = :id")
    abstract suspend fun setPurchased(id: String, purchased: Boolean, now: Long)

    @Query("UPDATE shopping_sessions SET budgetPoisha = :budget, updatedAt = :now WHERE id = :id")
    abstract suspend fun setBudget(id: String, budget: Long, now: Long)

    @Query("UPDATE shopping_sessions SET status = 'COMPLETED', completedAt = :now, updatedAt = :now, note = :note WHERE id = :id")
    abstract suspend fun markCompleted(id: String, now: Long, note: String)

    @Upsert
    abstract suspend fun upsertHistory(history: ShoppingHistoryEntity)

    @Insert
    abstract suspend fun insertPrices(prices: List<PriceHistoryEntity>)

    @Query("SELECT * FROM price_history WHERE name = :name ORDER BY recordedAt DESC, id DESC LIMIT 1")
    abstract suspend fun lastPrice(name: String): PriceHistoryEntity?

    @Transaction
    open suspend fun ensureActiveSession(newSession: ShoppingSessionEntity) {
        if (getActiveSession() == null) insertSession(newSession)
    }

    /**
     * Finishes the active list: saves the history snapshot and price history, marks the list completed and
     * opens a new empty list, all in one transaction. Calling it twice for the same list does nothing the second time.
     */
    @Transaction
    open suspend fun completeAndStartNew(id: String, now: Long, note: String, newSession: ShoppingSessionEntity) {
        val session = getSession(id) ?: return
        if (session.status != SessionStatus.ACTIVE) return
        val items = getItems(id)
        upsertHistory(HistoryBuilder.build(session, items, now))
        val prices = HistoryBuilder.priceRecords(session, items, now)
        if (prices.isNotEmpty()) insertPrices(prices)
        markCompleted(id, now, note)
        insertSession(newSession)
    }
}

@Dao
interface HistoryDao {

    @Query(
        "SELECT h.*, s.note AS note FROM shopping_history h " +
            "JOIN shopping_sessions s ON s.id = h.sessionId ORDER BY h.completedAt DESC"
    )
    fun observeRows(): Flow<List<HistoryRow>>

    @Query("SELECT * FROM shopping_history WHERE sessionId = :id")
    fun observeOne(id: String): Flow<ShoppingHistoryEntity?>

    @Query("SELECT * FROM shopping_sessions WHERE id = :id")
    fun observeSession(id: String): Flow<ShoppingSessionEntity?>

    @Query("SELECT * FROM shopping_items WHERE sessionId = :id ORDER BY purchased DESC, createdAt ASC")
    fun observeItems(id: String): Flow<List<ShoppingItemEntity>>

    @Query("SELECT * FROM shopping_items WHERE sessionId = :id ORDER BY createdAt ASC")
    suspend fun getItems(id: String): List<ShoppingItemEntity>

    @Query("SELECT DISTINCT sessionId FROM shopping_items WHERE name LIKE '%' || :q || '%' ESCAPE '\\'")
    suspend fun sessionIdsWithProduct(q: String): List<String>

    @Query("UPDATE shopping_sessions SET note = :note, updatedAt = :now WHERE id = :id")
    suspend fun setNote(id: String, note: String, now: Long)

    @Query("SELECT s.* FROM shopping_sessions s WHERE s.status = 'COMPLETED' ORDER BY s.completedAt DESC")
    suspend fun completedSessions(): List<ShoppingSessionEntity>

    @Query("SELECT * FROM price_history WHERE name = :name ORDER BY recordedAt DESC LIMIT 30")
    fun observePrices(name: String): Flow<List<PriceHistoryEntity>>
}

@Dao
interface CatalogDao {
    @Query("SELECT * FROM product_catalog ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<CatalogProductEntity>>

    @Query("SELECT * FROM product_catalog WHERE id = :id")
    suspend fun get(id: String): CatalogProductEntity?

    @Query("SELECT * FROM product_catalog WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): CatalogProductEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM product_catalog")
    suspend fun maxSortOrder(): Int

    @Upsert
    suspend fun upsert(product: CatalogProductEntity)

    @Query("DELETE FROM product_catalog WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorite_items ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorite_items WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): FavoriteEntity?

    @Upsert
    suspend fun upsert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorite_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM favorite_items WHERE name = :name COLLATE NOCASE")
    suspend fun deleteByName(name: String)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun get(id: String): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE id = :id")
    fun observe(id: String): Flow<ReminderEntity?>

    @Query("SELECT * FROM reminders WHERE enabled = 1")
    suspend fun enabled(): List<ReminderEntity>

    @Query("SELECT * FROM reminders")
    suspend fun all(): List<ReminderEntity>

    @Upsert
    suspend fun upsert(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
abstract class FamilyDao {

    @Query("SELECT * FROM family_groups LIMIT 1")
    abstract fun observeGroup(): Flow<FamilyGroupEntity?>

    @Query("SELECT * FROM family_groups LIMIT 1")
    abstract suspend fun getGroup(): FamilyGroupEntity?

    @Upsert
    abstract suspend fun upsertGroup(group: FamilyGroupEntity)

    @Query("SELECT * FROM family_members WHERE groupId = :groupId ORDER BY joinedAt ASC")
    abstract fun observeMembers(groupId: String): Flow<List<FamilyMemberEntity>>

    @Query("SELECT * FROM family_members WHERE groupId = :groupId ORDER BY joinedAt ASC")
    abstract suspend fun getMembers(groupId: String): List<FamilyMemberEntity>

    @Query("DELETE FROM family_members WHERE groupId = :groupId")
    abstract suspend fun deleteMembers(groupId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertMembers(members: List<FamilyMemberEntity>)

    @Transaction
    open suspend fun replaceMembers(groupId: String, members: List<FamilyMemberEntity>) {
        deleteMembers(groupId)
        insertMembers(members)
    }

    // ---- messages
    @Query("SELECT * FROM chat_messages WHERE groupId = :groupId ORDER BY createdAt ASC, id ASC")
    abstract fun observeMessages(groupId: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertMessagesIgnore(messages: List<ChatMessageEntity>): List<Long>

    @Query("SELECT * FROM chat_messages WHERE syncState = 'PENDING' ORDER BY createdAt ASC")
    abstract suspend fun pendingMessages(): List<ChatMessageEntity>

    @Query("UPDATE chat_messages SET syncState = :state, attempts = :attempts, lastError = :error WHERE id = :id")
    abstract suspend fun setMessageSync(id: String, state: String, attempts: Int, error: String?)

    /** Failed messages go back to the queue when the user taps "retry". */
    @Query("UPDATE chat_messages SET syncState = 'PENDING', attempts = 0, lastError = NULL WHERE syncState = 'FAILED'")
    abstract suspend fun retryFailedMessages()

    @Query("SELECT COUNT(*) FROM chat_messages WHERE groupId = :groupId AND createdAt > :after AND senderUid != :me")
    abstract fun observeUnread(groupId: String, after: Long, me: String): Flow<Int>

    // ---- requests
    @Query("SELECT * FROM shopping_requests WHERE groupId = :groupId ORDER BY createdAt DESC")
    abstract fun observeRequests(groupId: String): Flow<List<ShoppingRequestEntity>>

    @Query("SELECT * FROM shopping_requests WHERE id = :id")
    abstract suspend fun getRequest(id: String): ShoppingRequestEntity?

    @Upsert
    abstract suspend fun upsertRequest(request: ShoppingRequestEntity)

    @Query("SELECT * FROM shopping_requests WHERE syncState = 'PENDING' ORDER BY updatedAt ASC")
    abstract suspend fun pendingRequests(): List<ShoppingRequestEntity>

    @Query("UPDATE shopping_requests SET syncState = :state, attempts = :attempts, lastError = :error WHERE id = :id")
    abstract suspend fun setRequestSync(id: String, state: String, attempts: Int, error: String?)

    @Query("UPDATE shopping_requests SET status = :status, updatedAt = :now, syncState = 'PENDING', attempts = 0, lastError = NULL WHERE id = :id")
    abstract suspend fun setRequestStatus(id: String, status: String, now: Long)

    @Query("UPDATE shopping_requests SET addedItemId = :itemId WHERE id = :id")
    abstract suspend fun setRequestItem(id: String, itemId: String?)

    @Query("DELETE FROM family_groups")
    abstract suspend fun deleteGroups()

    @Query("DELETE FROM family_members")
    abstract suspend fun deleteAllMembers()

    @Query("DELETE FROM chat_messages")
    abstract suspend fun deleteAllMessages()

    @Query("DELETE FROM shopping_requests")
    abstract suspend fun deleteAllRequests()

    /** Removes everything about the family group from this phone. Personal shopping data is not touched. */
    @Transaction
    open suspend fun wipeFamily() {
        deleteGroups()
        deleteAllMembers()
        deleteAllMessages()
        deleteAllRequests()
    }
}
