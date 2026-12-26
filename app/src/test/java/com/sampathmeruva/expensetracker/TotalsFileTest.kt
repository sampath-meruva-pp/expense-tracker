package com.sampathmeruva.expensetracker

import com.sampathmeruva.expensetracker.backup.BadTotalsFileException
import com.sampathmeruva.expensetracker.backup.PasswordLock
import com.sampathmeruva.expensetracker.backup.TotalsFile
import com.sampathmeruva.expensetracker.util.MonthTotal
import com.sampathmeruva.expensetracker.util.merged
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TotalsFileTest {
    private val nov = YearMonth.of(2026, 11)
    private val dec = YearMonth.of(2026, 12)
    private val now = 1_800_000_000_000L
    private val file = TotalsFile(
        now, "abc",
        listOf(MonthTotal(dec, "Fuel", "⛽", 300_000), MonthTotal(nov, "Food", "🍔", 820_050)),
    )

    @Test
    fun fileRoundTrips() = assertEquals(file, TotalsFile.decode(file.encode(), now))

    @Test
    fun tabsInNamesCannotBreakTheFile() {
        val odd = file.copy(totals = listOf(MonthTotal(nov, "Food\tand\nfun", "🍔", 5)))
        assertEquals("Food and fun", TotalsFile.decode(odd.encode(), now).totals.single().category)
    }

    @Test
    fun rejectsDamagedFiles() {
        val good = file.encode()
        listOf(
            "", "hello", good.replace("totals 1", "totals 9"), good.replace("2026-11", "2026-13"),
            good.replace("820050", "-5"), good.replace("820050", "x"), good.replace("Food", ""),
            good.replace("upTo\t$now", "upTo\t${now + 200_000_000}"),
        ).forEach { assertThrows(it, BadTotalsFileException::class.java) { TotalsFile.decode(it, now) } }
    }

    @Test
    fun sameCategoryIsAddedUp() {
        val merged = listOf(MonthTotal(nov, "Food", "🍔", 1), MonthTotal(nov, "food", "🍔", 2), MonthTotal(dec, "Food", "🍔", 4)).merged()
        assertEquals(listOf(4L, 3L), merged.map { it.amountPaise })
    }

    @Test
    fun passwordProtectsTheFile() {
        val locked = PasswordLock.lock("secret totals", "correct horse")
        assertFalse(String(locked, Charsets.ISO_8859_1).contains("secret"))
        assertEquals("secret totals", PasswordLock.unlock(locked, "correct horse"))
        assertNull(PasswordLock.unlock(locked, "wrong horse"))
        locked[locked.size - 1] = (locked.last() + 1).toByte()
        assertNull(PasswordLock.unlock(locked, "correct horse"))
        assertThrows(BadTotalsFileException::class.java) { PasswordLock.unlock(ByteArray(100), "x") }
    }
}
