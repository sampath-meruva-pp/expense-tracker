package com.sampathmeruva.expensetracker.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.sampathmeruva.expensetracker.util.Dates
import com.sampathmeruva.expensetracker.util.MonthTotal
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

/** A monthly total that came from a backup. Its individual expenses aren't on this phone. */
@Entity(tableName = "month_summaries", primaryKeys = ["month", "category"])
data class MonthSummary(
    /** Like 2026-11. */
    val month: String,
    val category: String,
    val icon: String,
    val amountPaise: Long,
) {
    fun toTotal() = MonthTotal(YearMonth.parse(month), category, icon, amountPaise)
}

@Entity(tableName = "settings")
data class Setting(@PrimaryKey val name: String, val value: String)

data class Spend(val spentAt: Long, val amountPaise: Long, val category: String, val icon: String) {
    fun toTotal() = MonthTotal(YearMonth.from(Dates.toDate(spentAt)), category, icon, amountPaise)
}

@Dao
abstract class TotalsDao {
    @Query("SELECT e.spentAt, e.amountPaise, c.name AS category, c.icon FROM expenses e JOIN categories c ON c.id = e.categoryId")
    abstract fun observeSpends(): Flow<List<Spend>>

    @Query("SELECT * FROM month_summaries")
    abstract fun observeSummaries(): Flow<List<MonthSummary>>

    @Query("SELECT value FROM settings WHERE name = :name")
    abstract fun observeSetting(name: String): Flow<String?>

    @Query("SELECT value FROM settings WHERE name = :name")
    abstract suspend fun setting(name: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun put(setting: Setting)

    /** Everything spent before [until], including debits still waiting for a category. */
    @Transaction
    open suspend fun totalsBefore(until: Long): List<MonthTotal> {
        val untilMonth = YearMonth.from(Dates.toDate(until - 1))
        return spendsBefore(until).map(Spend::toTotal) +
            pendingBefore(until).map { Spend(it.spentAt, it.amountPaise, UNCATEGORISED, "❔").toTotal() } +
            summaries().map(MonthSummary::toTotal).filter { it.month <= untilMonth }
    }

    /** True if a backup's totals already contain anything spent at [time]. */
    suspend fun isCovered(time: Long): Boolean {
        val upTo = setting(COVERED_UP_TO)?.toLong() ?: return false
        return time < (exceptions()[YearMonth.from(Dates.toDate(time))] ?: upTo)
    }

    /**
     * Adds a backup's totals. A month that already has its own expenses here is left alone,
     * so nothing is counted twice. Returns the months left alone, or null if this phone
     * already has totals that are at least as new.
     */
    @Transaction
    open suspend fun addBackup(upTo: Long, totals: List<MonthTotal>): Set<YearMonth>? {
        val before = setting(COVERED_UP_TO)?.toLong() ?: 0
        if (upTo <= before) return null
        val exceptions = exceptions().toMutableMap()
        val ownMonths = spendsBefore(upTo).map { it.toTotal().month }.toSet()
        ownMonths.forEach { exceptions[it] = exceptions[it] ?: before }

        val incoming = totals.filter { it.month !in ownMonths }
        incoming.map { it.month }.toSet().forEach {
            deleteSummaries(it.toString())
            exceptions.remove(it)
        }
        insertSummaries(incoming.map { MonthSummary(it.month.toString(), it.category, it.icon, it.amountPaise) })

        // The totals include these, whether or not they had a category.
        pendingBefore(upTo).filter { YearMonth.from(Dates.toDate(it.spentAt)) !in ownMonths }.forEach { deletePending(it.id) }

        val known = categories().map { it.name.lowercase() }.toSet()
        incoming.distinctBy { it.category.lowercase() }
            .filter { it.category != UNCATEGORISED && it.category.lowercase() !in known }
            .forEach { insertCategory(Category(name = it.category, icon = it.icon)) }

        put(Setting(COVERED_UP_TO, upTo.toString()))
        put(Setting(COVERED_EXCEPT, exceptions.entries.joinToString(";") { "${it.key}=${it.value}" }))
        return totals.map { it.month }.filter { it in ownMonths }.toSet()
    }

    /** Saves a category, carrying a new name over to the backup totals as well. */
    @Transaction
    open suspend fun saveCategory(category: Category) {
        val old = categories().find { it.id == category.id }
        if (old == null) {
            insertCategory(category)
            return
        }
        updateCategory(category)
        if (old.name == category.name && old.icon == category.icon) return
        val names = setOf(old.name.lowercase(), category.name.lowercase())
        summaries().filter { it.category.lowercase() in names }.groupBy { it.month }.forEach { (month, rows) ->
            rows.forEach { deleteSummary(month, it.category) }
            insertSummaries(listOf(MonthSummary(month, category.name, category.icon, rows.sumOf { it.amountPaise })))
        }
    }

    /** Months whose cut-off differs from [COVERED_UP_TO]. */
    private suspend fun exceptions(): Map<YearMonth, Long> =
        setting(COVERED_EXCEPT).orEmpty().split(";").filter(String::isNotEmpty)
            .associate { YearMonth.parse(it.substringBefore("=")) to it.substringAfter("=").toLong() }

    @Query("SELECT e.spentAt, e.amountPaise, c.name AS category, c.icon FROM expenses e JOIN categories c ON c.id = e.categoryId WHERE e.spentAt < :until")
    protected abstract suspend fun spendsBefore(until: Long): List<Spend>

    @Query("SELECT * FROM pending_expenses WHERE spentAt < :until")
    protected abstract suspend fun pendingBefore(until: Long): List<PendingExpense>

    @Query("DELETE FROM pending_expenses WHERE id = :id")
    protected abstract suspend fun deletePending(id: Long)

    @Query("SELECT * FROM month_summaries")
    protected abstract suspend fun summaries(): List<MonthSummary>

    @Query("DELETE FROM month_summaries WHERE month = :month")
    protected abstract suspend fun deleteSummaries(month: String)

    @Query("DELETE FROM month_summaries WHERE month = :month AND category = :category")
    protected abstract suspend fun deleteSummary(month: String, category: String)

    @Insert
    protected abstract suspend fun insertSummaries(rows: List<MonthSummary>)

    @Query("SELECT * FROM categories")
    protected abstract suspend fun categories(): List<Category>

    @Insert
    protected abstract suspend fun insertCategory(category: Category): Long

    @Update
    protected abstract suspend fun updateCategory(category: Category)

    companion object {
        const val UNCATEGORISED = "Uncategorised"
        private const val COVERED_UP_TO = "covered_up_to"
        private const val COVERED_EXCEPT = "covered_except"
    }
}
