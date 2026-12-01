package com.ub.bazar.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * All money is a Long number of poisha (100 poisha = 1 taka).
 * All quantities are a Long number of "milli" units (1000 = 1 whole unit).
 * This avoids the rounding errors that Float and Double cause.
 */
object Money {

    /** price per one unit x quantity, rounded half up to the nearest poisha. */
    fun lineTotal(unitPricePoisha: Long, quantityMilli: Long): Long =
        (unitPricePoisha * quantityMilli + 500L) / 1000L

    /** "40", "40.50", "৪০" -> poisha. Returns null for empty, negative or invalid text. */
    fun parseTaka(input: String): Long? = parseDecimal(input, scale = 2)

    /** "1", "0.25", "১.৫" -> milli units. Returns null for empty, negative or invalid text. */
    fun parseQuantityMilli(input: String): Long? = parseDecimal(input, scale = 3)

    private fun parseDecimal(input: String, scale: Int): Long? {
        val text = input.toAsciiDigits().trim().replace(",", "")
        if (text.isEmpty()) return null
        return try {
            val value = BigDecimal(text)
            if (value.signum() < 0) return null
            value.movePointRight(scale).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (e: NumberFormatException) {
            null
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** Text for an input box, e.g. 4000 -> "40", 4050 -> "40.5". */
    fun plainTaka(poisha: Long): String =
        BigDecimal(poisha).movePointLeft(2).stripTrailingZeros().toPlainString()

    fun plainQuantity(milli: Long): String =
        BigDecimal(milli).movePointLeft(3).stripTrailingZeros().toPlainString()

    /** 4000 -> "৳৪০", 123456700 -> "৳১২,৩৪,৫৬৭" (lakh grouping), 4050 -> "৳৪০.৫০". */
    fun formatTaka(poisha: Long): String {
        val negative = poisha < 0
        val absolute = if (negative) -poisha else poisha
        val taka = absolute / 100
        val rest = absolute % 100
        val body = groupLakh(taka) + if (rest == 0L) "" else "." + rest.toString().padStart(2, '0')
        return (if (negative) "-" else "") + "৳" + body.toBanglaDigits()
    }

    private fun groupLakh(n: Long): String {
        val s = n.toString()
        if (s.length <= 3) return s
        val lastThree = s.takeLast(3)
        var rest = s.dropLast(3)
        val parts = ArrayList<String>()
        while (rest.length > 2) {
            parts.add(0, rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return parts.joinToString(",") + "," + lastThree
    }
}
