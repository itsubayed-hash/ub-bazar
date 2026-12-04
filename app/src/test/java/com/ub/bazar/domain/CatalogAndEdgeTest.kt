package com.ub.bazar.domain

import com.ub.bazar.data.SessionStatus
import com.ub.bazar.data.ShoppingItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogAndEdgeTest {

    // ---- catalog ----

    private val products = CatalogSeed.products()
    private fun names(category: String) = products.filter { it.category == category }.map { it.name }

    @Test
    fun catalog_hasAllRequiredBanglaProducts() {
        val vegetables = "আলু পেঁয়াজ রসুন আদা কাঁচামরিচ টমেটো বেগুন ফুলকপি বাঁধাকপি মুলা গাজর শিম ঢেঁড়স লাউ মিষ্টিকুমড়া পটল ঝিঙা চিচিঙ্গা করলা শসা পেঁপে কাঁচকলা পুঁইশাক লালশাক পালংশাক ধনেপাতা".split(" ")
        val fish = "রুই কাতলা তেলাপিয়া পাঙ্গাস ইলিশ মাগুর শিং কৈ পুঁটি চিংড়ি".split(" ")
        val grocery = listOf("চাল", "ডাল", "আটা", "ময়দা", "সুজি", "তেল", "লবণ", "চিনি", "দুধ", "চা", "হলুদ", "মরিচের গুঁড়া", "ধনিয়ার গুঁড়া", "জিরা", "অন্যান্য মসলা")
        val fruit = "কলা আপেল কমলা পেয়ারা আম পেঁপে তরমুজ আঙুর লিচু".split(" ")
        val household = listOf("সাবান", "শ্যাম্পু", "ডিটারজেন্ট", "টুথপেস্ট", "টিস্যু", "ডিশওয়াশ", "ময়লার ব্যাগ")
        assertTrue(names("সবজি").containsAll(vegetables))
        assertTrue(names("মাছ").containsAll(fish))
        assertTrue(names("মাংস ও ডিম").containsAll(listOf("মুরগি", "গরুর মাংস", "খাসির মাংস", "ডিম")))
        assertTrue(names("চাল ও মুদি").containsAll(grocery))
        assertTrue(names("ফল").containsAll(fruit))
        assertTrue(names("ঘরের জিনিস").containsAll(household))
    }

    @Test
    fun medicine_staysEnglish() {
        assertEquals(listOf("Paracetamol", "ORS", "Antacid", "Antiseptic", "Bandage", "Other Medicines"), names("Medicine"))
        assertTrue(Categories.all.contains("Medicine"))
        for (n in names("Medicine")) assertTrue(n.all { it.code < 128 })
    }

    @Test
    fun catalog_idsAndNamesAreUnique_andCategoriesAreKnown() {
        assertEquals(products.size, products.map { it.id }.toSet().size)
        assertEquals(products.size, products.map { it.name + "|" + it.category }.toSet().size)
        for (p in products) {
            assertTrue(p.category in Categories.all)
            assertTrue(p.defaultUnit in Units.all)
            assertTrue(Validation.isValidQuantity(p.defaultQtyMilli))
            assertEquals(0L, p.defaultPricePoisha) // never pretend to know market prices
            assertFalse(p.isCustom)
        }
    }

    @Test
    fun seasonalSuggestions_matchTheRequiredLists() {
        fun inSeason(mask: Int) = products.filter { it.category == "সবজি" && (it.seasons and mask) != 0 }.map { it.name }.toSet()
        assertEquals(
            setOf("ফুলকপি", "বাঁধাকপি", "মুলা", "গাজর", "শিম", "টমেটো", "পালংশাক", "লালশাক", "ধনেপাতা"),
            inSeason(Season.WINTER)
        )
        assertEquals(
            setOf("ঢেঁড়স", "করলা", "পটল", "শসা", "ঝিঙা", "লাউ", "বরবটি", "কাঁচা আম"),
            inSeason(Season.SUMMER)
        )
        assertEquals(setOf("আলু", "পেঁয়াজ", "কাঁচামরিচ", "বেগুন", "রসুন", "আদা"), inSeason(Season.YEAR))
    }

    @Test
    fun suggestions_followTheMonth_andAlwaysIncludeYearRound() {
        val cauliflower = products.first { it.name == "ফুলকপি" }
        val okra = products.first { it.name == "ঢেঁড়স" }
        val potato = products.first { it.name == "আলু" }
        assertTrue(Season.isSuggested(cauliflower.seasons, 12))
        assertFalse(Season.isSuggested(cauliflower.seasons, 6))
        assertTrue(Season.isSuggested(okra.seasons, 6))
        assertFalse(Season.isSuggested(okra.seasons, 1))
        assertTrue(Season.isSuggested(potato.seasons, 1) && Season.isSuggested(potato.seasons, 7))
        assertFalse(Season.isSuggested(Season.NONE, 7))
    }

    @Test
    fun seedSql_isEscapedAndOnePerProduct() {
        val sql = CatalogSeed.insertStatements()
        assertEquals(products.size, sql.size)
        assertTrue(sql.all { it.startsWith("INSERT OR IGNORE INTO product_catalog") })
        assertTrue(sql.first().contains("'seed-001'"))
    }

    @Test
    fun migrationSql_hasAllTablesAndTheSeed() {
        val all = MigrationSql.V1_TO_V2.joinToString("\n")
        for (table in listOf("shopping_history", "product_catalog", "favorite_items", "price_history", "reminders",
            "family_groups", "family_members", "chat_messages", "shopping_requests")) {
            assertTrue("missing $table", all.contains("CREATE TABLE IF NOT EXISTS $table"))
        }
        assertEquals(products.size, MigrationSql.V1_TO_V2.count { it.startsWith("INSERT OR IGNORE INTO product_catalog") })
    }

    // ---- calculation edge cases ----

    private fun item(qty: Long, est: Long, actual: Long? = null, purchased: Boolean = false, name: String = "x") =
        ShoppingItemEntity(name + qty + est + actual + purchased, "s", name, "সবজি", qty, Units.KG, est, actual, purchased, 0, 0)

    @Test
    fun zeroPrices_giveZeroTotals_butStillCountItems() {
        val t = ShoppingTotals.compute(listOf(item(1000, 0, purchased = true), item(500, 0)), 0)
        assertEquals(2, t.totalItems)
        assertEquals(0L, t.estimatedTotal)
        assertEquals(0L, t.purchasedTotal)
        assertEquals(1, t.purchasedItems)
    }

    @Test
    fun decimalQuantityAndPrice_areExact() {
        // 0.75 kg at 33.33 taka/kg = 24.9975 -> 25.00
        assertEquals(2500L, Money.lineTotal(3333, 750))
        // 1.5 kg at 99.99 = 149.985 -> 149.99 (half up)
        assertEquals(14999L, Money.lineTotal(9999, 1500))
    }

    @Test
    fun manyLargeItems_sumWithoutOverflow() {
        val items = (1..1000).map { item(Limits.MAX_QUANTITY_MILLI, 1000, name = "n$it") }
        val t = ShoppingTotals.compute(items, 0)
        assertEquals(1000L * 1_000_000_000L, t.estimatedTotal)
    }

    @Test
    fun missingActualPrices_areCountedAsProvisional_andFlagged() {
        val t = ShoppingTotals.compute(
            listOf(item(1000, 4000, purchased = true, name = "a"), item(1000, 6000, actual = 7000, purchased = true, name = "b")), 0
        )
        assertEquals(11_000L, t.purchasedTotal)
        assertEquals(1, t.provisionalCount)
    }

    @Test
    fun budgetOverrun_isExact_andExactBudgetIsNotOver() {
        val exact = ShoppingTotals.compute(listOf(item(1000, 5000, 5000, true)), 5000)
        assertEquals(0L, exact.overBudget)
        assertEquals(0L, exact.budgetRemaining)
        val over = ShoppingTotals.compute(listOf(item(1000, 5000, 5001, true)), 5000)
        assertEquals(1L, over.overBudget)
        assertEquals(-1L, over.budgetRemaining)
    }

    @Test
    fun editingQuantityOrPrice_recalculatesImmediately() {
        val original = item(2000, 3000, 3500, true, "আলু")
        assertEquals(7000L, ShoppingTotals.compute(listOf(original), 0).purchasedTotal)
        assertEquals(10_500L, ShoppingTotals.compute(listOf(original.copy(quantityMilli = 3000)), 0).purchasedTotal)
        assertEquals(8000L, ShoppingTotals.compute(listOf(original.copy(actualUnitPricePoisha = 4000)), 0).purchasedTotal)
        assertEquals(6000L, ShoppingTotals.compute(listOf(original.copy(estUnitPricePoisha = 3000)), 0).estimatedTotal)
        assertEquals(9000L, ShoppingTotals.compute(listOf(original.copy(estUnitPricePoisha = 4500)), 0).estimatedTotal)
    }

    @Test
    fun configurablePoya_changesQuantityLabelsAndPresets() {
        assertEquals("১ পোয়া", formatQuantity(240, Units.KG, 240))
        assertEquals("০.২৫ কেজি", formatQuantity(250, Units.KG, 240))
        assertEquals(240L, quantityPresets(240).first().milli)
        assertEquals(250L, quantityPresets().first().milli)
    }

    @Test
    fun sessionStatusNames_areStable() {
        assertEquals("ACTIVE", SessionStatus.ACTIVE)
        assertEquals("COMPLETED", SessionStatus.COMPLETED)
    }
}
