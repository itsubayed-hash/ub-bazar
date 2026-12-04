package com.ub.bazar.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.ub.bazar.domain.BackupData
import com.ub.bazar.domain.CatalogSeed

@Dao
abstract class BackupDao {

    @Query("SELECT * FROM shopping_sessions") abstract suspend fun sessions(): List<ShoppingSessionEntity>
    @Query("SELECT * FROM shopping_items") abstract suspend fun items(): List<ShoppingItemEntity>
    @Query("SELECT * FROM shopping_history") abstract suspend fun history(): List<ShoppingHistoryEntity>
    @Query("SELECT * FROM product_catalog") abstract suspend fun catalog(): List<CatalogProductEntity>
    @Query("SELECT * FROM favorite_items") abstract suspend fun favorites(): List<FavoriteEntity>
    @Query("SELECT * FROM price_history") abstract suspend fun prices(): List<PriceHistoryEntity>
    @Query("SELECT * FROM reminders") abstract suspend fun reminders(): List<ReminderEntity>

    // Deleting sessions also removes their items and history (foreign key cascade).
    @Query("DELETE FROM shopping_sessions") abstract suspend fun deleteSessions()
    @Query("DELETE FROM product_catalog") abstract suspend fun deleteCatalog()
    @Query("DELETE FROM favorite_items") abstract suspend fun deleteFavorites()
    @Query("DELETE FROM price_history") abstract suspend fun deletePrices()
    @Query("DELETE FROM reminders") abstract suspend fun deleteReminders()

    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertSessions(list: List<ShoppingSessionEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertItems(list: List<ShoppingItemEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertHistory(list: List<ShoppingHistoryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertCatalog(list: List<CatalogProductEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertFavorites(list: List<FavoriteEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertPrices(list: List<PriceHistoryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertReminders(list: List<ReminderEntity>)

    /** Replaces all personal data with the backup in ONE transaction: either everything is restored or nothing changes. */
    @Transaction
    open suspend fun replaceAll(data: BackupData) {
        deleteAllPersonal()
        insertSessions(data.sessions)
        insertItems(data.items)
        insertHistory(data.history)
        insertCatalog(data.catalog)
        insertFavorites(data.favorites)
        if (data.prices.isNotEmpty()) insertPrices(data.prices)
        insertReminders(data.reminders)
    }

    /** Deletes personal shopping data and puts the built-in catalog back. Family data is handled by FamilyDao. */
    @Transaction
    open suspend fun wipePersonal() {
        deleteAllPersonal()
        insertCatalog(CatalogSeed.products())
    }

    open suspend fun deleteAllPersonal() {
        deleteSessions()
        deleteCatalog()
        deleteFavorites()
        deletePrices()
        deleteReminders()
    }
}
