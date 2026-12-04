package com.ub.bazar.domain

import com.ub.bazar.data.CatalogProductEntity

/** Bit mask values used in [CatalogProductEntity.seasons]. Suggestions are only hints, never a promise of availability. */
object Season {
    const val NONE = 0
    const val WINTER = 1
    const val SUMMER = 2
    const val YEAR = 4

    /** Winter in Dinajpur is taken as November to February; March to October counts as summer. */
    fun currentMask(month: Int): Int = if (month == 11 || month == 12 || month == 1 || month == 2) WINTER else SUMMER

    /** True when a product is suggested now: year-round items always, plus the matching season. */
    fun isSuggested(productSeasons: Int, month: Int): Boolean =
        (productSeasons and (YEAR or currentMask(month))) != 0
}

/** The built-in editable grocery catalog. Prices stay 0 because UB Bazar never claims market prices. */
object CatalogSeed {

    private data class Seed(
        val name: String,
        val category: String,
        val qtyMilli: Long,
        val unit: String,
        val seasons: Int = Season.NONE
    )

    private const val W = Season.WINTER
    private const val S = Season.SUMMER
    private const val Y = Season.YEAR

    private val veg = "সবজি"
    private val fish = "মাছ"
    private val meat = "মাংস ও ডিম"
    private val grocery = "চাল ও মুদি"
    private val fruit = "ফল"
    private val house = "ঘরের জিনিস"
    private val medicine = "Medicine"

