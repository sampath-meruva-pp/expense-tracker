package com.sampathmeruva.expensetracker.util

import java.time.YearMonth

/** What was spent in one category in one month. */
data class MonthTotal(val month: YearMonth, val category: String, val icon: String, val amountPaise: Long)

/** Adds up entries for the same month and category, newest month and largest amount first. */
fun List<MonthTotal>.merged(): List<MonthTotal> =
    groupBy { it.month to it.category.lowercase() }
        .map { (_, same) -> same.first().copy(amountPaise = same.sumOf { it.amountPaise }) }
        .sortedWith(compareByDescending<MonthTotal> { it.month }.thenByDescending { it.amountPaise }.thenBy { it.category })
