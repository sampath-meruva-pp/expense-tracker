package com.sampathmeruva.expensetracker.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sampathmeruva.expensetracker.security.DatabaseKey
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Dao
interface ExpenseDao {
    @Query(
        """SELECT e.id, e.amountPaise, e.categoryId, e.spentAt, e.note, e.merchant, e.bank, e.last4,
                  c.name AS categoryName, c.icon AS categoryIcon
           FROM expenses e JOIN categories c ON c.id = e.categoryId
           WHERE e.spentAt >= :from AND e.spentAt < :until
           ORDER BY e.spentAt DESC, e.id DESC""",
    )
    fun observeBetween(from: Long, until: Long): Flow<List<ExpenseRow>>

    /** [text] must have its LIKE wildcards escaped with a backslash. */
    @Query(
        """SELECT e.id, e.amountPaise, e.categoryId, e.spentAt, e.note, e.merchant, e.bank, e.last4,
                  c.name AS categoryName, c.icon AS categoryIcon
           FROM expenses e JOIN categories c ON c.id = e.categoryId
           WHERE e.merchant LIKE '%' || :text || '%' ESCAPE '\' OR e.note LIKE '%' || :text || '%' ESCAPE '\'
              OR c.name LIKE '%' || :text || '%' ESCAPE '\' OR e.bank LIKE '%' || :text || '%' ESCAPE '\'
              OR e.amountPaise = :amountPaise
           ORDER BY e.spentAt DESC, e.id DESC""",
    )
    fun search(text: String, amountPaise: Long): Flow<List<ExpenseRow>>

    @Insert
    suspend fun insert(expense: Expense): Long

    @Update
    suspend fun update(expense: Expense)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY id")
    fun observeAll(): Flow<List<Category>>

    @Insert
    suspend fun insert(category: Category): Long

    @Update
    suspend fun update(category: Category)
}

@Dao
abstract class PendingDao {
    @Query("SELECT * FROM pending_expenses ORDER BY spentAt DESC, id DESC")
    abstract fun observeAll(): Flow<List<PendingExpense>>

    @Query("SELECT * FROM pending_expenses WHERE id = :id")
    abstract suspend fun find(id: Long): PendingExpense?

    @Query("DELETE FROM pending_expenses WHERE id = :id")
    abstract suspend fun remove(id: Long): Int

    /** Adds a debit from an SMS. Returns its id, or null if it was already handled. */
    @Transaction
    open suspend fun addFromSms(expense: PendingExpense, seen: SeenSms): Long? {
        val known = countSms(seen.smsHash, seen.receivedAt - SAME_SMS_MS, seen.receivedAt + SAME_SMS_MS) > 0 ||
            (seen.referenceHash != null && countReference(seen.referenceHash) > 0)
        if (known) return null
        insertSeen(seen)
        return insert(expense)
    }

    /** Turns a pending debit into an expense. Null if it was already dealt with. */
    @Transaction
    open suspend fun categorise(id: Long, categoryId: Long): PendingExpense? {
        val pending = find(id) ?: return null
        insertExpense(
            Expense(
                amountPaise = pending.amountPaise,
                categoryId = categoryId,
                spentAt = pending.spentAt,
                merchant = pending.merchant,
                bank = pending.bank,
                last4 = pending.last4,
            ),
        )
        remove(id)
        return pending
    }

    @Transaction
    open suspend fun categoriseAll(ids: List<Long>, categoryId: Long) = ids.forEach { categorise(it, categoryId) }

    @Transaction
    open suspend fun removeAll(ids: List<Long>) = ids.forEach { remove(it) }

    /** Visible categories, best guess first: last used for this merchant, then most used. */
    @Query(
        """SELECT c.* FROM categories c WHERE c.hidden = 0
           ORDER BY c.id = (SELECT categoryId FROM expenses WHERE merchant = :merchant
                            ORDER BY spentAt DESC, id DESC LIMIT 1) DESC,
                    (SELECT COUNT(*) FROM expenses e WHERE e.categoryId = c.id) DESC, c.id
           LIMIT :limit""",
    )
    abstract suspend fun suggestCategories(merchant: String?, limit: Int): List<Category>

    @Query("SELECT COUNT(*) FROM seen_sms WHERE smsHash = :hash AND receivedAt BETWEEN :from AND :to")
    protected abstract suspend fun countSms(hash: String, from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM seen_sms WHERE referenceHash = :hash")
    protected abstract suspend fun countReference(hash: String): Int

    @Insert
    protected abstract suspend fun insertSeen(seen: SeenSms)

    @Insert
    protected abstract suspend fun insert(expense: PendingExpense): Long

    @Insert
    protected abstract suspend fun insertExpense(expense: Expense)

    private companion object {
        /** The live message and its inbox copy can carry slightly different times. */
        const val SAME_SMS_MS = 10 * 60_000L
    }
}

@Database(
    entities = [Expense::class, Category::class, PendingExpense::class, SeenSms::class, MonthSummary::class, Setting::class],
    version = 3,
    exportSchema = true,
)
abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun expenses(): ExpenseDao
    abstract fun categories(): CategoryDao
    abstract fun pending(): PendingDao
    abstract fun totals(): TotalsDao

    companion object {
        const val FILE_NAME = "expenses.db"

        /** Reads the key and opens the database. Call it off the main thread. */
        fun open(
            context: Context,
            fileName: String = FILE_NAME,
            databaseKey: DatabaseKey = DatabaseKey(context),
        ): ExpenseDatabase {
            System.loadLibrary("sqlcipher")
            val key = databaseKey.getOrCreate(context.getDatabasePath(fileName).exists())
            // The x'..' form hands SQLCipher the 256-bit key itself instead of a password.
            val rawKey = "x'" + key.joinToString("") { "%02x".format(it) } + "'"
            return Room.databaseBuilder(context, ExpenseDatabase::class.java, fileName)
                .openHelperFactory(SupportOpenHelperFactory(rawKey.toByteArray(Charsets.US_ASCII)))
                .addMigrations(AddSmsTracking, AddTotals)
                .addCallback(SeedCategories)
                .build()
        }
    }

    private object SeedCategories : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            DefaultCategories.all.forEach { (icon, name) ->
                db.execSQL(
                    "INSERT INTO categories (name, icon, hidden) VALUES (?, ?, 0)",
                    arrayOf<Any>(name, icon),
                )
            }
        }
    }

    private object AddSmsTracking : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            listOf("merchant", "bank", "last4").forEach { db.execSQL("ALTER TABLE expenses ADD COLUMN $it TEXT") }
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `pending_expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`amountPaise` INTEGER NOT NULL, `spentAt` INTEGER NOT NULL, `merchant` TEXT, `bank` TEXT, `last4` TEXT)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `seen_sms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`smsHash` TEXT NOT NULL, `referenceHash` TEXT, `receivedAt` INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_seen_sms_smsHash` ON `seen_sms` (`smsHash`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_seen_sms_referenceHash` ON `seen_sms` (`referenceHash`)")
        }
    }

    private object AddTotals : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `month_summaries` (`month` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                    "`icon` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, PRIMARY KEY(`month`, `category`))",
            )
            db.execSQL("CREATE TABLE IF NOT EXISTS `settings` (`name` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`name`))")
        }
    }
}
