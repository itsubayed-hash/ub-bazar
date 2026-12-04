package com.ub.bazar.domain

import com.ub.bazar.data.RequestStatus
import com.ub.bazar.data.ShoppingHistoryEntity
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.data.ShoppingRequestEntity
import com.ub.bazar.data.ShoppingSessionEntity
import com.ub.bazar.data.PriceHistoryEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Input limits, kept in one place so the UI, backup import and chat all agree. */
object Limits {
    const val MAX_NAME = 60
    const val MAX_NOTE = 200
    const val MAX_MESSAGE = 1000
    const val MAX_GROUP_NAME = 40
    const val MAX_MEMBER_NAME = 30
    /** 1,000,000 whole units. */
    const val MAX_QUANTITY_MILLI = 1_000_000_000L
    /** 1,000,000 taka per unit. */
    const val MAX_PRICE_POISHA = 100_000_000L
    const val MAX_BUDGET_POISHA = 100_000_000_000L
}

object Validation {
    fun cleanName(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    fun isValidName(raw: String): Boolean {
        val n = cleanName(raw)
        return n.isNotEmpty() && n.length <= Limits.MAX_NAME
    }

    fun isValidQuantity(milli: Long?): Boolean = milli != null && milli > 0 && milli <= Limits.MAX_QUANTITY_MILLI

    fun isValidPrice(poisha: Long?): Boolean = poisha != null && poisha >= 0 && poisha <= Limits.MAX_PRICE_POISHA

    fun isValidMessage(raw: String): Boolean {
        val t = raw.trim()
        return t.isNotEmpty() && t.length <= Limits.MAX_MESSAGE
    }
}

/** Ignores a second tap on the same thing inside a short window (accidental double taps). */
class TapGate(private val windowMs: Long = 600L) {
    private val last = HashMap<String, Long>()

    fun allow(key: String, nowMs: Long): Boolean {
        val previous = last[key]
        if (previous != null && nowMs - previous in 0 until windowMs) return false
        last[key] = nowMs
        return true
    }
}

object HistoryBuilder {
    fun build(session: ShoppingSessionEntity, items: List<ShoppingItemEntity>, completedAt: Long): ShoppingHistoryEntity {
        val t = ShoppingTotals.compute(items, session.budgetPoisha)
        return ShoppingHistoryEntity(
            sessionId = session.id,
            completedAt = completedAt,
            budgetPoisha = session.budgetPoisha,
            estimatedPoisha = t.estimatedTotal,
            spentPoisha = t.purchasedTotal,
            totalItems = t.totalItems,
            purchasedItems = t.purchasedItems
        )
    }

    /** Only items bought with a real price the user typed in become personal price history. */
    fun priceRecords(session: ShoppingSessionEntity, items: List<ShoppingItemEntity>, recordedAt: Long): List<PriceHistoryEntity> =
        items.filter { it.purchased && it.actualUnitPricePoisha != null && it.actualUnitPricePoisha > 0 }
            .map {
                PriceHistoryEntity(
                    name = it.name,
                    unit = it.unit,
                    unitPricePoisha = it.actualUnitPricePoisha!!,
                    recordedAt = recordedAt,
                    sessionId = session.id
                )
            }

    /** A fresh, unbought copy of an old list. The original items are never touched. */
    fun copyItems(
        source: List<ShoppingItemEntity>,
        targetSessionId: String,
        existingNames: Set<String>,
        newId: () -> String,
        now: Long
    ): List<ShoppingItemEntity> {
        val taken = existingNames.map { it.lowercase() }.toMutableSet()
        val out = ArrayList<ShoppingItemEntity>()
        for (item in source) {
            if (!taken.add(item.name.lowercase())) continue
            out.add(
                item.copy(
                    id = newId(),
                    sessionId = targetSessionId,
                    // The last real price becomes the new estimate when there is one.
                    estUnitPricePoisha = item.actualUnitPricePoisha ?: item.estUnitPricePoisha,
                    actualUnitPricePoisha = null,
                    purchased = false,
                    createdAt = now,
                    updatedAt = now,
                    requestId = null
                )
            )
        }
        return out
    }
}

object ReminderTime {
    const val ALL_DAYS = 127
    const val MAX_DELAY_MINUTES = 7 * 24 * 60

