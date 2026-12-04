package com.ub.bazar.domain

object Units {
    const val GRAM = "গ্রাম"
    const val KG = "কেজি"
    const val LITER = "লিটার"
    const val PIECE = "পিস"
    const val DOZEN = "ডজন"
    const val BOTTLE = "বোতল"
    const val PACKET = "প্যাকেট"
    const val OTHER = "অন্যান্য"

    val all = listOf(GRAM, KG, LITER, PIECE, DOZEN, BOTTLE, PACKET, OTHER)
}

object Categories {
    // Medicine stays in English on purpose (project requirement).
    val all = listOf(
        "সবজি", "মাছ", "মাংস ও ডিম", "চাল ও মুদি",
        "ফল", "ঘরের জিনিস", "Medicine", "অন্যান্য"
    )
    const val DEFAULT = "সবজি"

    /** Known categories first (in the order above), custom ones after them. */
    fun orderOf(category: String): Int {
        val index = all.indexOf(category)
        return if (index < 0) Int.MAX_VALUE else index
    }
}

/** Default size of one পোয়া: 250 grams, written as 250 "milli-kg". Users can change it in Settings. */
const val DEFAULT_POYA_MILLI_KG = 250L

data class QuantityPreset(val milli: Long, val unit: String)

/** Quick quantity buttons in the item editor. The first one follows the configured পোয়া size. */
fun quantityPresets(poyaMilli: Long = DEFAULT_POYA_MILLI_KG): List<QuantityPreset> = listOf(
    QuantityPreset(poyaMilli, Units.KG), // ১ পোয়া
    QuantityPreset(500L, Units.KG),       // আধা কেজি
    QuantityPreset(1000L, Units.KG),
    QuantityPreset(2000L, Units.KG),
    QuantityPreset(3000L, Units.KG),
    QuantityPreset(4000L, Units.KG)
)

/** 250 কেজি-unit -> "১ পোয়া", 500 -> "আধা কেজি", 2000 -> "২ কেজি", 1500 -> "১.৫ কেজি". */
fun formatQuantity(milli: Long, unit: String, poyaMilli: Long = DEFAULT_POYA_MILLI_KG): String {
    if (unit == Units.KG) {
        if (milli == poyaMilli) return "১ পোয়া"
        if (milli == 500L) return "আধা কেজি"
    }
    return Money.plainQuantity(milli).toBanglaDigits() + " " + unit
}
