package com.sampathmeruva.expensetracker

import android.app.Application
import com.sampathmeruva.expensetracker.data.ExpenseDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ExpenseApp : Application() {
    private val database by lazy { ExpenseDatabase.open(this) }

    suspend fun database(): ExpenseDatabase = withContext(Dispatchers.IO) { database }
}
