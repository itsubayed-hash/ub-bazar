package com.ub.bazar.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object SessionStatus {
    const val ACTIVE = "ACTIVE"
    const val COMPLETED = "COMPLETED"
}

/** One shopping trip. Exactly one session is ACTIVE at a time. Money is stored in poisha (1 taka = 100 poisha). */
@Entity(tableName = "shopping_sessions", indices = [Index("status")])
data class ShoppingSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    /** 0 means "no budget set". */
    val budgetPoisha: Long,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val completedAt: Long? = null
)

/**
 * One product in a session.
 * quantityMilli: quantity x 1000 (1 kg = 1000, a poya of 0.25 kg = 250).
 * Prices are per one [unit], in poisha.
 */
@Entity(
    tableName = "shopping_items",
    foreignKeys = [
        ForeignKey(
            entity = ShoppingSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ShoppingItemEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val name: String,
    val category: String,
    val quantityMilli: Long,
    val unit: String,
    val estUnitPricePoisha: Long,
    /** null until the user enters the real price. */
    val actualUnitPricePoisha: Long?,
    val purchased: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)
