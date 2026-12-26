package com.sampathmeruva.expensetracker

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sampathmeruva.expensetracker.backup.ImportResult
import com.sampathmeruva.expensetracker.backup.TotalsBackup
import com.sampathmeruva.expensetracker.backup.TotalsFile
import com.sampathmeruva.expensetracker.data.Category
import com.sampathmeruva.expensetracker.data.Expense
import com.sampathmeruva.expensetracker.data.ExpenseDatabase
import com.sampathmeruva.expensetracker.data.MonthSummary
import com.sampathmeruva.expensetracker.data.Setting
import com.sampathmeruva.expensetracker.security.DatabaseKey
import com.sampathmeruva.expensetracker.sms.SmsTracker
import com.sampathmeruva.expensetracker.util.MonthTotal
import com.sampathmeruva.expensetracker.util.merged
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TotalsBackupTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val nov = YearMonth.of(2026, 11)
    private val dec = YearMonth.of(2026, 12)
    private val exported = File(context.cacheDir, "test.expenses")
    private val opened = mutableListOf<ExpenseDatabase>()

    /** Each name acts as a separate phone. */
    private fun phone(name: String) =
        ExpenseDatabase.open(context, "$name.db", DatabaseKey(context, "test_$name", "$name.bin")).also(opened::add)

    private fun at(month: Int, day: Int) =
        LocalDate.of(2026, month, day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun sms(merchant: String) = "Rs.100.00 debited from A/c XX1234 on 25-12-26 to $merchant"

    private suspend fun ExpenseDatabase.allTotals() =
        (totals().observeSpends().first().map { it.toTotal() } + totals().observeSummaries().first().map(MonthSummary::toTotal)).merged()

    @Before
    @After
    fun clean() {
        opened.forEach { it.close() }
        opened.clear()
        listOf("old", "new").forEach {
            context.deleteDatabase("$it.db")
            File(context.noBackupFilesDir, "$it.bin").delete()
        }
        exported.delete()
        TotalsBackup.autoFile(context).delete()
    }

    @Test
    fun movingToANewPhoneKeepsTheChartsAndCountsNothingTwice() = runBlocking {
        val old = phone("old")
        TotalsBackup.sync(context, old)
        old.totals().saveCategory(Category(name = "Pets", icon = "🐶"))
        val pets = old.categories().observeAll().first().first { it.name == "Pets" }
        old.expenses().insert(Expense(amountPaise = 50_000, categoryId = 1, spentAt = at(11, 5), note = "PRIVATE NOTE"))
        old.expenses().insert(Expense(amountPaise = 20_000, categoryId = pets.id, spentAt = at(12, 2)))
        SmsTracker.handle(old, "AX-HDFCBK-S", sms("UNSORTED SHOP"), at(12, 3))
        TotalsBackup.export(context, old, Uri.fromFile(exported), "long password")
        val until = System.currentTimeMillis()
        assertEquals(ImportResult.AlreadyHere, TotalsBackup.import(context, old, Uri.fromFile(exported), "long password"))

        val new = phone("new")
        new.totals().put(Setting("backup_source", "another-phone"))
        // The new phone already read this copied message before the import.
        SmsTracker.handle(new, "AX-HDFCBK-S", sms("UNSORTED SHOP"), at(12, 3))
        assertEquals(ImportResult.WrongPassword, TotalsBackup.import(context, new, Uri.fromFile(exported), "wrong password"))
        assertEquals(ImportResult.Added(2, emptySet()), TotalsBackup.import(context, new, Uri.fromFile(exported), "long password"))

        val expected = listOf(
            MonthTotal(dec, "Pets", "🐶", 20_000),
            MonthTotal(dec, "Uncategorised", "❔", 10_000),
            MonthTotal(nov, "Food", "🍔", 50_000),
        )
        assertEquals(expected, new.allTotals())
        assertTrue("already in the totals", new.pending().observeAll().first().isEmpty())
        assertTrue(new.categories().observeAll().first().any { it.name == "Pets" })
        assertNull("old message", SmsTracker.handle(new, "AX-HDFCBK-S", sms("OLD SHOP"), at(11, 9)))
        assertNotNull("new message", SmsTracker.handle(new, "AX-HDFCBK-S", sms("NEW SHOP"), until + 60_000))
        assertEquals(ImportResult.AlreadyHere, TotalsBackup.import(context, new, Uri.fromFile(exported), "long password"))
    }

    @Test
    fun aMonthWithItsOwnExpensesIsLeftAlone() = runBlocking {
        val db = phone("new")
        db.expenses().insert(Expense(amountPaise = 700, categoryId = 1, spentAt = at(12, 5)))
        val kept = db.totals().addBackup(at(12, 20), listOf(MonthTotal(nov, "Food", "🍔", 500), MonthTotal(dec, "Food", "🍔", 700)))
        assertEquals(setOf(dec), kept)
        assertEquals(listOf(700L, 500L), db.allTotals().map { it.amountPaise })
        assertNull(SmsTracker.handle(db, "AX-HDFCBK-S", sms("SHOP A"), at(11, 9)))
        assertNotNull(SmsTracker.handle(db, "AX-HDFCBK-S", sms("SHOP B"), at(12, 9)))
    }

    @Test
    fun automaticFileHoldsOnlyFinishedMonthsAndNoDetails() = runBlocking {
        val db = phone("old")
        val lastMonth = YearMonth.now().minusMonths(1).atDay(10).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        db.expenses().insert(Expense(amountPaise = 123, categoryId = 1, spentAt = lastMonth, note = "PRIVATE NOTE", merchant = "Secret Shop", bank = "HDFC Bank", last4 = "9876"))
        db.expenses().insert(Expense(amountPaise = 456, categoryId = 2, spentAt = System.currentTimeMillis()))
        TotalsBackup.sync(context, db)

        val text = TotalsBackup.autoFile(context).readText()
        assertEquals(listOf(123L), TotalsFile.decode(text, System.currentTimeMillis()).totals.map { it.amountPaise })
        listOf("PRIVATE", "Secret", "HDFC", "9876").forEach { assertFalse(it, text.contains(it)) }

        // A fresh install finds the file Android restored.
        val fresh = phone("new")
        TotalsBackup.sync(context, fresh)
        assertEquals(listOf(123L), fresh.allTotals().map { it.amountPaise })

        fresh.totals().put(Setting(TotalsBackup.AUTO, "off"))
        TotalsBackup.sync(context, fresh)
        assertFalse(TotalsBackup.autoFile(context).exists())
    }

    @Test
    fun renamingACategoryAlsoRenamesItsBackupTotals() = runBlocking {
        val db = phone("new")
        db.totals().addBackup(at(12, 1), listOf(MonthTotal(nov, "Food", "🍔", 500)))
        val food = db.categories().observeAll().first().first { it.name == "Food" }
        db.totals().saveCategory(food.copy(name = "Meals"))
        assertEquals(listOf(MonthTotal(nov, "Meals", "🍔", 500)), db.allTotals())
    }
}
