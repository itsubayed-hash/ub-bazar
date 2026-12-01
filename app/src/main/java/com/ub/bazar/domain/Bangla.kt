package com.ub.bazar.domain

private const val BN_DIGITS = "০১২৩৪৫৬৭৮৯"

/** "123" -> "১২৩". Other characters are kept as they are. */
fun String.toBanglaDigits(): String =
    map { if (it in '0'..'9') BN_DIGITS[it - '0'] else it }.joinToString("")

/** "১২৩" -> "123", so numbers typed on a Bangla keyboard can be parsed. */
fun String.toAsciiDigits(): String =
    map {
        val index = BN_DIGITS.indexOf(it)
        if (index >= 0) '0' + index else it
    }.joinToString("")

fun Int.toBn(): String = toString().toBanglaDigits()
