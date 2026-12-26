package com.sampathmeruva.expensetracker.backup

import com.sampathmeruva.expensetracker.util.MonthTotal
import com.sampathmeruva.expensetracker.util.merged
import java.time.YearMonth

class BadTotalsFileException(message: String) : Exception(message)

/**
 * The only data that ever leaves the phone: one line per month and category.
 *
 * @property upTo every expense before this moment is in the totals, and none after it
 * @property source random ID of the app install that made the file
 */
data class TotalsFile(val upTo: Long, val source: String, val totals: List<MonthTotal>) {

    fun encode(): String = buildString {
        append(HEADER).append('\n')
        append("upTo\t").append(upTo).append('\n')
        append("source\t").append(source).append('\n')
        totals.forEach { append(listOf(it.month, clean(it.category), clean(it.icon), it.amountPaise).joinToString("\t")).append('\n') }
    }

    companion object {
        private const val HEADER = "expense-tracker-totals 1"
        private const val DAY_MS = 86_400_000L
        private const val MAX_LINES = 20_000
        private const val MAX_PAISE = 1_000_000_000_000_000L

        private fun clean(text: String) = text.replace(Regex("[\\t\\r\\n]"), " ")

        /** Checks everything, because a bad date here could hide later expenses. */
        fun decode(text: String, now: Long): TotalsFile {
            val lines = text.trimEnd('\n').split("\n")
            if (lines.size < 3 || lines.size > MAX_LINES || lines[0] != HEADER) bad("Not an Expense Tracker totals file")
            val upTo = lines[1].removePrefix("upTo\t").toLongOrNull() ?: bad("Missing date")
            if (upTo <= 0 || upTo > now + DAY_MS) bad("Date out of range")
            val source = lines[2].removePrefix("source\t")
            val totals = lines.drop(3).map { line ->
                val parts = line.split("\t")
                if (parts.size != 4) bad("Damaged line")
                val month = runCatching { YearMonth.parse(parts[0]) }.getOrNull() ?: bad("Damaged month")
                val amount = parts[3].toLongOrNull()?.takeIf { it in 1..MAX_PAISE } ?: bad("Damaged amount")
                if (parts[1].isBlank() || parts[1].length > 60 || parts[2].length > 24) bad("Damaged category")
                MonthTotal(month, parts[1], parts[2], amount)
            }
            return TotalsFile(upTo, source, totals.merged())
        }

        private fun bad(message: String): Nothing = throw BadTotalsFileException(message)
    }
}
