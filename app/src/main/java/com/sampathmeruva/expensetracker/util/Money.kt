package com.sampathmeruva.expensetracker.util

/** Amounts are held as whole paise, so totals never pick up rounding errors. */
object Money {
    private const val MAX_PAISE = 99_99_99_999_99L
    private val AMOUNT = Regex("""(\d+)(?:\.(\d{0,2}))?|\.(\d{1,2})""")

    /** Returns paise, or null when [text] is not a valid amount above zero. */
    fun parse(text: String): Long? {
        val clean = text.trim().removePrefix("₹").replace(",", "").trim()
        val match = AMOUNT.matchEntire(clean) ?: return null
        val rupees = match.groupValues[1].ifEmpty { "0" }.toLongOrNull() ?: return null
        val fraction = match.groupValues[2].ifEmpty { match.groupValues[3] }.padEnd(2, '0').toLong()
        if (rupees > MAX_PAISE / 100) return null
        return (rupees * 100 + fraction).takeIf { it in 1..MAX_PAISE }
    }

    /** ₹1,23,456 or ₹1,23,456.50, with Indian digit grouping. */
    fun format(paise: Long): String = "₹" + group(paise / 100) + decimals(paise)

    /** Plain digits for an edit box, such as 250 or 250.50. */
    fun toInput(paise: Long): String = (paise / 100).toString() + decimals(paise)

    private fun decimals(paise: Long): String =
        (paise % 100).let { if (it == 0L) "" else "." + it.toString().padStart(2, '0') }

    private fun group(rupees: Long): String {
        val digits = rupees.toString()
        if (digits.length <= 3) return digits
        val head = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
        return head + "," + digits.takeLast(3)
    }
}
