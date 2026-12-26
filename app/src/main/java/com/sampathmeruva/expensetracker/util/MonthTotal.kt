package com.sampathmeruva.expensetracker.util

import java.time.YearMonth

/** What was spent in one category in one month. */
data class MonthTotal(val month: YearMonth, val category: String, val icon: String, val amountPaise: Long)

/** Adds up entries for the same month and category, newest month and largest amount first. */
fun List<MonthTotal>.merged(): List<MonthTotal> =
    groupBy { it.month to it.category.lowercase() }
        .map { (_, same) -> same.first().copy(amountPaise = same.sumOf { it.amountPaise }) }
        .sortedWith(compareByDescending<MonthTotal> { it.month }.thenByDescending { it.amountPaise }.thenBy { it.category })

/** The categories picked in Charts: either only these, or everything except these. */
data class CategoryFilter(val names: Set<String> = emptySet(), val except: Boolean = false) {
    /** With nothing picked, everything counts. */
    fun includes(category: String): Boolean = names.isEmpty() || (category in names) != except

    fun toggle(category: String): CategoryFilter {
        val changed = if (category in names) names - category else names + category
        return if (changed.isEmpty()) CategoryFilter() else copy(names = changed)
    }

    fun label(): String? = when {
        names.isEmpty() -> null
        except -> "All except " + names.sorted().joinToString(", ")
        else -> names.sorted().joinToString(" + ")
    }
}
