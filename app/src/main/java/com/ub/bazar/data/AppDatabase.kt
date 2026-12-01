package com.ub.bazar.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Version 1. Later phases add tables through proper migrations;
 * we never use destructive resets, so the user's data is kept.
 */
@Database(
    entities = [ShoppingSessionEntity::class, ShoppingItemEntity::class],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun shoppingDao(): ShoppingDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "ub_bazar.db")
                .build()
    }
}
