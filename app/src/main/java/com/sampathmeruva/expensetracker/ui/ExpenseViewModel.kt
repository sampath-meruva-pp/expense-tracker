package com.sampathmeruva.expensetracker.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sampathmeruva.expensetracker.ExpenseApp
import com.sampathmeruva.expensetracker.backup.BadTotalsFileException
import com.sampathmeruva.expensetracker.backup.ImportResult
import com.sampathmeruva.expensetracker.backup.TotalsBackup
import com.sampathmeruva.expensetracker.data.Category
import com.sampathmeruva.expensetracker.data.Expense
import com.sampathmeruva.expensetracker.data.ExpenseDatabase
import com.sampathmeruva.expensetracker.data.ExpenseRow
import com.sampathmeruva.expensetracker.data.MonthSummary
import com.sampathmeruva.expensetracker.data.PendingExpense
import com.sampathmeruva.expensetracker.data.Setting
import com.sampathmeruva.expensetracker.data.Spend
import com.sampathmeruva.expensetracker.security.DatabaseKeyLostException
import com.sampathmeruva.expensetracker.sms.ExpenseNotifier
import com.sampathmeruva.expensetracker.sms.SmsTracker
import com.sampathmeruva.expensetracker.util.CategoryFilter
import com.sampathmeruva.expensetracker.util.Dates
import com.sampathmeruva.expensetracker.util.Money
import com.sampathmeruva.expensetracker.util.MonthTotal
import com.sampathmeruva.expensetracker.util.merged
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseViewModel(app: Application) : AndroidViewModel(app) {
    /** The expense open in the edit screen, or null for a new one. */
    var editing: ExpenseRow? = null

    val month = MutableStateFlow(YearMonth.now())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    /** Null while loading. */
    val categories: StateFlow<List<Category>?> =
        fromDatabase { it.categories().observeAll() }.asState()

    /** Null while loading. */
    val expenses: StateFlow<List<ExpenseRow>?> = month.flatMapLatest { month ->
        val (from, until) = Dates.monthRange(month)
        fromDatabase { it.expenses().observeBetween(from, until) }
    }.asState()

    fun save(expense: Expense, onSaved: () -> Unit = {}) = write(onSaved) {
        if (expense.id == 0L) it.expenses().insert(expense) else it.expenses().update(expense)
    }

    fun delete(id: Long, onDeleted: () -> Unit) = write(onDeleted) { it.expenses().delete(id) }

    fun save(category: Category) = write { it.totals().saveCategory(category) }

    /** Totals from an imported or restored backup. */
    val summaries: StateFlow<List<MonthTotal>?> =
        fromDatabase { it.totals().observeSummaries() }.map { rows -> rows.map(MonthSummary::toTotal) }.asState()

    /** Every month and category, from both expenses and backup totals. Null while loading. */
    val totals: StateFlow<List<MonthTotal>?> = combine(
        fromDatabase { it.totals().observeSpends() },
        fromDatabase { it.totals().observeSummaries() },
    ) { spends, summaries -> (spends.map(Spend::toTotal) + summaries.map(MonthSummary::toTotal)).merged() }
        .flowOn(Dispatchers.Default)
        .asState()

    // Kept here so they survive opening an expense and the app locking.
    val chartFilter = MutableStateFlow(CategoryFilter())
    val openCategory = MutableStateFlow("")

    val search = MutableStateFlow("")

    /** Null while there is nothing to search for. */
    val found: StateFlow<List<ExpenseRow>?> = search.flatMapLatest { query ->
        val text = query.trim()
        if (text.isEmpty()) {
            flowOf(null)
        } else {
            delay(200)
            val escaped = text.replace(Regex("[\\\\%_]")) { "\\" + it.value }
            fromDatabase { it.expenses().search(escaped, Money.parse(text) ?: -1) }
        }
    }.asState()

    val autoBackup: StateFlow<Boolean?> =
        fromDatabase { it.totals().observeSetting(TotalsBackup.AUTO) }.map { it != "off" }.asState()

    fun setAutoBackup(on: Boolean) = write {
        it.totals().put(Setting(TotalsBackup.AUTO, if (on) "on" else "off"))
        TotalsBackup.sync(getApplication(), it)
    }

    /** The file waiting for its password. Kept here so it survives the app locking. */
    val importing = MutableStateFlow<Uri?>(null)

    val working = MutableStateFlow(false)

    fun export(to: Uri, password: String) = fileWork {
        TotalsBackup.export(getApplication(), it, to, password)
        "Totals saved. You'll need the password to import them."
    }

    fun import(from: Uri, password: String) = fileWork {
        when (val result = TotalsBackup.import(getApplication(), it, from, password)) {
            ImportResult.WrongPassword -> "Wrong password, or the file is damaged."
            ImportResult.AlreadyHere -> "This phone already has these totals. Nothing was changed."
            is ImportResult.Added -> {
                val kept = result.kept.sorted().joinToString { month -> month.format(DateTimeFormatter.ofPattern("MMM yyyy")) }
                "Added totals for ${result.months} month(s)." +
                    if (kept.isEmpty()) "" else " Left $kept alone, because this phone has those expenses."
            }
        }
    }

    private fun fileWork(block: suspend (ExpenseDatabase) -> String) {
        if (working.value) return
        working.value = true
        viewModelScope.launch {
            _error.value = try {
                block(getApplication<ExpenseApp>().database())
            } catch (e: CancellationException) {
                throw e
            } catch (e: BadTotalsFileException) {
                "This isn't a working Expense Tracker totals file."
            } catch (e: Exception) {
                "The file couldn't be saved or opened. Try another place."
            } finally {
                working.value = false
            }
        }
    }

    /** Debits from SMS that still need a category. Null while loading. */
    val pending: StateFlow<List<PendingExpense>?> = fromDatabase { it.pending().observeAll() }.asState()

    private var scan: Job? = null

    /**
     * Updates the backup totals, then picks up bank SMS that aren't recorded yet. The order
     * matters on a new phone: restored totals decide which messages still count.
     */
    fun refresh() {
        if (scan?.isActive == true) return
        scan = write {
            TotalsBackup.sync(getApplication(), it)
            SmsTracker.scanInbox(getApplication(), it)
        }
    }

    fun categorise(items: List<PendingExpense>, categoryId: Long, onSaved: () -> Unit = {}) = write(onSaved) {
        it.pending().categoriseAll(items.map(PendingExpense::id), categoryId)
        clearNotifications(items)
    }

    /** Drops debits that aren't expenses, such as a transfer to your own account. */
    fun dismiss(items: List<PendingExpense>, onDone: () -> Unit = {}) = write(onDone) {
        it.pending().removeAll(items.map(PendingExpense::id))
        clearNotifications(items)
    }

    private fun clearNotifications(items: List<PendingExpense>) =
        items.forEach { ExpenseNotifier.cancel(getApplication(), it.id) }

    fun clearError() {
        _error.value = null
    }

    private fun write(onDone: () -> Unit = {}, block: suspend (ExpenseDatabase) -> Unit): Job =
        viewModelScope.launch {
            try {
                block(getApplication<ExpenseApp>().database())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report(e)
                return@launch
            }
            onDone()
        }

    private fun <T> fromDatabase(query: (ExpenseDatabase) -> Flow<T>): Flow<T> =
        flow { emitAll(query(getApplication<ExpenseApp>().database())) }.catch { report(it) }

    private fun <T> Flow<T>.asState(): StateFlow<T?> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun report(e: Throwable) {
        _error.value = if (e is DatabaseKeyLostException) {
            "Your saved expenses can't be unlocked on this phone. Nothing has been deleted."
        } else {
            "Something went wrong. Your last change may not be saved."
        }
    }
}
