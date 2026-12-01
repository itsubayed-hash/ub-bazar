package com.ub.bazar.domain

import com.ub.bazar.data.ShoppingItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculationsTest {

    private fun item(
        name: String = "আলু",
        quantityMilli: Long = 1000,
        unit: String = Units.KG,
        est: Long = 0,
        actual: Long? = null,
        purchased: Boolean = false
    ) = ShoppingItemEntity(
        id = name + quantityMilli + est + (actual ?: -1),
        sessionId = "s",
        name = name,
        category = Categories.DEFAULT,
        quantityMilli = quantityMilli,
        unit = unit,
        estUnitPricePoisha = est,
        actualUnitPricePoisha = actual,
        purchased = purchased,
        createdAt = 0,
        updatedAt = 0
    )

    // ---- Money ----

    @Test
    fun lineTotal_specExample_twoKgAtThirty_isSixty() {
        assertEquals(6000L, Money.lineTotal(3000, 2000))
    }

    @Test
    fun lineTotal_actualPriceThirtyFive_isSeventy() {
        assertEquals(7000L, Money.lineTotal(3500, 2000))
    }

    @Test
    fun lineTotal_poya_isQuarterOfKgPrice() {
        assertEquals(3000L, Money.lineTotal(12000, 250))
    }

    @Test
    fun lineTotal_roundsHalfUp() {
        // 3.33 taka x 0.5 = 1.665 -> 1.67
        assertEquals(167L, Money.lineTotal(333, 500))
    }

    @Test
    fun parseTaka_handlesBanglaAndDecimals() {
        assertEquals(3500L, Money.parseTaka("৩৫"))
        assertEquals(4050L, Money.parseTaka("40.5"))
        assertEquals(0L, Money.parseTaka("0"))
    }

    @Test
    fun parseTaka_rejectsBadInput() {
        assertNull(Money.parseTaka(""))
        assertNull(Money.parseTaka("abc"))
        assertNull(Money.parseTaka("-5"))
    }

    @Test
    fun parseQuantity_acceptsFractions() {
        assertEquals(250L, Money.parseQuantityMilli("0.25"))
        assertEquals(1500L, Money.parseQuantityMilli("১.৫"))
    }

    @Test
    fun formatTaka_usesBanglaDigitsAndLakhGrouping() {
        assertEquals("৳৪০", Money.formatTaka(4000))
        assertEquals("৳৪০.৫০", Money.formatTaka(4050))
        assertEquals("৳১২,৩৪,৫৬৭", Money.formatTaka(123_456_700))
        assertEquals("-৳১০", Money.formatTaka(-1000))
    }

    @Test
    fun formatQuantity_usesLocalNames() {
        assertEquals("১ পোয়া", formatQuantity(250, Units.KG))
        assertEquals("আধা কেজি", formatQuantity(500, Units.KG))
        assertEquals("২ কেজি", formatQuantity(2000, Units.KG))
        assertEquals("১.৫ কেজি", formatQuantity(1500, Units.KG))
        assertEquals("১২ পিস", formatQuantity(12000, Units.PIECE))
    }

    // ---- Totals ----

    @Test
    fun totals_emptyList_isAllZero() {
        val t = ShoppingTotals.compute(emptyList(), 0)
        assertEquals(0, t.totalItems)
        assertEquals(0L, t.estimatedTotal)
        assertEquals(0f, t.progress, 0f)
        assertFalse(t.hasBudget)
    }

    @Test
    fun totals_unpurchasedItems_areNeverCountedAsSpending() {
        val t = ShoppingTotals.compute(
            listOf(item(est = 4000), item(name = "পেঁয়াজ", est = 6000)),
            budgetPoisha = 0
        )
        assertEquals(10000L, t.estimatedTotal)
        assertEquals(0L, t.purchasedTotal)
        assertEquals(10000L, t.remainingEstimated)
        assertEquals(2, t.remainingItems)
    }

    @Test
    fun totals_purchasedItem_usesActualPrice() {
        val t = ShoppingTotals.compute(
            listOf(item(quantityMilli = 2000, est = 3000, actual = 3500, purchased = true)),
            budgetPoisha = 0
        )
        assertEquals(6000L, t.estimatedTotal)
        assertEquals(7000L, t.purchasedTotal)
        assertEquals(0L, t.remainingEstimated)
        assertEquals(1, t.purchasedItems)
        assertEquals(1f, t.progress, 0f)
    }

    @Test
    fun totals_purchasedWithoutActual_usesEstimateAndIsProvisional() {
        val bought = item(est = 4000, purchased = true)
        assertTrue(bought.isProvisional)
        val t = ShoppingTotals.compute(listOf(bought), 0)
        assertEquals(4000L, t.purchasedTotal)
        assertEquals(1, t.provisionalCount)
    }

    @Test
    fun totals_budgetRemainingAndOverBudget() {
        val within = ShoppingTotals.compute(
            listOf(item(est = 4000, actual = 4000, purchased = true)), budgetPoisha = 10000
        )
        assertEquals(6000L, within.budgetRemaining)
        assertEquals(0L, within.overBudget)

        val over = ShoppingTotals.compute(
            listOf(item(est = 4000, actual = 15000, purchased = true)), budgetPoisha = 10000
        )
        assertEquals(5000L, over.overBudget)
    }

    @Test
    fun totals_noBudget_neverReportsOverBudget() {
        val t = ShoppingTotals.compute(listOf(item(actual = 9999, purchased = true)), budgetPoisha = 0)
        assertFalse(t.hasBudget)
        assertEquals(0L, t.overBudget)
    }

    @Test
    fun totals_uncheckingItem_removesItFromSpendingWithoutDoubleCounting() {
        val items = listOf(
            item(name = "আলু", est = 4000, actual = 4000, purchased = true),
            item(name = "পেঁয়াজ", est = 6000, actual = 6500, purchased = true)
        )
        assertEquals(10500L, ShoppingTotals.compute(items, 0).purchasedTotal)

        val afterUncheck = listOf(items[0], items[1].copy(purchased = false))
        val t = ShoppingTotals.compute(afterUncheck, 0)
        assertEquals(4000L, t.purchasedTotal)
        assertEquals(6000L, t.remainingEstimated)
    }
}
