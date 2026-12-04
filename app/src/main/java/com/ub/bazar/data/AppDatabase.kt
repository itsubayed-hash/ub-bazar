package com.ub.bazar.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ub.bazar.domain.MigrationSql

/**
 * Version 1: Phase 1 (sessions and items).
 * Version 2: history, catalog, favorites, price history, reminders and the Family Connect tables.
 * Upgrades always go through migrations; the database is never reset to fix a schema change.
 */
@Database(
    entities = [
        ShoppingSessionEntity::class,
        ShoppingItemEntity::class,
        ShoppingHistoryEntity::class,
        CatalogProductEntity::class,
        FavoriteEntity::class,
        PriceHistoryEntity::class,
        ReminderEntity::class,
        FamilyGroupEntity::class,
        FamilyMemberEntity::class,
        ChatMessageEntity::class,
        ShoppingRequestEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun shoppingDao(): ShoppingDao
    abstract fun historyDao(): HistoryDao
    abstract fun catalogDao(): CatalogDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun reminderDao(): ReminderDao
    abstract fun familyDao(): FamilyDao
    abstract fun backupDao(): BackupDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (statement in MigrationSql.V1_TO_V2) db.execSQL(statement)
                db.execSQL(MigrationSql.BACKFILL_HISTORY)
            }
        }

        fun build(context: Context, name: String = "ub_bazar.db"): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // A brand new database starts with the built-in product catalog.
                        for (statement in MigrationSql.SEED_ON_CREATE) db.execSQL(statement)
                    }
                })
                .build()
    }
}