    private val seeds: List<Seed> = listOf(
        // Vegetables
        Seed("আলু", veg, 1000, Units.KG, Y),
        Seed("পেঁয়াজ", veg, 1000, Units.KG, Y),
        Seed("রসুন", veg, 250, Units.KG, Y),
        Seed("আদা", veg, 250, Units.KG, Y),
        Seed("কাঁচামরিচ", veg, 250, Units.KG, Y),
        Seed("টমেটো", veg, 1000, Units.KG, W),
        Seed("বেগুন", veg, 1000, Units.KG, Y),
        Seed("ফুলকপি", veg, 1000, Units.PIECE, W),
        Seed("বাঁধাকপি", veg, 1000, Units.PIECE, W),
        Seed("মুলা", veg, 1000, Units.KG, W),
        Seed("গাজর", veg, 500, Units.KG, W),
        Seed("শিম", veg, 500, Units.KG, W),
        Seed("ঢেঁড়স", veg, 500, Units.KG, S),
        Seed("লাউ", veg, 1000, Units.PIECE, S),
        Seed("মিষ্টিকুমড়া", veg, 1000, Units.PIECE),
        Seed("পটল", veg, 500, Units.KG, S),
        Seed("ঝিঙা", veg, 500, Units.KG, S),
        Seed("চিচিঙ্গা", veg, 500, Units.KG),
        Seed("করলা", veg, 500, Units.KG, S),
        Seed("শসা", veg, 500, Units.KG, S),
        Seed("পেঁপে", veg, 1000, Units.PIECE),
        Seed("কাঁচকলা", veg, 1000, Units.DOZEN),
        Seed("পুঁইশাক", veg, 500, Units.KG),
        Seed("লালশাক", veg, 500, Units.KG, W),
        Seed("পালংশাক", veg, 500, Units.KG, W),
        Seed("ধনেপাতা", veg, 250, Units.KG, W),
        Seed("বরবটি", veg, 500, Units.KG, S),
        Seed("কাঁচা আম", veg, 1000, Units.KG, S),
        // Fish
        Seed("রুই", fish, 1000, Units.KG),
        Seed("কাতলা", fish, 1000, Units.KG),
        Seed("তেলাপিয়া", fish, 1000, Units.KG),
        Seed("পাঙ্গাস", fish, 1000, Units.KG),
        Seed("ইলিশ", fish, 1000, Units.KG),
        Seed("মাগুর", fish, 500, Units.KG),
        Seed("শিং", fish, 500, Units.KG),
        Seed("কৈ", fish, 500, Units.KG),
        Seed("পুঁটি", fish, 500, Units.KG),
        Seed("চিংড়ি", fish, 500, Units.KG),
        // Meat and eggs
        Seed("মুরগি", meat, 1000, Units.KG),
        Seed("গরুর মাংস", meat, 1000, Units.KG),
        Seed("খাসির মাংস", meat, 1000, Units.KG),
        Seed("ডিম", meat, 1000, Units.DOZEN),
        // Rice and grocery
        Seed("চাল", grocery, 5000, Units.KG),
        Seed("ডাল", grocery, 1000, Units.KG),
        Seed("আটা", grocery, 2000, Units.KG),
        Seed("ময়দা", grocery, 1000, Units.KG),
        Seed("সুজি", grocery, 500, Units.KG),
        Seed("তেল", grocery, 1000, Units.LITER),
        Seed("লবণ", grocery, 1000, Units.KG),
        Seed("চিনি", grocery, 1000, Units.KG),
        Seed("দুধ", grocery, 1000, Units.LITER),
        Seed("চা", grocery, 1000, Units.PACKET),
        Seed("হলুদ", grocery, 100_000, Units.GRAM),
        Seed("মরিচের গুঁড়া", grocery, 200_000, Units.GRAM),
        Seed("ধনিয়ার গুঁড়া", grocery, 100_000, Units.GRAM),
        Seed("জিরা", grocery, 100_000, Units.GRAM),
        Seed("অন্যান্য মসলা", grocery, 1000, Units.PACKET),
        // Fruits
        Seed("কলা", fruit, 1000, Units.DOZEN),
        Seed("আপেল", fruit, 1000, Units.KG),
        Seed("কমলা", fruit, 1000, Units.KG),
        Seed("পেয়ারা", fruit, 1000, Units.KG),
        Seed("আম", fruit, 1000, Units.KG),
        Seed("পেঁপে", fruit, 1000, Units.PIECE),
        Seed("তরমুজ", fruit, 1000, Units.PIECE),
        Seed("আঙুর", fruit, 500, Units.KG),
        Seed("লিচু", fruit, 1000, Units.KG),
        // Household
        Seed("সাবান", house, 1000, Units.PIECE),
        Seed("শ্যাম্পু", house, 1000, Units.BOTTLE),
        Seed("ডিটারজেন্ট", house, 1000, Units.PACKET),
        Seed("টুথপেস্ট", house, 1000, Units.PIECE),
        Seed("টিস্যু", house, 1000, Units.PACKET),
        Seed("ডিশওয়াশ", house, 1000, Units.BOTTLE),
        Seed("ময়লার ব্যাগ", house, 1000, Units.PACKET),
        // Medicine: names stay in English on purpose
        Seed("Paracetamol", medicine, 1000, Units.PACKET),
        Seed("ORS", medicine, 5000, Units.PACKET),
        Seed("Antacid", medicine, 1000, Units.PACKET),
        Seed("Antiseptic", medicine, 1000, Units.BOTTLE),
        Seed("Bandage", medicine, 1000, Units.PACKET),
        Seed("Other Medicines", medicine, 1000, Units.PIECE)
    )

    /** Stable ids ("seed-001"...) so restoring and migrating never duplicate the built-in products. */
    fun products(): List<CatalogProductEntity> = seeds.mapIndexed { index, s ->
        CatalogProductEntity(
            id = "seed-" + (index + 1).toString().padStart(3, '0'),
            name = s.name,
            category = s.category,
            defaultQtyMilli = s.qtyMilli,
            defaultUnit = s.unit,
            defaultPricePoisha = 0L,
            seasons = s.seasons,
            isCustom = false,
            sortOrder = index,
            updatedAt = 0L
        )
    }

    private fun q(text: String) = "'" + text.replace("'", "''") + "'"

    /** INSERT statements for the first database creation and for the 1 to 2 migration. */
    fun insertStatements(): List<String> = products().map { p ->
        "INSERT OR IGNORE INTO product_catalog " +
            "(id, name, category, defaultQtyMilli, defaultUnit, defaultPricePoisha, seasons, isCustom, sortOrder, updatedAt) VALUES (" +
            "${q(p.id)}, ${q(p.name)}, ${q(p.category)}, ${p.defaultQtyMilli}, ${q(p.defaultUnit)}, " +
            "${p.defaultPricePoisha}, ${p.seasons}, ${if (p.isCustom) 1 else 0}, ${p.sortOrder}, ${p.updatedAt})"
    }
}
