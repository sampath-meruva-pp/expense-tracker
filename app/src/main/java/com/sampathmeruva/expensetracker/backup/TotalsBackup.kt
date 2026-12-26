package com.sampathmeruva.expensetracker.backup

import android.content.Context
import android.net.Uri
import com.sampathmeruva.expensetracker.data.ExpenseDatabase
import com.sampathmeruva.expensetracker.data.Setting
import com.sampathmeruva.expensetracker.util.Dates
import com.sampathmeruva.expensetracker.util.merged
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface ImportResult {
    /** [kept] are months left alone because this phone has their expenses. */
    data class Added(val months: Int, val kept: Set<YearMonth>) : ImportResult
    data object AlreadyHere : ImportResult
    data object WrongPassword : ImportResult
}

object TotalsBackup {
    /** Turned off when "off"; on otherwise. */
    const val AUTO = "auto_backup"
    private const val SOURCE = "backup_source"
    private const val MAX_FILE = 2_000_000

    /** The one file that Android's own backup may copy. See res/xml/data_extraction_rules.xml. */
    fun autoFile(context: Context) = File(context.filesDir, "backup/monthly_totals.txt")

    /**
     * Runs when the app opens, before the inbox scan. On a new phone it first loads the file
     * Android restored. Then it keeps the file at the totals of all finished months.
     */
    suspend fun sync(context: Context, db: ExpenseDatabase) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val file = autoFile(context)
        if (db.totals().setting(SOURCE) == null) {
            if (file.exists()) {
                try {
                    val restored = TotalsFile.decode(file.readText(), now)
                    db.totals().addBackup(restored.upTo, restored.totals)
                } catch (e: BadTotalsFileException) {
                    // Nothing usable was restored, so start fresh.
                }
            }
            db.totals().put(Setting(SOURCE, UUID.randomUUID().toString()))
        }
        if (db.totals().setting(AUTO) == "off") {
            file.delete()
            return@withContext
        }
        val monthStart = Dates.monthRange(YearMonth.now()).first
        val text = build(db, monthStart).encode()
        if (file.exists() && file.readText() == text) return@withContext
        // Written elsewhere first, so a backup never sees half a file.
        val draft = File(context.noBackupFilesDir, "monthly_totals.tmp")
        draft.writeText(text)
        file.parentFile?.mkdirs()
        check(draft.renameTo(file)) { "Could not save the totals file" }
    }

    /** Writes all totals up to now, locked with [password], to a place the user picked. */
    suspend fun export(context: Context, db: ExpenseDatabase, to: Uri, password: String) = withContext(Dispatchers.IO) {
        val locked = PasswordLock.lock(build(db, System.currentTimeMillis()).encode(), password)
        val out = context.contentResolver.openOutputStream(to, "wt") ?: error("Could not open the file")
        out.use { it.write(locked) }
    }

    suspend fun import(context: Context, db: ExpenseDatabase, from: Uri, password: String): ImportResult = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(from) ?: error("Could not open the file")
        val bytes = input.use { it.readNBytesCompat(MAX_FILE + 1) }
        if (bytes.size > MAX_FILE) throw BadTotalsFileException("Not an Expense Tracker totals file")
        val text = PasswordLock.unlock(bytes, password) ?: return@withContext ImportResult.WrongPassword
        val file = TotalsFile.decode(text, System.currentTimeMillis())
        // This phone's own expenses are the originals of that file.
        if (file.source == db.totals().setting(SOURCE)) return@withContext ImportResult.AlreadyHere
        val kept = db.totals().addBackup(file.upTo, file.totals) ?: return@withContext ImportResult.AlreadyHere
        ImportResult.Added(file.totals.map { it.month }.toSet().size - kept.size, kept)
    }

    private suspend fun build(db: ExpenseDatabase, until: Long) =
        TotalsFile(until, db.totals().setting(SOURCE).orEmpty(), db.totals().totalsBefore(until).merged())

    /** InputStream.readNBytes needs Android 13. */
    private fun InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (out.size() < limit) {
            val count = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (count < 0) break
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }
}
