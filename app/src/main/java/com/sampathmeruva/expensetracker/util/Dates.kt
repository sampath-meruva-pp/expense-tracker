package com.sampathmeruva.expensetracker.util

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

object Dates {
    /** Start of the month (inclusive) to start of the next (exclusive), in epoch millis. */
    fun monthRange(month: YearMonth, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> =
        month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() to
            month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun toDate(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** Moves [millis] to [date] and keeps the time of day. */
    fun withDate(millis: Long, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.atTime(Instant.ofEpochMilli(millis).atZone(zone).toLocalTime())
            .atZone(zone).toInstant().toEpochMilli()

    // The Material date picker works in UTC midnights.
    fun toPicker(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun fromPicker(millis: Long): LocalDate = toDate(millis, ZoneOffset.UTC)
}
