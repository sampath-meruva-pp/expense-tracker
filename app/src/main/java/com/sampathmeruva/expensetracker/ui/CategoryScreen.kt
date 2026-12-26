package com.sampathmeruva.expensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sampathmeruva.expensetracker.data.ExpenseRow
import com.sampathmeruva.expensetracker.util.Money

/** The expenses behind one category's bar, for the month picked in Charts. */
@Composable
fun CategoryScreen(model: ExpenseViewModel, onEdit: (ExpenseRow) -> Unit, onClose: () -> Unit) {
    val category by model.openCategory.collectAsStateWithLifecycle()
    val month by model.month.collectAsStateWithLifecycle()
    val expenses by model.expenses.collectAsStateWithLifecycle()
    val summaries by model.summaries.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp, 8.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(category, style = MaterialTheme.typography.headlineSmall)
                Text(month.format(MONTH))
            }
            TextButton(onClick = onClose) { Text("Back") }
        }
        // Names can differ in capitals between a backup and this phone.
        val rows = expenses?.filter { it.categoryName.equals(category, ignoreCase = true) } ?: return@Column
        val fromBackup = summaries.orEmpty()
            .filter { it.month == month && it.category.equals(category, ignoreCase = true) }
            .sumOf { it.amountPaise }
        Text(
            "${rows.size} ${if (rows.size == 1) "expense" else "expenses"}, ${Money.format(rows.sumOf { it.amountPaise })}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(16.dp, 8.dp),
        )
        if (fromBackup > 0) {
            Text(
                "Plus ${Money.format(fromBackup)} from your backup, which has totals only.",
                modifier = Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp),
            )
        }
        LazyColumn {
            items(rows, key = { it.id }) { row -> ExpenseItem(row, showDate = true, onClick = { onEdit(row) }) }
        }
    }
}
