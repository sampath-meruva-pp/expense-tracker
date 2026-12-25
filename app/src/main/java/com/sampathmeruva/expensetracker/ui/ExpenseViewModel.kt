package com.sampathmeruva.expensetracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sampathmeruva.expensetracker.ExpenseApp
import com.sampathmeruva.expensetracker.data.Category
import com.sampathmeruva.expensetracker.data.Expense
import com.sampathmeruva.expensetracker.data.ExpenseDatabase
import com.sampathmeruva.expensetracker.data.ExpenseRow
import com.sampathmeruva.expensetracker.data.PendingExpense
import com.sampathmeruva.expensetracker.security.DatabaseKeyLostException
import com.sampathmeruva.expensetracker.sms.ExpenseNotifier
import com.sampathmeruva.expensetracker.sms.SmsTracker
import com.sampathmeruva.expensetracker.util.Dates
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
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

    fun save(category: Category) = write {
        if (category.id == 0L) it.categories().insert(category) else it.categories().update(category)
    }

    /** Debits from SMS that still need a category. Null while loading. */
    val pending: StateFlow<List<PendingExpense>?> = fromDatabase { it.pending().observeAll() }.asState()

    private var scan: Job? = null

    /** Picks up bank SMS that aren't recorded yet. Does nothing without SMS permission. */
    fun scanInbox() {
        if (scan?.isActive == true) return
        scan = write { SmsTracker.scanInbox(getApplication(), it) }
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