    fun dayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

    fun isValidDelay(minutes: Int): Boolean = minutes in 1..MAX_DELAY_MINUTES

    fun quickTrigger(nowMs: Long, delayMinutes: Int): Long = nowMs + delayMinutes * 60_000L

    /** Next time after [nowMs] at [hour]:[minute] on one of the selected weekdays, or null when no day is selected. */
    fun nextOccurrence(nowMs: Long, zone: ZoneId, hour: Int, minute: Int, daysMask: Int): Long? {
        if ((daysMask and ALL_DAYS) == 0) return null
        if (hour !in 0..23 || minute !in 0..59) return null
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        for (offset in 0L..7L) {
            val date = today.plusDays(offset)
            if ((daysMask and dayBit(date.dayOfWeek)) == 0) continue
            val at = date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
            if (at > nowMs) return at
        }
        return null
    }
}

object InviteCodes {
    // No 0, O, 1, I or L, so a code read aloud or from a screen is hard to get wrong.
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 8
    const val VALID_DAYS = 7

    /** [nextInt] must return a uniformly random number below its argument (use SecureRandom on the phone). */
    fun generate(nextInt: (Int) -> Int): String =
        buildString { repeat(LENGTH) { append(ALPHABET[nextInt(ALPHABET.length)]) } }

    fun normalize(input: String): String = input.uppercase().filter { it.isLetterOrDigit() }

    fun isValid(code: String): Boolean = code.length == LENGTH && code.all { it in ALPHABET }

    fun display(code: String): String = if (code.length == LENGTH) code.substring(0, 4) + "-" + code.substring(4) else code
}

sealed interface AddOutcome {
    data class Added(val item: ShoppingItemEntity) : AddOutcome
    data class AlreadyAdded(val itemId: String?) : AddOutcome
    data class Rejected(val reason: Reason) : AddOutcome
    enum class Reason { INVALID_NAME, INVALID_QUANTITY, ALREADY_PURCHASED }
}

object RequestRules {

    fun rank(status: String): Int = when (status) {
        RequestStatus.REQUESTED -> 0
        RequestStatus.ADDED -> 1
        RequestStatus.UNAVAILABLE -> 1
        RequestStatus.PURCHASED -> 2
        else -> -1
    }

    fun canTransition(from: String, to: String): Boolean = when (from) {
        RequestStatus.REQUESTED -> to == RequestStatus.ADDED || to == RequestStatus.UNAVAILABLE
        RequestStatus.ADDED -> to == RequestStatus.PURCHASED || to == RequestStatus.UNAVAILABLE
        RequestStatus.UNAVAILABLE -> to == RequestStatus.ADDED
        else -> false
    }

    /**
     * Decides what "Add to shopping list" does for a request. It is safe to call twice:
     * a request that already has an item in the active list, or was already bought, is never added again.
     */
    fun addToList(
        request: ShoppingRequestEntity,
        activeItems: List<ShoppingItemEntity>,
        sessionId: String,
        category: String,
        newItemId: String,
        now: Long
    ): AddOutcome {
        if (request.status == RequestStatus.PURCHASED) return AddOutcome.Rejected(AddOutcome.Reason.ALREADY_PURCHASED)
        val existing = activeItems.firstOrNull { it.requestId == request.id }
        if (existing != null) return AddOutcome.AlreadyAdded(existing.id)
        if (!Validation.isValidName(request.productName)) return AddOutcome.Rejected(AddOutcome.Reason.INVALID_NAME)
        if (!Validation.isValidQuantity(request.quantityMilli)) return AddOutcome.Rejected(AddOutcome.Reason.INVALID_QUANTITY)
        return AddOutcome.Added(
            ShoppingItemEntity(
                id = newItemId,
                sessionId = sessionId,
                name = Validation.cleanName(request.productName),
                category = category,
                quantityMilli = request.quantityMilli,
                unit = request.unit,
                estUnitPricePoisha = 0L,
                actualUnitPricePoisha = null,
                purchased = false,
                createdAt = now,
                updatedAt = now,
                requestId = request.id
            )
        )
    }
}
