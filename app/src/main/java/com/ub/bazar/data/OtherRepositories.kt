package com.ub.bazar.data

import androidx.room.withTransaction
import com.ub.bazar.domain.BackupCodec
import com.ub.bazar.domain.BackupData
import com.ub.bazar.domain.CsvExport
import com.ub.bazar.domain.Limits
import com.ub.bazar.domain.Validation
import kotlinx.coroutines.flow.Flow
import java.time.ZoneId
import java.util.UUID

class CatalogRepository(private val db: AppDatabase) {
    private val catalog = db.catalogDao()
    private val favorites = db.favoriteDao()

    fun observeCatalog(): Flow<List<CatalogProductEntity>> = catalog.observeAll()
    fun observeFavorites(): Flow<List<FavoriteEntity>> = favorites.observeAll()

    /** Returns false when the name is invalid or already exists in that category. */
    suspend fun addProduct(name: String, category: String, qtyMilli: Long, unit: String, pricePoisha: Long, seasons: Int): Boolean {
        if (!Validation.isValidName(name) || !Validation.isValidQuantity(qtyMilli) || !Validation.isValidPrice(pricePoisha)) return false
        val clean = Validation.cleanName(name)
        val duplicate = catalog.findByName(clean)
        if (duplicate != null && duplicate.category == category) return false
        catalog.upsert(
            CatalogProductEntity(
                id = UUID.randomUUID().toString(), name = clean, category = category, defaultQtyMilli = qtyMilli,
                defaultUnit = unit, defaultPricePoisha = pricePoisha, seasons = seasons, isCustom = true,
                sortOrder = catalog.maxSortOrder() + 1, updatedAt = System.currentTimeMillis()
            )
        )
        return true
    }

    /** Renames or edits a product. If it is a favorite its name is kept in step. */
    suspend fun updateProduct(product: CatalogProductEntity, newName: String): Boolean {
        if (!Validation.isValidName(newName) || !Validation.isValidQuantity(product.defaultQtyMilli) ||
            !Validation.isValidPrice(product.defaultPricePoisha)
        ) return false
        val clean = Validation.cleanName(newName)
        val clash = catalog.findByName(clean)
        if (clash != null && clash.id != product.id && clash.category == product.category) return false
        val oldFavorite = favorites.findByName(product.name)
        catalog.upsert(product.copy(name = clean, updatedAt = System.currentTimeMillis()))
        if (oldFavorite != null && !oldFavorite.name.equals(clean, ignoreCase = true)) {
            favorites.delete(oldFavorite.id)
            favorites.upsert(oldFavorite.copy(name = clean))
        }
        return true
    }

    suspend fun removeProduct(id: String) = catalog.delete(id)

    suspend fun isFavorite(name: String): Boolean = favorites.findByName(name) != null

    suspend fun setFavorite(product: CatalogProductEntity, favorite: Boolean) {
        if (favorite) {
            if (favorites.findByName(product.name) == null) {
                favorites.upsert(
                    FavoriteEntity(
                        id = UUID.randomUUID().toString(), name = product.name, category = product.category,
                        qtyMilli = product.defaultQtyMilli, unit = product.defaultUnit,
                        pricePoisha = product.defaultPricePoisha, createdAt = System.currentTimeMillis()
                    )
                )
            }
        } else {
            favorites.deleteByName(product.name)
        }
    }

    /** Saves a favorite directly (used when a shopping item is starred). */
    suspend fun saveFavorite(f: FavoriteEntity): Boolean {
        if (!Validation.isValidName(f.name) || !Validation.isValidQuantity(f.qtyMilli) || !Validation.isValidPrice(f.pricePoisha)) return false
        val existing = favorites.findByName(f.name)
        favorites.upsert(f.copy(id = existing?.id ?: f.id, name = Validation.cleanName(f.name)))
        return true
    }

    suspend fun removeFavorite(id: String) = favorites.delete(id)
}

class HistoryRepository(private val db: AppDatabase) {
    private val dao = db.historyDao()

    fun observeRows(): Flow<List<HistoryRow>> = dao.observeRows()
    fun observeSummary(id: String): Flow<ShoppingHistoryEntity?> = dao.observeOne(id)
    fun observeSession(id: String): Flow<ShoppingSessionEntity?> = dao.observeSession(id)
    fun observeItems(id: String): Flow<List<ShoppingItemEntity>> = dao.observeItems(id)

    /** Ids of finished lists that contain a product whose name contains [query]. */
    suspend fun sessionsWithProduct(query: String): Set<String> {
        val q = query.trim()
        if (q.isEmpty()) return emptySet()
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return dao.sessionIdsWithProduct(escaped).toSet()
    }

    suspend fun saveNote(sessionId: String, note: String) =
        dao.setNote(sessionId, note.trim().take(Limits.MAX_NOTE), System.currentTimeMillis())

    fun observePrices(name: String): Flow<List<PriceHistoryEntity>> = dao.observePrices(name)

    suspend fun csv(zone: ZoneId = ZoneId.systemDefault()): String {
        val rows = dao.completedSessions().map { it to dao.getItems(it.id) }
        return CsvExport.history(rows, zone)
    }
}

class ReminderRepository(private val db: AppDatabase) {
    private val dao = db.reminderDao()

    fun observeAll(): Flow<List<ReminderEntity>> = dao.observeAll()
    fun observe(id: String): Flow<ReminderEntity?> = dao.observe(id)
    suspend fun get(id: String): ReminderEntity? = dao.get(id)
    suspend fun enabled(): List<ReminderEntity> = dao.enabled()
    suspend fun save(reminder: ReminderEntity) = dao.upsert(reminder)
    suspend fun delete(id: String) = dao.delete(id)
}

sealed interface RestoreResult {
    data class Done(val sessions: Int, val items: Int) : RestoreResult
}

class BackupRepository(private val db: AppDatabase, private val settings: SettingsRepository) {
    private val dao = db.backupDao()

    suspend fun export(): String {
        val data = BackupData(
            createdAt = System.currentTimeMillis(),
            sessions = dao.sessions(), items = dao.items(), history = dao.history(), catalog = dao.catalog(),
            favorites = dao.favorites(), prices = dao.prices(), reminders = dao.reminders(),
            settings = settings.toBackup()
        )
        return BackupCodec.encode(data)
    }

    /** Throws BackupException for a bad file before anything is changed. */
    fun validate(text: String): BackupData = BackupCodec.decode(text)

    suspend fun restore(data: BackupData): RestoreResult {
        db.withTransaction { dao.replaceAll(data) }
        settings.applyBackup(data.settings)
        return RestoreResult.Done(data.sessions.size, data.items.size)
    }

    /** Deletes all personal shopping data and restores the built-in catalog. */
    suspend fun wipePersonal() {
        db.withTransaction { dao.wipePersonal() }
    }
}
