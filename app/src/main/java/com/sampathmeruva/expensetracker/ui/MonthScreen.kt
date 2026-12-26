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
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.sampathmeruva.expensetracker.data.ExpenseRow
import com.sampathmeruva.expensetracker.sms.SmsTracker
import com.sampathmeruva.expensetracker.util.Dates
import com.sampathmeruva.expensetracker.util.Money
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
internal val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

/** Where an SMS expense came from, such as "Swiggy · HDFC Bank ••1234". */
internal fun ExpenseRow.source(): String? = sourceText(merchant, bank, last4)

internal fun sourceText(merchant: String?, bank: String?, last4: String?): String? {
    val account = listOfNotNull(bank, last4?.let { "••$it" }).joinToString(" ").ifEmpty { null }
    return listOfNotNull(merchant, account).joinToString(" · ").ifEmpty { null }
}

@Composable
fun MonthScreen(
    model: ExpenseViewModel,
    onAdd: () -> Unit,
    onEdit: (ExpenseRow) -> Unit,
    onCharts: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onReview: () -> Unit,
    onAddShortcut: () -> Unit,
) {
    val month by model.month.collectAsStateWithLifecycle()
    val expenses by model.expenses.collectAsStateWithLifecycle()

    val summaries by model.summaries.collectAsStateWithLifecycle()
    val fromBackup = summaries.orEmpty().filter { it.month == month }.sumOf { it.amountPaise }

    val context = LocalContext.current
    val pending = model.pending.collectAsStateWithLifecycle().value.orEmpty()
    var hasHomeIcon by remember { mutableStateOf(HomeShortcut.isPlaced(context)) }
    var tracksSms by remember { mutableStateOf(SmsTracker.hasPermission(context)) }
    LifecycleResumeEffect(Unit) {
        tracksSms = SmsTracker.hasPermission(context)
        model.refresh()
        // Launchers can take a moment to report an icon that was just placed.
        val check = lifecycleScope.launch {
            repeat(3) {
                hasHomeIcon = HomeShortcut.isPlaced(context)
                delay(1_000)
            }
        }
        onPauseOrDispose { check.cancel() }
    }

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
                expenses?.let { list -> Money.format(list.sumOf { it.amountPaise } + fromBackup) }.orEmpty(),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp),
            )
            Row(Modifier.align(Alignment.CenterHorizontally)) {
                TextButton(onClick = onCharts) { Text("Charts") }
                TextButton(onClick = onSearch) { Text("Search") }
                TextButton(onClick = onSettings) { Text("Settings") }
            }
            if (!hasHomeIcon) {
                TextButton(onClick = onAddShortcut, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Add home screen icon")
                }
            }
            if (!tracksSms) {
                SmsPermissionCard(onGranted = { tracksSms = true; model.refresh() })
            } else if (pending.isNotEmpty()) {
                Card(onClick = onReview, modifier = Modifier.fillMaxWidth().padding(16.dp, 8.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        val noun = if (pending.size == 1) "expense needs" else "expenses need"
                        Text("${pending.size} $noun a category", style = MaterialTheme.typography.titleMedium)
                        Text("${Money.format(pending.sumOf { it.amountPaise })} not in your totals yet. Tap to sort.")
                    }
                }
            }
            if (fromBackup > 0) {
                ListItem(
                    headlineContent = { Text("Summary from your backup") },
                    supportingContent = { Text("Totals only. Open Charts to see the categories.") },
                    trailingContent = { Text(Money.format(fromBackup), style = MaterialTheme.typography.titleMedium) },
                )
            }
            val list = expenses
            if (list != null && list.isEmpty() && fromBackup == 0L) {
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
                    items(rows, key = { it.id }) { row -> ExpenseItem(row, showDate = false, onClick = { onEdit(row) }) }
                }
            }
        }
    }
}

@Composable
internal fun ExpenseItem(row: ExpenseRow, showDate: Boolean, onClick: () -> Unit) {
    val date = if (showDate) Dates.toDate(row.spentAt).format(DAY) else null
    val details = listOfNotNull(date, row.source(), row.note.ifEmpty { null }).joinToString("\n")
    ListItem(
        leadingContent = { Text(row.categoryIcon, style = MaterialTheme.typography.titleLarge) },
        headlineContent = { Text(row.categoryName) },
        supportingContent = if (details.isEmpty()) null else ({ Text(details) }),
        trailingContent = {
            Text(Money.format(row.amountPaise), style = MaterialTheme.typography.titleMedium)
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
