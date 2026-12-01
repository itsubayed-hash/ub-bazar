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

/** A traditional local quantity. The poya size can become a setting later (Phase 3). */
const val DEFAULT_POYA_MILLI_KG = 250L

data class QuantityPreset(val milli: Long, val unit: String)

val QuantityPresets = listOf(
    QuantityPreset(DEFAULT_POYA_MILLI_KG, Units.KG), // ১ পোয়া
    QuantityPreset(500L, Units.KG),                   // আধা কেজি
    QuantityPreset(1000L, Units.KG),
    QuantityPreset(2000L, Units.KG),
    QuantityPreset(3000L, Units.KG),
    QuantityPreset(4000L, Units.KG)
)

/** 250 কেজি-unit -> "১ পোয়া", 500 -> "আধা কেজি", 2000 -> "২ কেজি", 1500 -> "১.৫ কেজি". */
fun formatQuantity(milli: Long, unit: String, poyaMilliKg: Long = DEFAULT_POYA_MILLI_KG): String {
    if (unit == Units.KG) {
        if (milli == poyaMilliKg) return "১ পোয়া"
        if (milli == 500L) return "আধা কেজি"
    }
    return Money.plainQuantity(milli).toBanglaDigits() + " " + unit
}
