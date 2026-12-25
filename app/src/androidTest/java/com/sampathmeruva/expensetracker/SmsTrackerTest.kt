package com.sampathmeruva.expensetracker

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.sampathmeruva.expensetracker.data.ExpenseDatabase
import com.sampathmeruva.expensetracker.security.DatabaseKey
import com.sampathmeruva.expensetracker.sms.SmsTracker
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Messages here are made up. */
@RunWith(AndroidJUnit4::class)
class SmsTrackerTest {
    @get:Rule
    val permissions: GrantPermissionRule =
        GrantPermissionRule.grant(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS)

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "sms-test.db"
    private val keyName = "sms-test.bin"
    private val key = DatabaseKey(context, "sms_test", keyName)
    private val sender = "AX-HDFCBK-S"
    private val now = System.currentTimeMillis()

    private fun open() = ExpenseDatabase.open(context, dbName, key)
    private fun spent(merchant: String, extra: String = "") =
        "Rs.250.00 debited from A/c XX1234 on 25-12-26 to $merchant $extra"

    @Before
    @After
    fun clean() {
        context.deleteDatabase(dbName)
        File(context.noBackupFilesDir, keyName).delete()
    }

    @Test
    fun aMessageIsCountedOnceEvenAfterItsExpenseIsDeleted() = runBlocking {
        val db = open()
        val first = SmsTracker.handle(db, sender, spent("SWIGGY"), now)!!
        assertNull("inbox copy", SmsTracker.handle(db, sender, spent("SWIGGY") + "\n", now + 3_000))

        db.pending().categorise(first.id, 1)
        assertNull("second tap", db.pending().categorise(first.id, 2))
        val row = db.expenses().observeBetween(0, Long.MAX_VALUE).first().single()
        assertEquals(listOf("Food", "Swiggy", "HDFC Bank", "1234"), listOf(row.categoryName, row.merchant, row.bank, row.last4))

        db.expenses().delete(row.id)
        assertNull("rescan", SmsTracker.handle(db, sender, spent("SWIGGY"), now))
        assertTrue(db.pending().observeAll().first().isEmpty())
        db.close()
    }

    @Test
    fun twoMessagesAboutOnePaymentCountOnceButRepeatPurchasesCountTwice() = runBlocking {
        val db = open()
        assertNotNull(SmsTracker.handle(db, sender, spent("ZEPTO", "Ref 600000000001"), now))
        assertNull(SmsTracker.handle(db, sender, "Sent Rs.250 from A/c XX1234 to ZEPTO. Ref 600000000001", now))
        assertNotNull(SmsTracker.handle(db, sender, spent("METRO"), now))
        assertNotNull(SmsTracker.handle(db, sender, spent("METRO"), now + 3_600_000))
        assertEquals(3, db.pending().observeAll().first().size)
        db.close()
    }

    @Test
    fun suggestsTheMerchantsLastCategoryFirstAndSkipsHiddenOnes() = runBlocking {
        val db = open()
        val categories = db.categories().observeAll().first()
        val fuel = categories.first { it.name == "Fuel" }
        val pending = SmsTracker.handle(db, sender, spent("SHELL"), now)!!
        db.pending().categorise(pending.id, fuel.id)

        assertEquals("Fuel", db.pending().suggestCategories("Shell", 3).first().name)
        assertEquals(3, db.pending().suggestCategories(null, 3).size)
        db.categories().update(fuel.copy(hidden = true))
        assertTrue(db.pending().suggestCategories("Shell", 20).none { it.name == "Fuel" })
        db.close()
    }

    @Test
    fun scansTheInboxOnlyOnce() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("fakeSms") == "true")
        val db = open()
        assertEquals(1, SmsTracker.scanInbox(context, db))
        assertEquals(0, SmsTracker.scanInbox(context, db))
        val found = db.pending().observeAll().first().single()
        assertEquals(25_000L, found.amountPaise)
        assertEquals("Swiggy", found.merchant)
        db.close()
    }

    @Test
    fun phaseOneDataSurvivesTheUpgrade() = runBlocking {
        System.loadLibrary("sqlcipher")
        val raw = "x'" + key.getOrCreate(false).joinToString("") { "%02x".format(it) } + "'"
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `icon` TEXT NOT NULL, `hidden` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amountPaise` INTEGER NOT NULL, `categoryId` INTEGER NOT NULL, `spentAt` INTEGER NOT NULL, `note` TEXT NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )")
                db.execSQL("CREATE INDEX `index_expenses_categoryId` ON `expenses` (`categoryId`)")
                db.execSQL("CREATE INDEX `index_expenses_spentAt` ON `expenses` (`spentAt`)")
                db.execSQL("INSERT INTO categories VALUES (1, 'Food', 'F', 0)")
                db.execSQL("INSERT INTO expenses VALUES (1, 12345, 1, 1000, 'old note')")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        SupportOpenHelperFactory(raw.toByteArray()).create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(dbName).callback(callback).build(),
        ).use { it.writableDatabase }

        val db = open()
        val row = db.expenses().observeBetween(0, 2_000).first().single()
        assertEquals(12_345L, row.amountPaise)
        assertEquals("old note", row.note)
        assertNull(row.merchant)
        db.close()
    }
}
