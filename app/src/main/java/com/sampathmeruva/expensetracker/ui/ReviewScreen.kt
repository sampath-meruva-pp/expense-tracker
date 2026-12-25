package com.sampathmeruva.expensetracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sampathmeruva.expensetracker.data.Category
import com.sampathmeruva.expensetracker.data.PendingExpense
import com.sampathmeruva.expensetracker.sms.ExpenseNotifier
import com.sampathmeruva.expensetracker.util.Dates
import com.sampathmeruva.expensetracker.util.Money

/** Uncategorised SMS expenses, one row per merchant so a single choice covers them all. */
@Composable
fun ReviewScreen(model: ExpenseViewModel, onClose: () -> Unit) {
    val pending by model.pending.collectAsStateWithLifecycle()
    val categories = model.categories.collectAsStateWithLifecycle().value.orEmpty()
    var openIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var split by remember { mutableStateOf(emptySet<String>()) }

    LaunchedEffect(pending) { if (pending?.isEmpty() == true) onClose() }

    val groups = pending.orEmpty()
        .groupBy { it.merchant?.takeIf { name -> name !in split } ?: it.id }
        .values.sortedByDescending { it.size }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp, 8.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Text("Choose categories", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onClose) { Text("Back") }
        }
        LazyColumn {
            items(groups, key = { it.first().id }) { group ->
                val first = group.first()
                ListItem(
                    headlineContent = { Text(first.merchant ?: "Unknown") },
                    supportingContent = {
                        Text(
                            if (group.size > 1) {
                                "${group.size} expenses"
                            } else {
                                listOfNotNull(
                                    Dates.toDate(first.spentAt).format(DAY),
                                    sourceText(null, first.bank, first.last4),
                                ).joinToString(" · ")
                            },
                        )
                    },
                    trailingContent = {
                        Text(
                            Money.format(group.sumOf { it.amountPaise }),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    modifier = Modifier.clickable { openIds = group.map { it.id } },
                )
            }
        }
    }

    val open = pending.orEmpty().filter { it.id in openIds }
    if (open.isNotEmpty()) {
        val close = { openIds = emptyList() }
        Dialog(onDismissRequest = close) {
            Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
                CategoriseContent(
                    items = open,
                    categories = categories,
                    onPick = { model.categorise(open, it, close) },
                    onDismiss = { model.dismiss(open, close) },
                    onSplit = open.first().merchant?.takeIf { open.size > 1 }?.let { name ->
                        { split = split + name; close() }
                    },
                )
            }
        }
    }
}

/** The question itself: what was spent, and a chip per category that saves on tap. */
@Composable
fun CategoriseContent(
    items: List<PendingExpense>,
    categories: List<Category>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
    onSplit: (() -> Unit)? = null,
) {
    val first = items.first()
    Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
        Text(
            if (items.size == 1) {
                ExpenseNotifier.title(first)
            } else {
                "${first.merchant}: ${items.size} expenses, ${Money.format(items.sumOf { it.amountPaise })}"
            },
            style = MaterialTheme.typography.titleLarge,
        )
        if (items.size == 1) {
            val source = sourceText(null, first.bank, first.last4)
            Text(listOfNotNull(Dates.toDate(first.spentAt).format(DAY), source).joinToString(" · "))
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            CategoryPicker(categories, null, onPick)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.End) {
            if (onSplit != null) TextButton(onClick = onSplit) { Text("One by one") }
            TextButton(onClick = onDismiss) {
                Text(if (items.size == 1) "Not an expense" else "None are expenses")
            }
        }
    }
}
