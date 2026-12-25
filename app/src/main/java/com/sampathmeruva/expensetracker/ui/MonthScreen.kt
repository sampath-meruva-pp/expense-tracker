package com.sampathmeruva.expensetracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sampathmeruva.expensetracker.data.ExpenseRow
import com.sampathmeruva.expensetracker.util.Dates
import com.sampathmeruva.expensetracker.util.Money
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy")
internal val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

@Composable
fun MonthScreen(
    model: ExpenseViewModel,
    onAdd: () -> Unit,
    onEdit: (ExpenseRow) -> Unit,
    onCategories: () -> Unit,
    onAddShortcut: () -> Unit,
) {
    val month by model.month.collectAsStateWithLifecycle()
    val expenses by model.expenses.collectAsStateWithLifecycle()

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd) { Text("+  Add expense") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { model.month.value = month.minusMonths(1) },
                    modifier = Modifier.semantics { contentDescription = "Previous month" },
                ) { Text("◀") }
                Text(month.format(MONTH), style = MaterialTheme.typography.titleLarge)
                TextButton(
                    enabled = month < YearMonth.now(),
                    onClick = { model.month.value = month.plusMonths(1) },
                    modifier = Modifier.semantics { contentDescription = "Next month" },
                ) { Text("▶") }
            }
            Text(
                expenses?.let { list -> Money.format(list.sumOf { it.amountPaise }) }.orEmpty(),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp),
            )
            Row(Modifier.align(Alignment.CenterHorizontally)) {
                TextButton(onClick = onAddShortcut) { Text("Add home screen icon") }
                TextButton(onClick = onCategories) { Text("Categories") }
            }
            val list = expenses
            if (list != null && list.isEmpty()) {
                Text(
                    "No expenses this month",
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(32.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                list.orEmpty().groupBy { Dates.toDate(it.spentAt) }.forEach { (day, rows) ->
                    item(key = "day-$day") {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp),
                            Arrangement.SpaceBetween,
                        ) {
                            val style = MaterialTheme.typography.labelLarge
                            Text(day.format(DAY), style = style)
                            Text(Money.format(rows.sumOf { it.amountPaise }), style = style)
                        }
                    }
                    items(rows, key = { it.id }) { row ->
                        ListItem(
                            leadingContent = {
                                Text(row.categoryIcon, style = MaterialTheme.typography.titleLarge)
                            },
                            headlineContent = { Text(row.categoryName) },
                            supportingContent = if (row.note.isEmpty()) null else ({ Text(row.note) }),
                            trailingContent = {
                                Text(
                                    Money.format(row.amountPaise),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            },
                            modifier = Modifier.clickable { onEdit(row) },
                        )
                    }
                }
            }
        }
    }
}
