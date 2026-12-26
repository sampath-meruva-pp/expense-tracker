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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sampathmeruva.expensetracker.data.ExpenseRow
import com.sampathmeruva.expensetracker.util.Money

@Composable
fun SearchScreen(model: ExpenseViewModel, onEdit: (ExpenseRow) -> Unit, onClose: () -> Unit) {
    val query by model.search.collectAsStateWithLifecycle()
    val found by model.found.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp, 8.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Text("Search", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onClose) { Text("Back") }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { model.search.value = it.take(60) },
            label = { Text("Merchant, category, bank, note or amount") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("search"),
        )
        val rows = found ?: return@Column
        Text(
            when (rows.size) {
                0 -> "Nothing found"
                1 -> "1 expense, ${Money.format(rows[0].amountPaise)}"
                else -> "${rows.size} expenses, ${Money.format(rows.sumOf { it.amountPaise })}"
            },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(16.dp),
        )
        LazyColumn {
            items(rows, key = { it.id }) { row -> ExpenseItem(row, showDate = true, onClick = { onEdit(row) }) }
        }
    }
}
