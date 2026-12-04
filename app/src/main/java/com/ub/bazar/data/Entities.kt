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
    val completedAt: Long? = null,
    /** Optional note, mostly used for finished trips. */
    val note: String = ""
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
    indices = [Index("sessionId"), Index("requestId")]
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
    val updatedAt: Long,
    /** Set when the item was created from a family shopping request; used to stop duplicate adds. */
    val requestId: String? = null
)

/** Snapshot written once when a session is finished, so history never changes afterwards. */
@Entity(
    tableName = "shopping_history",
    foreignKeys = [
        ForeignKey(
            entity = ShoppingSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("completedAt")]
)
data class ShoppingHistoryEntity(
    @PrimaryKey val sessionId: String,
    val completedAt: Long,
    val budgetPoisha: Long,
    val estimatedPoisha: Long,
    val spentPoisha: Long,
    val totalItems: Int,
    val purchasedItems: Int
)

/** Editable product catalog. [seasons] is a bit mask, see [com.ub.bazar.domain.Season]. */
@Entity(
    tableName = "product_catalog",
    indices = [Index(value = ["name", "category"], unique = true), Index("category")]
)
data class CatalogProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val defaultQtyMilli: Long,
    val defaultUnit: String,
    val defaultPricePoisha: Long,
    val seasons: Int,
    val isCustom: Boolean,
    val sortOrder: Int,
    val updatedAt: Long
)

@Entity(tableName = "favorite_items", indices = [Index(value = ["name"], unique = true)])
data class FavoriteEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val qtyMilli: Long,
    val unit: String,
    val pricePoisha: Long,
    val createdAt: Long
)

/** Personal price history: what the user actually paid per unit. */
@Entity(tableName = "price_history", indices = [Index("name")])
data class PriceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val unit: String,
    val unitPricePoisha: Long,
    val recordedAt: Long,
    val sessionId: String
)

object ReminderType {
    const val QUICK = "QUICK"
    const val SCHEDULED = "SCHEDULED"
    const val RECURRING = "RECURRING"
}

@Entity(tableName = "reminders", indices = [Index("type")])
data class ReminderEntity(
    @PrimaryKey val id: String,
    val type: String,
    val label: String,
    /** Next time (epoch ms) the reminder will fire; 0 when not scheduled. */
    val triggerAt: Long,
    val hour: Int,
    val minute: Int,
    /** Bit 0 = Monday ... bit 6 = Sunday. Only used by RECURRING. */
    val daysMask: Int,
    val delayMinutes: Int,
    val enabled: Boolean,
    val createdAt: Long
)

// ---------------------------------------------------------------- Family Connect

object SyncState {
    const val PENDING = "PENDING"
    const val SENT = "SENT"
    const val FAILED = "FAILED"
}

object MessageKind {
    const val TEXT = "TEXT"
    const val REQUEST = "REQUEST"
}

object RequestStatus {
    const val REQUESTED = "REQUESTED"
    const val ADDED = "ADDED"
    const val PURCHASED = "PURCHASED"
    const val UNAVAILABLE = "UNAVAILABLE"
}

object MemberRole {
    const val OWNER = "OWNER"
    const val MEMBER = "MEMBER"
}

/** The one family group this phone belongs to (at most one row). */
@Entity(tableName = "family_groups")
data class FamilyGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val ownerUid: String,
    val inviteCode: String,
    val inviteExpiresAt: Long,
    val createdAt: Long
)

@Entity(
    tableName = "family_members",
    indices = [Index(value = ["groupId", "uid"], unique = true)]
)
data class FamilyMemberEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val uid: String,
    val name: String,
    val role: String,
    val joinedAt: Long
)

/** The message id is created on the phone and reused as the cloud document id, so retries can never duplicate. */
@Entity(
    tableName = "chat_messages",
    indices = [Index(value = ["groupId", "createdAt"]), Index("syncState")]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val senderUid: String,
    val senderName: String,
    val text: String,
    val createdAt: Long,
    val replyToId: String? = null,
    val kind: String = MessageKind.TEXT,
    val requestId: String? = null,
    val syncState: String = SyncState.PENDING,
    val attempts: Int = 0,
    val lastError: String? = null
)

@Entity(
    tableName = "shopping_requests",
    indices = [Index("groupId"), Index("status"), Index("syncState")]
)
data class ShoppingRequestEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val requesterUid: String,
    val requesterName: String,
    val productName: String,
    val quantityMilli: Long,
    val unit: String,
    val note: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val syncState: String = SyncState.PENDING,
    val attempts: Int = 0,
    /** The local shopping item created from this request, if any. */
    val addedItemId: String? = null,
    val lastError: String? = null
)
