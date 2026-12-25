package com.sampathmeruva.expensetracker

import com.sampathmeruva.expensetracker.util.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun parsesValidAmounts() {
        assertEquals(25_000L, Money.parse("250"))
        assertEquals(25_050L, Money.parse("250.5"))
        assertEquals(25_005L, Money.parse("250.05"))
        assertEquals(25_000L, Money.parse("250."))
        assertEquals(50L, Money.parse(".5"))
        assertEquals(1_23_456_50L, Money.parse(" ₹1,23,456.50 "))
        assertEquals(99_99_99_999_99L, Money.parse("999999999.99"))
    }

    @Test
    fun rejectsInvalidAmounts() {
        listOf("", ".", "0", "0.00", "-5", "abc", "1.234", "1.2.3", "1000000000", "9".repeat(30))
            .forEach { assertNull("'$it' should be rejected", Money.parse(it)) }
    }

    @Test
    fun formatsWithIndianGrouping() {
        assertEquals("₹0", Money.format(0))
        assertEquals("₹999", Money.format(999_00))
        assertEquals("₹1,000", Money.format(1_000_00))
        assertEquals("₹12,345.05", Money.format(12_345_05))
        assertEquals("₹1,23,456", Money.format(1_23_456_00))
        assertEquals("₹12,34,56,789.50", Money.format(12_34_56_789_50))
    }

    @Test
    fun inputTextRoundTrips() {
        listOf(1L, 50L, 25_000L, 25_050L, 1_23_456_05L).forEach {
            assertEquals(it, Money.parse(Money.toInput(it)))
        }
    }
}
