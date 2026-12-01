package com.ub.bazar.domain

import com.ub.bazar.data.ShoppingItemEntity

fun ShoppingItemEntity.estimatedTotal(): Long = Money.lineTotal(estUnitPricePoisha, quantityMilli)

/** Uses the estimated price when the real price is not entered yet (provisional). */
fun ShoppingItemEntity.actualTotal(): Long =
    Money.lineTotal(actualUnitPricePoisha ?: estUnitPricePoisha, quantityMilli)

/** Purchased, but the real price has not been entered, so the estimate is being used. */
val ShoppingItemEntity.isProvisional: Boolean
    get() = purchased && actualUnitPricePoisha == null

data class ShoppingTotals(
    val totalItems: Int,
    val purchasedItems: Int,
    val remainingItems: Int,
    /** A. sum of estimates for all items */
    val estimatedTotal: Long,
    /** B/H. spending on purchased items only */
    val purchasedTotal: Long,
    /** C. sum of estimates for items not bought yet */
    val remainingEstimated: Long,
    val budget: Long,
    val hasBudget: Boolean,
    /** G. budget - purchasedTotal (can be negative when over budget) */
    val budgetRemaining: Long,
    val overBudget: Long,
    /** How many purchased items still use the estimated price */
    val provisionalCount: Int,
    val progress: Float
) {
    companion object {
        fun compute(items: List<ShoppingItemEntity>, budgetPoisha: Long): ShoppingTotals {
            var estimated = 0L
            var remainingEstimated = 0L
            var spent = 0L
            var bought = 0
            var provisional = 0
            for (item in items) {
                val estimate = item.estimatedTotal()
                estimated += estimate
                if (item.purchased) {
                    bought++
                    spent += item.actualTotal()
                    if (item.actualUnitPricePoisha == null) provisional++
                } else {
                    remainingEstimated += estimate
                }
            }
            val total = items.size
            val hasBudget = budgetPoisha > 0
            val left = budgetPoisha - spent
            return ShoppingTotals(
                totalItems = total,
                purchasedItems = bought,
                remainingItems = total - bought,
                estimatedTotal = estimated,
                purchasedTotal = spent,
                remainingEstimated = remainingEstimated,
                budget = budgetPoisha,
                hasBudget = hasBudget,
                budgetRemaining = left,
                overBudget = if (hasBudget && left < 0) -left else 0L,
                provisionalCount = provisional,
                progress = if (total == 0) 0f else bought.toFloat() / total
            )
        }

        val EMPTY: ShoppingTotals = compute(emptyList(), 0L)
    }
}
