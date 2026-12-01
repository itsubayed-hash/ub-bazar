package com.ub.bazar.domain

import com.ub.bazar.data.ShoppingItemEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class ListOpsTest {

    private fun item(name: String, category: String, est: Long = 1000, qty: Long = 1000, created: Long = 0) =
        ShoppingItemEntity(
            id = name, sessionId = "s", name = name, category = category,
            quantityMilli = qty, unit = Units.KG, estUnitPricePoisha = est,
            actualUnitPricePoisha = null, purchased = false, createdAt = created, updatedAt = created
        )

    private val potato = item("আলু", "সবজি", est = 4000, created = 1)
    private val onion = item("পেঁয়াজ", "সবজি", est = 6000, created = 2)
    private val chicken = item("মুরগি", "মাংস ও ডিম", est = 25000, created = 3)
    private val para = item("Paracetamol", "Medicine", est = 200, created = 4)
    private val custom = item("ধূপ", "পূজার জিনিস", est = 500, created = 5)
    private val all = listOf(custom, para, chicken, onion, potato)

    @Test
    fun search_findsBanglaNames() {
        assertEquals(listOf(potato), all.matching("আলু"))
    }

    @Test
    fun search_ignoresCaseForEnglishAndTrimsSpaces() {
        assertEquals(listOf(para), all.matching("  paracetamol "))
    }

    @Test
    fun search_blankReturnsEverything() {
        assertEquals(all, all.matching("   "))
    }

    @Test
    fun search_noMatchReturnsEmpty() {
        assertEquals(emptyList<ShoppingItemEntity>(), all.matching("zzz"))
    }

    @Test
    fun sort_byCategory_followsKnownOrderThenCustomLast() {
        assertEquals(
            listOf(potato, onion, chicken, para, custom),
            all.ordered(SortMode.CATEGORY)
        )
    }

    @Test
    fun sort_byPrice_biggestTotalFirst() {
        assertEquals(listOf(chicken, onion, potato, custom, para), all.ordered(SortMode.PRICE))
    }

    @Test
    fun sort_byName_isCaseInsensitiveAndStable() {
        val sorted = all.ordered(SortMode.NAME).map { it.name }
        assertEquals(sorted.sortedBy { it.lowercase() }, sorted)
    }

    @Test
    fun grouping_putsKnownCategoriesFirstInFixedOrder() {
        val groups = all.groupedByCategory().map { it.first }
        assertEquals(listOf("সবজি", "মাংস ও ডিম", "Medicine", "পূজার জিনিস"), groups)
    }

    @Test
    fun customUnit_isKeptAsTypedInQuantityText() {
        assertEquals("৩ গোছা", formatQuantity(3000, "গোছা"))
    }
}
