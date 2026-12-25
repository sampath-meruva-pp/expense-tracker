package com.sampathmeruva.expensetracker

import com.sampathmeruva.expensetracker.util.Dates
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DatesTest {
    private val india = ZoneId.of("Asia/Kolkata")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(india).toInstant().toEpochMilli()

    @Test
    fun monthRangeCoversLocalMidnightToMidnight() {
        assertEquals(
            at("2026-12-01T00:00") to at("2027-01-01T00:00"),
            Dates.monthRange(YearMonth.of(2026, 12), india),
        )
    }

    @Test
    fun changingTheDateKeepsTheTime() {
        assertEquals(
            at("2026-11-03T01:30"),
            Dates.withDate(at("2026-12-25T01:30"), LocalDate.of(2026, 11, 3), india),
        )
    }

    @Test
    fun pickerRoundTrips() {
        val date = LocalDate.of(2026, 11, 30)
        assertEquals(date, Dates.fromPicker(Dates.toPicker(date)))
    }
}
