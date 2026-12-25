package com.sampathmeruva.expensetracker

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sampathmeruva.expensetracker.data.DefaultCategories
import com.sampathmeruva.expensetracker.data.Expense
import com.sampathmeruva.expensetracker.data.ExpenseDatabase
import com.sampathmeruva.expensetracker.security.DatabaseKey
import com.sampathmeruva.expensetracker.security.DatabaseKeyLostException
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptionTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "encryption-test.db"
    private val keyName = "encryption-test.bin"
    private val secret = "SECRET-NOTE-12345"

    private fun open() = ExpenseDatabase.open(context, dbName, DatabaseKey(context, "encryption_test", keyName))

    @Before
    @After
    fun clean() {
        context.deleteDatabase(dbName)
        File(context.noBackupFilesDir, keyName).delete()
    }

    private fun writeExpense() = runBlocking {
        val db = open()
        assertEquals(DefaultCategories.all.size, db.categories().observeAll().first().size)
        db.expenses().insert(Expense(amountPaise = 25_000, categoryId = 1, spentAt = 1_000, note = secret))
        db.close()
    }

    @Test
    fun dataIsUnreadableOnDiskAndReopensWithTheStoredKey() = runBlocking {
        writeExpense()
        val folder = context.getDatabasePath(dbName).parentFile!!
        val files = folder.listFiles { f -> f.name.startsWith(dbName) }!!
        assertFalse(files.isEmpty())
        files.forEach {
            val raw = String(it.readBytes(), Charsets.ISO_8859_1)
            assertFalse("${it.name} is a plain SQLite file", raw.startsWith("SQLite format 3"))
            assertFalse("${it.name} leaks the note", raw.contains(secret))
        }

        val db = open()
        val row = db.expenses().observeBetween(0, 2_000).first().single()
        db.close()
        assertEquals(secret, row.note)
        assertEquals(25_000L, row.amountPaise)
        assertEquals("Food", row.categoryName)
    }

    @Test
    fun aMissingKeyNeverReplacesExistingData() {
        writeExpense()
        File(context.noBackupFilesDir, keyName).delete()
        assertThrows(DatabaseKeyLostException::class.java) { open() }
    }

    @Test
    fun appHasNoInternetPermission() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertFalse(info.requestedPermissions.orEmpty().contains("android.permission.INTERNET"))
    }
}
