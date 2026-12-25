package com.sampathmeruva.expensetracker.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sampathmeruva.expensetracker.security.DatabaseKey
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Dao
interface ExpenseDao {
    @Query(
        """SELECT e.id, e.amountPaise, e.categoryId, e.spentAt, e.note,
                  c.name AS categoryName, c.icon AS categoryIcon
           FROM expenses e JOIN categories c ON c.id = e.categoryId
           WHERE e.spentAt >= :from AND e.spentAt < :until
           ORDER BY e.spentAt DESC, e.id DESC""",
    )
    fun observeBetween(from: Long, until: Long): Flow<List<ExpenseRow>>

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

@Database(entities = [Expense::class, Category::class], version = 1, exportSchema = true)
abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun expenses(): ExpenseDao
    abstract fun categories(): CategoryDao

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
}
