package com.ub.bazar.domain

import com.ub.bazar.data.ShoppingItemEntity

enum class SortMode { CATEGORY, NAME, PRICE }

/** Search by product name (works for Bangla and English, ignores letter case). */
fun List<ShoppingItemEntity>.matching(query: String): List<ShoppingItemEntity> {
    val q = query.trim()
    return if (q.isEmpty()) this else filter { it.name.contains(q, ignoreCase = true) }
}

/** CATEGORY keeps known categories in a fixed order; NAME is alphabetical; PRICE is biggest estimated total first. */
fun List<ShoppingItemEntity>.ordered(mode: SortMode): List<ShoppingItemEntity> = when (mode) {
    SortMode.CATEGORY ->
        sortedWith(compareBy<ShoppingItemEntity> { Categories.orderOf(it.category) }.thenBy { it.createdAt })
    SortMode.NAME -> sortedBy { it.name.lowercase() }
    SortMode.PRICE -> sortedByDescending { it.estimatedTotal() }
}

fun List<ShoppingItemEntity>.groupedByCategory(): List<Pair<String, List<ShoppingItemEntity>>> =
    groupBy { it.category }
        .toList()
        .sortedBy { (category, _) -> Categories.orderOf(category) }
