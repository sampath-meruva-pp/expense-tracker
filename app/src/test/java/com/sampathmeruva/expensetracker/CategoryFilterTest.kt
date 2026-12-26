package com.sampathmeruva.expensetracker

import com.sampathmeruva.expensetracker.util.CategoryFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryFilterTest {
    private val all = listOf("Food", "Fuel", "Rent", "EMI")
    private fun CategoryFilter.kept() = all.filter(::includes)

    @Test
    fun nothingPickedMeansEverything() {
        assertEquals(all, CategoryFilter().kept())
        assertNull(CategoryFilter().label())
    }

    @Test
    fun combinesSeveralCategories() {
        val filter = CategoryFilter().toggle("Fuel").toggle("Food")
        assertEquals(listOf("Food", "Fuel"), filter.kept())
        assertEquals("Food + Fuel", filter.label())
    }

    @Test
    fun leavesSeveralCategoriesOut() {
        val filter = CategoryFilter().toggle("Rent").toggle("EMI").copy(except = true)
        assertEquals(listOf("Food", "Fuel"), filter.kept())
        assertEquals("All except EMI, Rent", filter.label())
    }

    @Test
    fun removingTheLastOneStartsOver() =
        assertEquals(CategoryFilter(), CategoryFilter(setOf("Rent"), except = true).toggle("Rent"))
}
