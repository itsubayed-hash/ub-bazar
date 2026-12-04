package com.ub.bazar.domain

/**
 * Plain SQL for database migrations, kept free of Android types so it can be tested on any computer.
 * The Room Migration objects in data/AppDatabase.kt only run these statements.
 */
object MigrationSql {

    val V1_TO_V2: List<String> = listOf(
        "ALTER TABLE shopping_sessions ADD COLUMN note TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE shopping_items ADD COLUMN requestId TEXT",
        "CREATE INDEX IF NOT EXISTS index_shopping_items_requestId ON shopping_items (requestId)",

        "CREATE TABLE IF NOT EXISTS shopping_history (" +
            "sessionId TEXT NOT NULL, completedAt INTEGER NOT NULL, budgetPoisha INTEGER NOT NULL, " +
            "estimatedPoisha INTEGER NOT NULL, spentPoisha INTEGER NOT NULL, totalItems INTEGER NOT NULL, " +
            "purchasedItems INTEGER NOT NULL, PRIMARY KEY(sessionId), " +
            "FOREIGN KEY(sessionId) REFERENCES shopping_sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        "CREATE INDEX IF NOT EXISTS index_shopping_history_completedAt ON shopping_history (completedAt)",

        "CREATE TABLE IF NOT EXISTS product_catalog (" +
            "id TEXT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, defaultQtyMilli INTEGER NOT NULL, " +
            "defaultUnit TEXT NOT NULL, defaultPricePoisha INTEGER NOT NULL, seasons INTEGER NOT NULL, " +
            "isCustom INTEGER NOT NULL, sortOrder INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))",
        "CREATE UNIQUE INDEX IF NOT EXISTS index_product_catalog_name_category ON product_catalog (name, category)",
        "CREATE INDEX IF NOT EXISTS index_product_catalog_category ON product_catalog (category)",

        "CREATE TABLE IF NOT EXISTS favorite_items (" +
            "id TEXT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, qtyMilli INTEGER NOT NULL, " +
            "unit TEXT NOT NULL, pricePoisha INTEGER NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(id))",
        "CREATE UNIQUE INDEX IF NOT EXISTS index_favorite_items_name ON favorite_items (name)",

        "CREATE TABLE IF NOT EXISTS price_history (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, unit TEXT NOT NULL, " +
            "unitPricePoisha INTEGER NOT NULL, recordedAt INTEGER NOT NULL, sessionId TEXT NOT NULL)",
        "CREATE INDEX IF NOT EXISTS index_price_history_name ON price_history (name)",

        "CREATE TABLE IF NOT EXISTS reminders (" +
            "id TEXT NOT NULL, type TEXT NOT NULL, label TEXT NOT NULL, triggerAt INTEGER NOT NULL, " +
            "hour INTEGER NOT NULL, minute INTEGER NOT NULL, daysMask INTEGER NOT NULL, delayMinutes INTEGER NOT NULL, " +
            "enabled INTEGER NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(id))",
        "CREATE INDEX IF NOT EXISTS index_reminders_type ON reminders (type)",

        "CREATE TABLE IF NOT EXISTS family_groups (" +
            "id TEXT NOT NULL, name TEXT NOT NULL, ownerUid TEXT NOT NULL, inviteCode TEXT NOT NULL, " +
            "inviteExpiresAt INTEGER NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(id))",

        "CREATE TABLE IF NOT EXISTS family_members (" +
            "id TEXT NOT NULL, groupId TEXT NOT NULL, uid TEXT NOT NULL, name TEXT NOT NULL, " +
            "role TEXT NOT NULL, joinedAt INTEGER NOT NULL, PRIMARY KEY(id))",
        "CREATE UNIQUE INDEX IF NOT EXISTS index_family_members_groupId_uid ON family_members (groupId, uid)",

        "CREATE TABLE IF NOT EXISTS chat_messages (" +
            "id TEXT NOT NULL, groupId TEXT NOT NULL, senderUid TEXT NOT NULL, senderName TEXT NOT NULL, " +
            "text TEXT NOT NULL, createdAt INTEGER NOT NULL, replyToId TEXT, kind TEXT NOT NULL, requestId TEXT, " +
            "syncState TEXT NOT NULL, attempts INTEGER NOT NULL, lastError TEXT, PRIMARY KEY(id))",
        "CREATE INDEX IF NOT EXISTS index_chat_messages_groupId_createdAt ON chat_messages (groupId, createdAt)",
        "CREATE INDEX IF NOT EXISTS index_chat_messages_syncState ON chat_messages (syncState)",

        "CREATE TABLE IF NOT EXISTS shopping_requests (" +
            "id TEXT NOT NULL, groupId TEXT NOT NULL, requesterUid TEXT NOT NULL, requesterName TEXT NOT NULL, " +
            "productName TEXT NOT NULL, quantityMilli INTEGER NOT NULL, unit TEXT NOT NULL, note TEXT NOT NULL, " +
            "status TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, syncState TEXT NOT NULL, " +
            "attempts INTEGER NOT NULL, addedItemId TEXT, lastError TEXT, PRIMARY KEY(id))",
        "CREATE INDEX IF NOT EXISTS index_shopping_requests_groupId ON shopping_requests (groupId)",
        "CREATE INDEX IF NOT EXISTS index_shopping_requests_status ON shopping_requests (status)",
        "CREATE INDEX IF NOT EXISTS index_shopping_requests_syncState ON shopping_requests (syncState)"
    ) + CatalogSeed.insertStatements()

    /** Old completed sessions (from version 1) get a history snapshot so they appear in the History tab. */
    val BACKFILL_HISTORY: String =
        "INSERT OR IGNORE INTO shopping_history " +
            "(sessionId, completedAt, budgetPoisha, estimatedPoisha, spentPoisha, totalItems, purchasedItems) " +
            "SELECT s.id, COALESCE(s.completedAt, s.updatedAt), s.budgetPoisha, " +
            "COALESCE((SELECT SUM((i.estUnitPricePoisha * i.quantityMilli + 500) / 1000) FROM shopping_items i WHERE i.sessionId = s.id), 0), " +
            "COALESCE((SELECT SUM((COALESCE(i.actualUnitPricePoisha, i.estUnitPricePoisha) * i.quantityMilli + 500) / 1000) " +
            "FROM shopping_items i WHERE i.sessionId = s.id AND i.purchased = 1), 0), " +
            "(SELECT COUNT(*) FROM shopping_items i WHERE i.sessionId = s.id), " +
            "(SELECT COUNT(*) FROM shopping_items i WHERE i.sessionId = s.id AND i.purchased = 1) " +
            "FROM shopping_sessions s WHERE s.status = 'COMPLETED'"

    /** SQL run once when a brand new database file is created. */
    val SEED_ON_CREATE: List<String> = CatalogSeed.insertStatements()
}
